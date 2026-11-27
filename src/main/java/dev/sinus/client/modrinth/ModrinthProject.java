package dev.sinus.client.modrinth;

import com.google.gson.annotations.SerializedName;

import java.util.List;

public record ModrinthProject(
        @SerializedName("project_id") String projectId,
        String slug,
        String title,
        String description,
        String author,
        int downloads,
        int follows,
        @SerializedName("icon_url") String iconUrl,
        List<String> categories,
        @SerializedName("client_side") String clientSide,
        @SerializedName("server_side") String serverSide,
        @SerializedName("date_modified") String dateModified
) {
    /** Kompakte Darstellung, z. B. 1.2M, 34.5K. */
    public String formattedDownloads() {
        if (downloads >= 1_000_000) return String.format("%.1fM", downloads / 1_000_000.0);
        if (downloads >= 1_000) return String.format("%.1fK", downloads / 1_000.0);
        return Integer.toString(downloads);
    }
}
