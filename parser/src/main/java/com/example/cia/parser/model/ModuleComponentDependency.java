package com.example.cia.parser.model;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * 模块级组件依赖记录，包含声明版本与仲裁版本信息，用于构建运行时的组件调用图。
 */
public final class ModuleComponentDependency {

    private final String groupId;
    private final String artifactId;
    private final String componentKey;
    private final String requestedVersion;
    private final String resolvedVersion;
    private final String scope;
    private final String classifier;
    private final boolean transitive;
    private final boolean conflict;
    private final List<String> conflictVersions;
    private final String requestedGav;
    private final String resolvedGav;
    private final Path jarPath;

    private ModuleComponentDependency(final Builder builder) {
        this.groupId = builder.groupId;
        this.artifactId = builder.artifactId;
        this.componentKey = buildComponentKey(groupId, artifactId);
        this.requestedVersion = normalize(builder.requestedVersion);
        final String resolvedFallback =
            builder.resolvedVersion != null ? builder.resolvedVersion : builder.requestedVersion;
        this.resolvedVersion = normalize(resolvedFallback);
        this.scope = builder.scope;
        this.classifier = normalize(builder.classifier);
        this.transitive = builder.transitive;
        final boolean versionConflict =
            requestedVersion != null && resolvedVersion != null && !Objects.equals(requestedVersion, resolvedVersion);
        final boolean hasConflictVersions = !builder.conflictVersions.isEmpty();
        this.conflict = builder.conflict || versionConflict || hasConflictVersions;
        this.conflictVersions = Collections.unmodifiableList(new ArrayList<>(builder.conflictVersions));
        this.requestedGav = buildGav(groupId, artifactId, requestedVersion);
        this.resolvedGav = buildGav(groupId, artifactId, resolvedVersion);
        this.jarPath = builder.jarPath;
    }

    public static Builder builder(final String groupId, final String artifactId) {
        return new Builder(groupId, artifactId);
    }

    public String getGroupId() {
        return groupId;
    }

    public String getArtifactId() {
        return artifactId;
    }

    /**
     * 返回 groupId:artifactId 形式的组件标识，用于依赖映射与查询。
     */
    public String getComponentKey() {
        return componentKey;
    }

    public String getRequestedVersion() {
        return requestedVersion;
    }

    public String getResolvedVersion() {
        return resolvedVersion;
    }

    public String getScope() {
        return scope;
    }

    public String getClassifier() {
        return classifier;
    }

    public boolean isTransitive() {
        return transitive;
    }

    public boolean isConflict() {
        return conflict;
    }

    public List<String> getConflictVersions() {
        return conflictVersions;
    }

    public String getRequestedGav() {
        return requestedGav;
    }

    public String getResolvedGav() {
        return resolvedGav;
    }

    public Path getJarPath() {
        return jarPath;
    }

    private static String buildComponentKey(final String groupId, final String artifactId) {
        return groupId + ":" + artifactId;
    }

    private static String buildGav(final String groupId, final String artifactId, final String version) {
        if (version == null || version.isEmpty()) {
            return buildComponentKey(groupId, artifactId);
        }
        return groupId + ":" + artifactId + ":" + version;
    }

    private static String normalize(final String value) {
        if (value == null) {
            return null;
        }
        final String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    /**
     * 通过建造者模式暴露扩展点，便于附加更多依赖元数据。
     */
    public static final class Builder {

        private final String groupId;
        private final String artifactId;
        private String requestedVersion;
        private String resolvedVersion;
        private String scope;
        private String classifier;
        private boolean transitive;
        private boolean conflict;
        private final Set<String> conflictVersions = new LinkedHashSet<>();
        private Path jarPath;

        private Builder(final String groupId, final String artifactId) {
            this.groupId = Objects.requireNonNull(groupId, "groupId");
            this.artifactId = Objects.requireNonNull(artifactId, "artifactId");
        }

        public Builder requestedVersion(final String requestedVersion) {
            this.requestedVersion = requestedVersion;
            return this;
        }

        public Builder resolvedVersion(final String resolvedVersion) {
            this.resolvedVersion = resolvedVersion;
            return this;
        }

        public Builder scope(final String scope) {
            this.scope = scope;
            return this;
        }

        public Builder classifier(final String classifier) {
            this.classifier = classifier;
            return this;
        }

        public Builder transitive(final boolean transitive) {
            this.transitive = transitive;
            return this;
        }

        public Builder conflict(final boolean conflict) {
            this.conflict = conflict;
            return this;
        }

        public Builder addConflictVersion(final String version) {
            final String normalized = normalize(version);
            if (normalized != null) {
                conflictVersions.add(normalized);
            }
            return this;
        }

        public Builder conflictVersions(final Collection<String> versions) {
            if (versions != null) {
                for (final String version : versions) {
                    addConflictVersion(version);
                }
            }
            return this;
        }

        public Builder jarPath(final Path jarPath) {
            this.jarPath = jarPath;
            return this;
        }

        public ModuleComponentDependency build() {
            return new ModuleComponentDependency(this);
        }
    }
}
