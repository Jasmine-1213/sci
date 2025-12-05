package com.example.cia.parser.config;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 解析器运行时配置
 */
public class ParserRuntimeConfig {

    private String versionId;
    private String sourceRoot;
    /**
     */
    private List<String> moduleIncludes = new ArrayList<>();
    private GraphIngestConfig graphIngest = new GraphIngestConfig();
    private TradeCodeConfig tradeCode = new TradeCodeConfig();
    private BytecodeConfig bytecode = new BytecodeConfig();

    public String getVersionId() { return versionId; }
    public void setVersionId(final String versionId) { this.versionId = versionId; }

    public String getSourceRoot() { return sourceRoot; }
    public void setSourceRoot(final String sourceRoot) { this.sourceRoot = sourceRoot; }


    /**
     * 需要处理的模块列表；为空表示全量处理
     */
    public List<String> getModuleIncludes() { return Collections.unmodifiableList(moduleIncludes); }
    public void setModuleIncludes(final List<String> moduleIncludes) {
        this.moduleIncludes = moduleIncludes == null ? new ArrayList<>() : new ArrayList<>(moduleIncludes);
    }

    public GraphIngestConfig getGraphIngest() { return graphIngest; }
    public void setGraphIngest(final GraphIngestConfig graphIngest) {
        this.graphIngest = graphIngest == null ? new GraphIngestConfig() : graphIngest;
    }

    public TradeCodeConfig getTradeCode() { return tradeCode; }
    public void setTradeCode(final TradeCodeConfig tradeCode) {
        this.tradeCode = tradeCode == null ? new TradeCodeConfig() : tradeCode;
    }

    public BytecodeConfig getBytecode() { return bytecode; }
    public void setBytecode(final BytecodeConfig bytecode) { this.bytecode = bytecode == null ? new BytecodeConfig() : bytecode; }
}



