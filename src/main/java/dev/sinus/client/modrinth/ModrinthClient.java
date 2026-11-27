package dev.sinus.client.modrinth;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Asynchroner Client fuer die oeffentliche Modrinth-API (v2).
 * Alle oeffentlichen Methoden blockieren nie den Render-/Client-Thread.
 */
public final class ModrinthClient implements AutoCloseable {

    private static final Logger LOGGER = LoggerFactory.getLogger("SinusClient/Modrinth");

    private static final String API = "https://api.modrinth.com/v2";
    /** Modrinth verlangt einen eindeutigen User-Agent, bitte Kontakt anpassen. */
    private static final String USER_AGENT = "SinusClient/1.0.0 (Fabric; contact: sinus-client@example.com)";
    private static final String LOADER = "fabric";

    /** Bekannte Projekt-IDs -> Fabric-Mod-ID, um bereits geladene Dependencies zu erkennen. */
    private static final Map<String, String> KNOWN_MOD_IDS = Map.of(
            "P7dR8mSH", "fabric-api",
            "Ha28R6CL", "fabric-language-kotlin"
    );

    public enum SortIndex {
        RELEVANCE("relevance"),
        DOWNLOADS("downloads"),
        FOLLOWS("follows"),
        NEWEST("newest"),
        UPDATED("updated");

        private final String id;

        SortIndex(String id) {
            this.id = id;
        }
    }

    /** Wird vom Download-Thread aufgerufen, UI muss die Werte thread-sicher lesen (volatile/Atomic). */
    @FunctionalInterface
    public interface ProgressListener {
        ProgressListener NONE = (file, read, total) -> { };

        void onProgress(String fileName, long bytesRead, long totalBytes);
    }

    public record InstallResult(List<String> installedFiles, List<String> skipped, boolean restartRequired) {
    }

    private final ExecutorService executor = Executors.newFixedThreadPool(3, runnable -> {
        Thread thread = new Thread(runnable, "Sinus-Modrinth");
        thread.setDaemon(true);
        return thread;
    });

    private final HttpClient http = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();

    private final Gson gson = new Gson();
    private final String minecraftVersion = detectMinecraftVersion();
    private final Path modsDirectory = FabricLoader.getInstance().getGameDir().resolve("mods");

    public String minecraftVersion() {
        return minecraftVersion;
    }

    public Path modsDirectory() {
        return modsDirectory;
    }

    // ------------------------------------------------------------------ Suche

    /** Sucht Fabric-Mods fuer die aktuelle Minecraft-Version. */
    public CompletableFuture<SearchResult> searchMods(String query, SortIndex sort, int offset, int limit) {
        JsonArray facets = new JsonArray();
        facets.add(facet("project_type:mod"));
        facets.add(facet("categories:" + LOADER));
        facets.add(facet("versions:" + minecraftVersion));

        String uri = API + "/search"
                + "?query=" + encode(query == null ? "" : query)
                + "&facets=" + encode(facets.toString())
                + "&index=" + sort.id
                + "&offset=" + Math.max(0, offset)
                + "&limit=" + Math.max(1, Math.min(limit, 100));

        return getString(uri).thenApply(body -> {
            SearchResult result = gson.fromJson(body, SearchResult.class);
            if (result == null || result.hits() == null) {
                throw new ModrinthException("Ungueltige Antwort der Modrinth-Suche.");
            }
            return result;
        });
    }

    /** Alle fuer Fabric + aktuelle MC-Version passenden Versionen eines Projekts (neueste zuerst). */
    public CompletableFuture<List<ModrinthVersion>> getVersions(String projectIdOrSlug) {
        String uri = API + "/project/" + encode(projectIdOrSlug) + "/version"
                + "?loaders=" + encode("[\"" + LOADER + "\"]")
                + "&game_versions=" + encode("[\"" + minecraftVersion + "\"]");

        return getString(uri).thenApply(body -> {
            ModrinthVersion[] versions = gson.fromJson(body, ModrinthVersion[].class);
            return versions == null ? List.<ModrinthVersion>of() : List.of(versions);
        });
    }

    /** Laedt die Icon-Bytes (fuer spaetere NanoVG-Texturen). Liefert null bei Fehlern. */
    public CompletableFuture<byte[]> fetchIcon(String iconUrl) {
        if (iconUrl == null || iconUrl.isBlank()) {
            return CompletableFuture.completedFuture(null);
        }
        HttpRequest request = HttpRequest.newBuilder(URI.create(iconUrl))
                .timeout(Duration.ofSeconds(15))
                .header("User-Agent", USER_AGENT)
                .GET()
                .build();
        return http.sendAsync(request, HttpResponse.BodyHandlers.ofByteArray())
                .thenApply(response -> response.statusCode() / 100 == 2 ? response.body() : (byte[]) null)
                .exceptionally(error -> {
                    LOGGER.debug("Icon konnte nicht geladen werden: {}", iconUrl, error);
                    return null;
                });
    }

    // ----------------------------------------------------------- Installation

    /**
     * Installiert die beste kompatible Version des Projekts inklusive aller benoetigten
     * Dependencies (z. B. Fabric API) in den /mods-Ordner. Bereits vorhandene Dateien werden uebersprungen.
     */
    public CompletableFuture<InstallResult> install(String projectId, ProgressListener listener) {
        ProgressListener progress = listener == null ? ProgressListener.NONE : listener;
        return CompletableFuture.supplyAsync(() -> {
            try {
                Files.createDirectories(modsDirectory);
                List<String> installed = new ArrayList<>();
                List<String> skipped = new ArrayList<>();
                installRecursive(projectId, new HashSet<>(), installed, skipped, progress);
                return new InstallResult(List.copyOf(installed), List.copyOf(skipped), !installed.isEmpty());
            } catch (IOException e) {
                throw new ModrinthException("Installation fehlgeschlagen: " + e.getMessage(), e);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new ModrinthException("Installation abgebrochen.", e);
            }
        }, executor);
    }

    private void installRecursive(String projectId, Set<String> visited, List<String> installed,
                                  List<String> skipped, ProgressListener progress)
            throws IOException, InterruptedException {
        if (!visited.add(projectId)) {
            return;
        }

        String knownModId = KNOWN_MOD_IDS.get(projectId);
        if (knownModId != null && FabricLoader.getInstance().isModLoaded(knownModId)) {
            skipped.add(knownModId);
            return;
        }

        ModrinthVersion version = pickBest(getVersions(projectId).join(), projectId);

        // Dependencies zuerst installieren
        for (ModrinthVersion.Dependency dependency : version.requiredDependencies()) {
            installRecursive(dependency.projectId(), visited, installed, skipped, progress);
        }

        ModrinthFile file = version.primaryFile();
        String fileName = Path.of(file.filename()).getFileName().toString(); // verhindert Path-Traversal
        Path target = modsDirectory.resolve(fileName);
        Path disabled = modsDirectory.resolve(fileName + ".disabled");

        if (Files.exists(target) || Files.exists(disabled)) {
            skipped.add(fileName);
            return;
        }

        download(file, fileName, target, progress);
        installed.add(fileName);
        LOGGER.info("Installiert: {}", fileName);
    }

    private static ModrinthVersion pickBest(List<ModrinthVersion> versions, String projectId) {
        if (versions.isEmpty()) {
            throw new ModrinthException("Keine kompatible Fabric-Version fuer Projekt " + projectId + " gefunden.");
        }
        return versions.stream()
                .filter(v -> "release".equals(v.versionType()))
                .findFirst()
                .orElse(versions.get(0));
    }

    private void download(ModrinthFile file, String fileName, Path target, ProgressListener progress)
            throws IOException, InterruptedException {
        Path partFile = modsDirectory.resolve(fileName + ".part"); // endet nicht auf .jar -> wird nicht geladen

        HttpRequest request = HttpRequest.newBuilder(URI.create(file.url()))
                .timeout(Duration.ofMinutes(2))
                .header("User-Agent", USER_AGENT)
                .GET()
                .build();

        HttpResponse<InputStream> response = http.send(request, HttpResponse.BodyHandlers.ofInputStream());
        if (response.statusCode() / 100 != 2) {
            response.body().close();
            throw new ModrinthException("Download fehlgeschlagen (HTTP " + response.statusCode() + "): " + fileName);
        }

        long total = file.size() > 0 ? file.size() : response.headers().firstValueAsLong("Content-Length").orElse(-1);
        MessageDigest digest = newSha512();

        try (InputStream in = response.body(); OutputStream out = Files.newOutputStream(partFile)) {
            byte[] buffer = new byte[16 * 1024];
            long readTotal = 0;
            int read;
            while ((read = in.read(buffer)) != -1) {
                out.write(buffer, 0, read);
                digest.update(buffer, 0, read);
                readTotal += read;
                progress.onProgress(fileName, readTotal, total);
            }
        } catch (IOException | RuntimeException e) {
            Files.deleteIfExists(partFile);
            throw e;
        }

        String expected = file.hashes() == null ? null : file.hashes().get("sha512");
        if (expected != null && !HexFormat.of().formatHex(digest.digest()).equalsIgnoreCase(expected)) {
            Files.deleteIfExists(partFile);
            throw new ModrinthException("Pruefsumme stimmt nicht ueberein: " + fileName);
        }

        Files.move(partFile, target);
    }

    // ---------------------------------------------------------------- Helfer

    private CompletableFuture<String> getString(String uri) {
        HttpRequest request = HttpRequest.newBuilder(URI.create(uri))
                .timeout(Duration.ofSeconds(15))
                .header("User-Agent", USER_AGENT)
                .header("Accept", "application/json")
                .GET()
                .build();

        return http.sendAsync(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8))
                .thenApply(response -> {
                    int status = response.statusCode();
                    if (status == 429) {
                        throw new ModrinthException("Modrinth-Rate-Limit erreicht, bitte kurz warten.");
                    }
                    if (status / 100 != 2) {
                        throw new ModrinthException("Modrinth-API antwortete mit HTTP " + status + ".");
                    }
                    return response.body();
                });
    }

    private static JsonArray facet(String value) {
        JsonArray array = new JsonArray();
        array.add(value);
        return array;
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    private static MessageDigest newSha512() {
        try {
            return MessageDigest.getInstance("SHA-512");
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-512 nicht verfuegbar", e);
        }
    }

    private static String detectMinecraftVersion() {
        return FabricLoader.getInstance().getModContainer("minecraft")
                .map(container -> container.getMetadata().getVersion().getFriendlyString())
                .orElseThrow(() -> new IllegalStateException("Minecraft-Version nicht ermittelbar"));
    }

    @Override
    public void close() {
        executor.shutdownNow();
        http.shutdownNow();
    }
}
