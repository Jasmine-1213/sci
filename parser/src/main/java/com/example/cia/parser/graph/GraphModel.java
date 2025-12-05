package com.example.cia.parser.graph;

import com.example.cia.ingest.model.GraphNode;
import com.example.cia.ingest.model.GraphRelationship;
import java.util.Collections;
import java.util.List;

/**
 * 保存解析阶段生成的节点与关系集合，供图数据库批量写入使用。
 */
public final class GraphModel {

    private final List<GraphNode> nodes;
    private final List<GraphRelationship> relationships;

    public GraphModel(final List<GraphNode> nodes, final List<GraphRelationship> relationships) {
        this.nodes = Collections.unmodifiableList(nodes);
        this.relationships = Collections.unmodifiableList(relationships);
    }

    public List<GraphNode> getNodes() {
        return nodes;
    }

    public List<GraphRelationship> getRelationships() {
        return relationships;
    }
}
