package dev.sinus.client.modrinth;

import com.google.gson.annotations.SerializedName;

import java.util.List;

public record SearchResult(
        List<ModrinthProject> hits,
        int offset,
        int limit,
        @SerializedName("total_hits") int totalHits
) {
    public boolean hasMore() {
        return offset + hits.size() < totalHits;
    }
}
