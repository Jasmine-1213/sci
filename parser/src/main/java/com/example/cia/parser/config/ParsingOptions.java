package com.example.cia.parser.config;

import com.example.cia.parser.model.ModuleComponentDependency;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * 鎻忚堪鍗曚釜鐗堟湰瑙ｆ瀽鑼冨洿鐨勯厤缃璞°€?
 */
public final class ParsingOptions {

    private final Path sourceRoot;
    private final Path resourcesRoot;
    private final List<Path> jarFiles;
    private final List<Path> additionalSourceRoots;
    private final String versionId;
    private final String moduleName;
    private final String moduleGroupId;
    private final String moduleArtifactId;
    private final String moduleVersion;
    private final String modulePackaging;
    private final List<ModuleComponentDependency> moduleDependencies;
    private final TradeCodeParsingOptions tradeCodeOptions;
    private final java.util.List<String> internalModuleNames;
    private final java.util.List<String> internalModuleDirectNames;

    private ParsingOptions(final Builder builder) {
        this.sourceRoot = builder.sourceRoot;
        this.resourcesRoot = builder.resourcesRoot;
        this.jarFiles = Collections.unmodifiableList(new ArrayList<>(builder.jarFiles));
        this.additionalSourceRoots = Collections.unmodifiableList(new ArrayList<>(builder.additionalSourceRoots));
        this.versionId = builder.versionId;
        this.moduleName = builder.moduleName;
        this.moduleGroupId = builder.moduleGroupId;
        this.moduleArtifactId = builder.moduleArtifactId;
        this.moduleVersion = builder.moduleVersion;
        this.modulePackaging = builder.modulePackaging;
        this.moduleDependencies = Collections.unmodifiableList(new ArrayList<>(builder.moduleDependencies));
        this.tradeCodeOptions = builder.tradeCodeOptions;
        this.internalModuleNames = java.util.Collections.unmodifiableList(new java.util.ArrayList<>(builder.internalModuleNames));
        this.internalModuleDirectNames = java.util.Collections.unmodifiableList(new java.util.ArrayList<>(builder.internalModuleDirectNames));
    }

    /**
     * 鍒涘缓閰嶇疆鏋勯€犲櫒銆?
     */
    public static Builder builder() {
        return new Builder();
    }

    /**
     * 鏍￠獙蹇呭～璺緞涓庣増鏈俊鎭€?
     */
    public void validate() {
        if (versionId == null || versionId.trim().isEmpty()) {
            throw new IllegalArgumentException("versionId 涓嶈兘涓虹┖");
        }
        if (sourceRoot == null || !Files.isDirectory(sourceRoot)) {
            throw new IllegalArgumentException("sourceRoot 蹇呴』鏄瓨鍦ㄧ殑鐩綍");
        }
        if (resourcesRoot != null && !Files.isDirectory(resourcesRoot)) {
            throw new IllegalArgumentException("resourcesRoot 蹇呴』鏄瓨鍦ㄧ殑鐩綍");
        }
        for (final Path extra : getAdditionalSourceRoots()) {
            if (!Files.isDirectory(extra)) {
                throw new IllegalArgumentException("additionalSourceRoot ������ЧĿ¼: " + extra);
            }
        }
        for (final Path jar : jarFiles) {
            if (!Files.isRegularFile(jar)) {
                throw new IllegalArgumentException("Jar 鏂囦欢涓嶅瓨�? " + jar);
            }
        }
        if (tradeCodeOptions != null && tradeCodeOptions.getUnifiedEntry().isEnabled()) {
            final String routesLocation = tradeCodeOptions.getUnifiedEntry().getRoutesLocation();
            if (routesLocation == null || routesLocation.trim().isEmpty()) {
                throw new IllegalArgumentException(
                        "tradeCode.unifiedEntry.routes must be configured when unified entry is enabled");
            }
        }
    }

    public Path getSourceRoot() {
        return sourceRoot;
    }

    public Path getResourcesRoot() {
        return resourcesRoot;
    }

    public List<Path> getJarFiles() {
        return jarFiles;
    }

    /**
     * 额外的源码根目录（多模块解析）。
     */
    public List<Path> getAdditionalSourceRoots() {
        return additionalSourceRoots;
    }

    public String getVersionId() {
        return versionId;
    }

    public String getModuleName() {
        return moduleName;
    }

    public String getModuleGroupId() {
        return moduleGroupId;
    }

    public String getModuleArtifactId() {
        return moduleArtifactId;
    }

    public String getModuleVersion() {
        return moduleVersion;
    }

    public String getModulePackaging() {
        return modulePackaging;
    }

    public List<ModuleComponentDependency> getModuleDependencies() {
        return moduleDependencies;
    }

    public TradeCodeParsingOptions getTradeCodeOptions() {
        return tradeCodeOptions;
    }

    public java.util.List<String> getInternalModuleNames() {
        return internalModuleNames;
    }

    public java.util.List<String> getInternalModuleDirectNames() {
        return internalModuleDirectNames;
    }
    /**
     * 瑙ｆ瀽閰嶇疆鏋勫缓鍣ㄣ€?
     */
    public static final class Builder {

        private Path sourceRoot;
        private Path resourcesRoot;
        private List<Path> jarFiles = new ArrayList<>();
        private List<Path> additionalSourceRoots = new ArrayList<>();
        private String versionId;
        private String moduleName;
        private String moduleGroupId;
        private String moduleArtifactId;
        private String moduleVersion;
        private String modulePackaging;
        private List<ModuleComponentDependency> moduleDependencies = new ArrayList<>();
        private TradeCodeParsingOptions tradeCodeOptions = TradeCodeParsingOptions.builder().build();
        private java.util.List<String> internalModuleNames = new java.util.ArrayList<>();
        private java.util.List<String> internalModuleDirectNames = new java.util.ArrayList<>();

        private Builder() {
        }

        public Builder sourceRoot(final Path sourceRoot) {
            this.sourceRoot = Objects.requireNonNull(sourceRoot, "sourceRoot");
            return this;
        }

        public Builder resourcesRoot(final Path resourcesRoot) {
            this.resourcesRoot = resourcesRoot;
            return this;
        }

        /**
         * 设置多模块的额外源码根目录集合。
         */
        public Builder additionalSourceRoots(final List<Path> sourceRoots) {
            this.additionalSourceRoots = new ArrayList<>(Objects.requireNonNull(sourceRoots, "additionalSourceRoots"));
            return this;
        }

        /**
         * 增加一个源码根目录。
         */
        public Builder addAdditionalSourceRoot(final Path sourceRoot) {
            this.additionalSourceRoots.add(Objects.requireNonNull(sourceRoot, "additionalSourceRoot"));
            return this;
        }

        public Builder jarFiles(final List<Path> jarFiles) {
            this.jarFiles = new ArrayList<>(Objects.requireNonNull(jarFiles, "jarFiles"));
            return this;
        }

        public Builder addJarFile(final Path jarFile) {
            this.jarFiles.add(Objects.requireNonNull(jarFile, "jarFile"));
            return this;
        }

        public Builder versionId(final String versionId) {
            this.versionId = Objects.requireNonNull(versionId, "versionId");
            return this;
        }

        public Builder moduleName(final String moduleName) {
            this.moduleName = moduleName;
            return this;
        }

        public Builder moduleGroupId(final String moduleGroupId) {
            this.moduleGroupId = moduleGroupId;
            return this;
        }

        public Builder moduleArtifactId(final String moduleArtifactId) {
            this.moduleArtifactId = moduleArtifactId;
            return this;
        }

        public Builder moduleVersion(final String moduleVersion) {
            this.moduleVersion = moduleVersion;
            return this;
        }

        public Builder modulePackaging(final String modulePackaging) {
            this.modulePackaging = modulePackaging;
            return this;
        }
        public Builder moduleDependencies(final List<ModuleComponentDependency> moduleDependencies) {
            this.moduleDependencies = new ArrayList<>(Objects.requireNonNull(moduleDependencies, "moduleDependencies"));
            return this;
        }

        public Builder internalModuleNames(final java.util.List<String> names) {
            this.internalModuleNames = new java.util.ArrayList<>(names == null ? java.util.Collections.emptyList() : names);
            return this;
        }

        public Builder internalModuleDirectNames(final java.util.List<String> names) {
            this.internalModuleDirectNames = new java.util.ArrayList<>(names == null ? java.util.Collections.emptyList() : names);
            return this;
        }

        public Builder tradeCodeOptions(final TradeCodeParsingOptions tradeCodeOptions) {
            this.tradeCodeOptions = tradeCodeOptions == null
                    ? TradeCodeParsingOptions.builder().build()
                    : tradeCodeOptions;
            return this;
        }

        public ParsingOptions build() {
            return new ParsingOptions(this);
        }
    }
}






