package com.example.cia.parser.graph.pipeline;

import com.example.cia.ingest.model.GraphNodeReference;
import com.example.cia.parser.config.BytecodeConfig;
import com.example.cia.parser.graph.GraphModelBuilder;

/**
 * Context shared across graph build sections.
 */
public final class GraphBuildContext {
    private final String versionId;
    private final String moduleName;
    private final GraphNodeReference versionRef;
    private final GraphNodeReference moduleRef;
    private final GraphModelBuilder.GraphAccumulator accumulator;
    private final BytecodeConfig bytecodeConfig;

    public GraphBuildContext(final String versionId,
                               final String moduleName,
                               final GraphNodeReference versionRef,
                               final GraphNodeReference moduleRef,
                               final GraphModelBuilder.GraphAccumulator accumulator,
                               final BytecodeConfig bytecodeConfig) {
        this.versionId = versionId;
        this.moduleName = moduleName;
        this.versionRef = versionRef;
        this.moduleRef = moduleRef;
        this.accumulator = accumulator;
        this.bytecodeConfig = bytecodeConfig;
    }

    public String getVersionId() { return versionId; }
    public String getModuleName() { return moduleName; }
    public GraphNodeReference getVersionRef() { return versionRef; }
    public GraphNodeReference getModuleRef() { return moduleRef; }
    public GraphModelBuilder.GraphAccumulator getAccumulator() { return accumulator; }
    public BytecodeConfig getBytecodeConfig() { return bytecodeConfig; }
}


