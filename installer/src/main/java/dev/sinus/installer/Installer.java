package dev.sinus.installer;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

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
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.HexFormat;
import java.util.List;
import java.util.stream.Stream;

/** Installiert Fabric, Fabric API und den Sinus Client als eigenes Profil im offiziellen Minecraft Launcher. */
public final class Installer {

    public static final String MC_VERSION = "1.21.11";
    public static final String PROFILE_ID = "sinus-client";

    private static final String FABRIC_META = "https://meta.fabricmc.net/v2";
    private static final String MODRINTH = "https://api.modrinth.com/v2";
    private static final String FABRIC_API_PROJECT = "P7dR8mSH";
    private static final String USER_AGENT = "SinusInstaller/1.0.0 (contact: sinus-client@example.com)";
    private static final DateTimeFormatter LAUNCHER_TIME =
            DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'");

    public interface Listener {
        void status(String text);

        void progress(int percent);
    }

    private final HttpClient http = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();

    private final Gson gson = new GsonBuilder().setPrettyPrinting().create();

    public static Path defaultMinecraftDir() {
        String os = System.getProperty("os.name").toLowerCase();
        String home = System.getProperty("user.home");
        if (os.contains("win")) {
            String appData = System.getenv("APPDATA");
            return appData != null ? Path.of(appData, ".minecraft") : Path.of(home, "AppData", "Roaming", ".minecraft");
        }
        if (os.contains("mac")) {
            return Path.of(home, "Library", "Application Support", "minecraft");
        }
        return Path.of(home, ".minecraft");
    }

    public void install(Path mcDir, Listener ui) throws IOException, InterruptedException {
        Path profilesFile = mcDir.resolve("launcher_profiles.json");
        if (!Files.isRegularFile(profilesFile)) {
            throw new IOException("In " + mcDir + " wurde keine launcher_profiles.json gefunden. "
                    + "Starte den Minecraft Launcher einmal, schließe ihn wieder und versuche es erneut.");
        }

        ui.status("Suche Fabric Loader ...");
        ui.progress(5);
        String loaderVersion = latestLoaderVersion();

        ui.status("Installiere Fabric Loader " + loaderVersion + " ...");
        ui.progress(15);
        String versionId = installFabricProfile(mcDir, loaderVersion);

        Path gameDir = mcDir.resolve("sinus");
        Path mods = gameDir.resolve("mods");
        Files.createDirectories(mods);

        ui.status("Lade Fabric API ...");
        ui.progress(25);
        installFabricApi(mods, ui);

        ui.status("Installiere Sinus Client ...");
        ui.progress(85);
        installClientJar(mods);

        ui.status("Lege Profil im Minecraft Launcher an ...");
        ui.progress(95);
        writeProfile(profilesFile, versionId, gameDir);

        ui.progress(100);
        ui.status("Fertig! Öffne den Minecraft Launcher und wähle das Profil \"Sinus Client\". "
                + "Eigene Mods kommen in: " + mods);
    }

    // ----------------------------------------------------------------- Fabric

    private String latestLoaderVersion() throws IOException, InterruptedException {
        JsonArray entries = JsonParser.parseString(get(FABRIC_META + "/versions/loader/" + MC_VERSION)).getAsJsonArray();
        if (entries.isEmpty()) {
            throw new IOException("Fabric unterstützt Minecraft " + MC_VERSION + " nicht.");
        }
        for (JsonElement element : entries) {
            JsonObject loader = element.getAsJsonObject().getAsJsonObject("loader");
            if (loader.get("stable").getAsBoolean()) {
                return loader.get("version").getAsString();
            }
        }
        return entries.get(0).getAsJsonObject().getAsJsonObject("loader").get("version").getAsString();
    }

    private String installFabricProfile(Path mcDir, String loaderVersion) throws IOException, InterruptedException {
        String json = get(FABRIC_META + "/versions/loader/" + MC_VERSION + "/" + loaderVersion + "/profile/json");
        String id = JsonParser.parseString(json).getAsJsonObject().get("id").getAsString();

        Path dir = mcDir.resolve("versions").resolve(id);
        Files.createDirectories(dir);
        Files.writeString(dir.resolve(id + ".json"), json, StandardCharsets.UTF_8);

        Path dummyJar = dir.resolve(id + ".jar");
        if (!Files.exists(dummyJar)) {
            Files.createFile(dummyJar);
        }
        return id;
    }

    // ------------------------------------------------------------- Fabric API

    private void installFabricApi(Path mods, Listener ui) throws IOException, InterruptedException {
        String url = MODRINTH + "/project/" + FABRIC_API_PROJECT + "/version"
                + "?loaders=" + enc("[\"fabric\"]")
                + "&game_versions=" + enc("[\"" + MC_VERSION + "\"]");
        JsonArray versions = JsonParser.parseString(get(url)).getAsJsonArray();
        if (versions.isEmpty()) {
            throw new IOException("Keine Fabric API für Minecraft " + MC_VERSION + " gefunden.");
        }

        JsonObject chosen = versions.get(0).getAsJsonObject();
        for (JsonElement element : versions) {
            JsonObject candidate = element.getAsJsonObject();
            if ("release".equals(candidate.get("version_type").getAsString())) {
                chosen = candidate;
                break;
            }
        }

        JsonArray files = chosen.getAsJsonArray("files");
        JsonObject file = files.get(0).getAsJsonObject();
        for (JsonElement element : files) {
            JsonObject candidate = element.getAsJsonObject();
            if (candidate.has("primary") && candidate.get("primary").getAsBoolean()) {
                file = candidate;
                break;
            }
        }

        String fileName = Path.of(file.get("filename").getAsString()).getFileName().toString();
        String sha512 = file.getAsJsonObject("hashes").get("sha512").getAsString();

        deleteMatching(mods, name -> name.startsWith("fabric-api") && name.endsWith(".jar"));
        download(file.get("url").getAsString(), mods.resolve(fileName), sha512, ui, 25, 80);
    }

    // ------------------------------------------------------------ Sinus Client

    private void installClientJar(Path mods) throws IOException {
        deleteMatching(mods, name -> name.startsWith("sinus-client") && name.endsWith(".jar"));
        try (InputStream in = Installer.class.getResourceAsStream("/sinus-client.jar")) {
            if (in == null) {
                throw new IOException("Die Sinus-Client-Datei fehlt im Installer (Build-Fehler).");
            }
            Files.copy(in, mods.resolve("sinus-client.jar"), StandardCopyOption.REPLACE_EXISTING);
        }
    }

    // ------------------------------------------------------ Launcher-Profil

    private void writeProfile(Path profilesFile, String versionId, Path gameDir) throws IOException {
        Files.copy(profilesFile, profilesFile.resolveSibling("launcher_profiles.json.sinus-backup"),
                StandardCopyOption.REPLACE_EXISTING);

        JsonObject root = JsonParser.parseString(Files.readString(profilesFile, StandardCharsets.UTF_8)).getAsJsonObject();
        JsonObject profiles = root.has("profiles") && root.get("profiles").isJsonObject()
                ? root.getAsJsonObject("profiles")
                : new JsonObject();

        String now = ZonedDateTime.now(ZoneOffset.UTC).format(LAUNCHER_TIME);
        String created = now;
        if (profiles.has(PROFILE_ID) && profiles.get(PROFILE_ID).isJsonObject()
                && profiles.getAsJsonObject(PROFILE_ID).has("created")) {
            created = profiles.getAsJsonObject(PROFILE_ID).get("created").getAsString();
        }

        JsonObject profile = new JsonObject();
        profile.addProperty("name", "Sinus Client");
        profile.addProperty("type", "custom");
        profile.addProperty("created", created);
        profile.addProperty("lastUsed", now);
        profile.addProperty("icon", "Crafting_Table");
        profile.addProperty("lastVersionId", versionId);
        profile.addProperty("gameDir", gameDir.toString());

        profiles.add(PROFILE_ID, profile);
        root.add("profiles", profiles);
        Files.writeString(profilesFile, gson.toJson(root), StandardCharsets.UTF_8);
    }

    // ---------------------------------------------------------------- Helfer

    private interface NameFilter {
        boolean matches(String fileName);
    }

    private static void deleteMatching(Path dir, NameFilter filter) throws IOException {
        List<Path> matches;
        try (Stream<Path> stream = Files.list(dir)) {
            matches = stream.filter(p -> filter.matches(p.getFileName().toString())).toList();
        }
        for (Path path : matches) {
            Files.deleteIfExists(path);
        }
    }

    private HttpRequest request(String url, Duration timeout) {
        return HttpRequest.newBuilder(URI.create(url))
                .timeout(timeout)
                .header("User-Agent", USER_AGENT)
                .GET()
                .build();
    }

    private String get(String url) throws IOException, InterruptedException {
        HttpResponse<String> response = http.send(request(url, Duration.ofSeconds(20)),
                HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        if (response.statusCode() / 100 != 2) {
            throw new IOException("Anfrage fehlgeschlagen (HTTP " + response.statusCode() + "): " + url);
        }
        return response.body();
    }

    private void download(String url, Path target, String sha512, Listener ui, int fromPercent, int toPercent)
            throws IOException, InterruptedException {
        Path part = target.resolveSibling(target.getFileName() + ".part");

        HttpResponse<InputStream> response = http.send(request(url, Duration.ofMinutes(2)),
                HttpResponse.BodyHandlers.ofInputStream());
        if (response.statusCode() / 100 != 2) {
            response.body().close();
            throw new IOException("Download fehlgeschlagen (HTTP " + response.statusCode() + ").");
        }

        long total = response.headers().firstValueAsLong("Content-Length").orElse(-1);
        MessageDigest digest = newSha512();

        try (InputStream in = response.body(); OutputStream out = Files.newOutputStream(part)) {
            byte[] buffer = new byte[16 * 1024];
            long readTotal = 0;
            int read;
            while ((read = in.read(buffer)) != -1) {
                out.write(buffer, 0, read);
                digest.update(buffer, 0, read);
                readTotal += read;
                if (total > 0) {
                    ui.progress(fromPercent + (int) ((toPercent - fromPercent) * readTotal / total));
                }
            }
        } catch (IOException e) {
            Files.deleteIfExists(part);
            throw e;
        }

        if (sha512 != null && !HexFormat.of().formatHex(digest.digest()).equalsIgnoreCase(sha512)) {
            Files.deleteIfExists(part);
            throw new IOException("Prüfsumme stimmt nicht überein: " + target.getFileName());
        }
        Files.move(part, target, StandardCopyOption.REPLACE_EXISTING);
    }

    private static MessageDigest newSha512() {
        try {
            return MessageDigest.getInstance("SHA-512");
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private static String enc(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }
}
