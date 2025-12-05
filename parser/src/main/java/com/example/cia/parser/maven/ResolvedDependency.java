package com.example.cia.parser.maven;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * 封装 Maven dependency:list 与 dependency:tree 解析得到的单条依赖信息。
 */
public final class ResolvedDependency {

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
    private final Path filePath;
    private final String requestedGav;
    private final String resolvedGav;

    private ResolvedDependency(final Builder builder) {
        this.groupId = builder.groupId;
        this.artifactId = builder.artifactId;
        this.componentKey = buildComponentKey(groupId, artifactId);
        this.requestedVersion = normalize(builder.requestedVersion);
        this.resolvedVersion = normalize(builder.resolvedVersion);
        this.scope = builder.scope;
        this.classifier = normalize(builder.classifier);
        this.transitive = builder.transitive;
        final boolean versionMismatch = versionsDiffer(requestedVersion, resolvedVersion);
        final boolean hasConflictVersions = !builder.conflictVersions.isEmpty();
        this.conflict = builder.conflict || versionMismatch || hasConflictVersions;
        this.conflictVersions = Collections.unmodifiableList(new ArrayList<>(builder.conflictVersions));
        this.filePath = builder.filePath;
        this.requestedGav = buildGav(groupId, artifactId, requestedVersion);
        this.resolvedGav = buildGav(groupId, artifactId, resolvedVersion);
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
     * 返回 groupId:artifactId 形式的组件 Key，忽略版本。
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

    public Path getFilePath() {
        return filePath;
    }

    public String getRequestedGav() {
        return requestedGav;
    }

    public String getResolvedGav() {
        return resolvedGav;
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

    private static boolean versionsDiffer(final String requested, final String resolved) {
        return requested != null && resolved != null && !Objects.equals(requested, resolved);
    }

    private static String normalize(final String value) {
        if (value == null) {
            return null;
        }
        final String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    /**
     * 构建 {@link ResolvedDependency} 的建造者。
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
        private Path filePath;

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
            this.filePath = jarPath;
            return this;
        }

        String componentKey() {
            return buildComponentKey(groupId, artifactId);
        }

        public ResolvedDependency build() {
            return new ResolvedDependency(this);
        }
    }
}
