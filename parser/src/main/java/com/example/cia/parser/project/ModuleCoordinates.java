package com.example.cia.parser.project;

import java.util.Objects;

/**
 * 描述模块在 POM 中的关键信息。
 */
public final class ModuleCoordinates {

    private final String groupId;
    private final String artifactId;
    private final String packaging;
    private final String version;

    public ModuleCoordinates(final String groupId, final String artifactId, final String packaging,
                             final String version) {
        this.groupId = groupId;
        this.artifactId = Objects.requireNonNull(artifactId, "artifactId");
        this.packaging = packaging;
        this.version = version;
    }

    public String getGroupId() {
        return groupId;
    }

    public String getArtifactId() {
        return artifactId;
    }

    public String getPackaging() {
        return packaging;
    }

    public String getVersion() {
        return version;
    }
}
