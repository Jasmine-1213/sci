package com.example.cia.parser.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 聚合解析阶段的总览输出，供后续写库阶段使用。
 */
public final class ParsingSummary {

    private final String versionId;
    private final String moduleName;
    private final String moduleGroupId;
    private final String moduleArtifactId;
    private final String moduleVersion;
    private final String modulePackaging;
    private final List<ParsedClass> classes;
    private final List<ParsedSqlStatement> sqlStatements;
    private final List<HttpServiceEndpoint> httpServices;
    private final List<ModuleComponentDependency> moduleDependencies;
    private final List<String> internalModuleNames;
    private final List<String> internalModuleDirectNames;

    public ParsingSummary(final Builder builder) {
        this.versionId = builder.versionId;
        this.moduleName = builder.moduleName;
        this.moduleGroupId = builder.moduleGroupId;
        this.moduleArtifactId = builder.moduleArtifactId;
        this.moduleVersion = builder.moduleVersion;
        this.modulePackaging = builder.modulePackaging;
        this.classes = Collections.unmodifiableList(new ArrayList<>(builder.classes));
        this.sqlStatements = Collections.unmodifiableList(new ArrayList<>(builder.sqlStatements));
        this.httpServices = Collections.unmodifiableList(new ArrayList<>(builder.httpServices));
        this.moduleDependencies = Collections.unmodifiableList(new ArrayList<>(builder.moduleDependencies));
        this.internalModuleNames = Collections.unmodifiableList(new ArrayList<>(builder.internalModuleNames));
        this.internalModuleDirectNames = Collections.unmodifiableList(new ArrayList<>(builder.internalModuleDirectNames));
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

    public List<ParsedClass> getClasses() {
        return classes;
    }

    public List<ParsedSqlStatement> getSqlStatements() {
        return sqlStatements;
    }

    public List<HttpServiceEndpoint> getHttpServices() {
        return httpServices;
    }

    public List<ModuleComponentDependency> getModuleDependencies() {
        return moduleDependencies;
    }

    public List<String> getInternalModuleNames() {
        return internalModuleNames;
    }

    public List<String> getInternalModuleDirectNames() {
        return internalModuleDirectNames;
    }

    /**
     * {@link ParsingSummary} 的构建器。
     */
    public static final class Builder {

        private String versionId;
        private String moduleName;
        private String moduleGroupId;
        private String moduleArtifactId;
        private String moduleVersion;
        private String modulePackaging;
        private List<ParsedClass> classes = new ArrayList<>();
        private List<ParsedSqlStatement> sqlStatements = new ArrayList<>();
        private List<HttpServiceEndpoint> httpServices = new ArrayList<>();
        private List<ModuleComponentDependency> moduleDependencies = new ArrayList<>();
        private List<String> internalModuleNames = new ArrayList<>();
        private List<String> internalModuleDirectNames = new ArrayList<>();

        public Builder versionId(final String versionId) {
            this.versionId = versionId;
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

        public Builder addClass(final ParsedClass parsedClass) {
            this.classes.add(parsedClass);
            return this;
        }

        public Builder classes(final List<ParsedClass> classes) {
            this.classes = new ArrayList<>(classes);
            return this;
        }

        public Builder addSqlStatement(final ParsedSqlStatement sqlStatement) {
            this.sqlStatements.add(sqlStatement);
            return this;
        }

        public Builder sqlStatements(final List<ParsedSqlStatement> sqlStatements) {
            this.sqlStatements = new ArrayList<>(sqlStatements);
            return this;
        }

        public Builder httpServices(final List<HttpServiceEndpoint> httpServices) {
            this.httpServices = new ArrayList<>(httpServices);
            return this;
        }

        public Builder moduleDependencies(final List<ModuleComponentDependency> dependencies) {
            this.moduleDependencies = new ArrayList<>(dependencies);
            return this;
        }

        public Builder internalModuleNames(final List<String> names) {
            this.internalModuleNames = new ArrayList<>(names == null ? Collections.emptyList() : names);
            return this;
        }

        public Builder internalModuleDirectNames(final List<String> names) {
            this.internalModuleDirectNames = new ArrayList<>(names == null ? Collections.emptyList() : names);
            return this;
        }

        public ParsingSummary build() {
            return new ParsingSummary(this);
        }
    }
}