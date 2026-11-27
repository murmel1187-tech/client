package dev.sinus.client.modrinth;

import java.util.Map;

public record ModrinthFile(
        Map<String, String> hashes,
        String url,
        String filename,
        boolean primary,
        long size
) {
}
