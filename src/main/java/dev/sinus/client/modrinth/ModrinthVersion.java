package dev.sinus.client.modrinth;

import com.google.gson.annotations.SerializedName;

import java.util.List;

public record ModrinthVersion(
        String id,
        @SerializedName("project_id") String projectId,
        String name,
        @SerializedName("version_number") String versionNumber,
        @SerializedName("version_type") String versionType,
        @SerializedName("game_versions") List<String> gameVersions,
        List<String> loaders,
        List<ModrinthFile> files,
        List<Dependency> dependencies
) {

    public record Dependency(
            @SerializedName("version_id") String versionId,
            @SerializedName("project_id") String projectId,
            @SerializedName("file_name") String fileName,
            @SerializedName("dependency_type") String dependencyType
    ) {
        public boolean isRequired() {
            return "required".equals(dependencyType) && projectId != null;
        }
    }

    public ModrinthFile primaryFile() {
        if (files == null || files.isEmpty()) {
            throw new ModrinthException("Version " + versionNumber + " enthaelt keine Dateien.");
        }
        return files.stream().filter(ModrinthFile::primary).findFirst().orElse(files.get(0));
    }

    public List<Dependency> requiredDependencies() {
        if (dependencies == null) return List.of();
        return dependencies.stream().filter(Dependency::isRequired).toList();
    }
}
