package com.example.cia.ingest.service;

import com.example.cia.ingest.exception.IngestException;
import com.example.cia.ingest.model.GraphNode;
import com.example.cia.ingest.model.GraphNodeReference;
import com.example.cia.ingest.model.GraphRelationship;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import org.neo4j.driver.Driver;
import org.neo4j.driver.Session;
import org.neo4j.driver.TransactionWork;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 将解析结果写入 Neo4j，负责节点与关系的幂等落库。
 */
public class Neo4jIngestService {

    private static final Logger LOGGER = LoggerFactory.getLogger(Neo4jIngestService.class);

    private final Driver driver;

    /**
     * 使用已配置好的 Neo4j {@link Driver} 构造服务。
     */
    public Neo4jIngestService(final Driver driver) {
        this.driver = Objects.requireNonNull(driver, "driver");
    }

    /**
     * 以事务方式写入节点与关系，保证批次一致性。
     */
    public void ingestGraph(final List<GraphNode> nodes, final List<GraphRelationship> relationships) {
        Objects.requireNonNull(nodes, "nodes");
        Objects.requireNonNull(relationships, "relationships");
        try (Session session = driver.session()) {
            session.writeTransaction((TransactionWork<Void>) transaction -> {
                nodes.forEach(node -> transaction.run(buildNodeStatement(node), buildNodeParameters(node)));
                relationships.forEach(relationship -> transaction.run(buildRelationshipStatement(relationship),
                    buildRelationshipParameters(relationship)));
                return null;
            });
            LOGGER.info("Neo4j 写入完成，节点：{}，关系：{}", nodes.size(), relationships.size());
        } catch (RuntimeException runtimeException) {
            LOGGER.error("Neo4j 写入失败", runtimeException);
            throw new IngestException("Neo4j 写入失败", runtimeException);
        }
    }

    /**
     * 生成节点 MERGE 语句。
     */
    private String buildNodeStatement(final GraphNode node) {
        final GraphNodeReference reference = node.getReference();
        final String label = sanitizeLabel(reference.getLabel());
        final String key = sanitizeProperty(reference.getKeyProperty());
        return String.format(Locale.ENGLISH,
            "MERGE (n:%s { %s: $keyValue }) SET n += $properties",
            label, key);
    }

    /**
     * 生成关系 MERGE 语句。
     */
    private String buildRelationshipStatement(final GraphRelationship relationship) {
        final GraphNodeReference startRef = relationship.getStartNode();
        final GraphNodeReference endRef = relationship.getEndNode();
        final String startLabel = sanitizeLabel(startRef.getLabel());
        final String endLabel = sanitizeLabel(endRef.getLabel());
        final String startKey = sanitizeProperty(startRef.getKeyProperty());
        final String endKey = sanitizeProperty(endRef.getKeyProperty());
        final String relType = sanitizeLabel(relationship.getType());
        return String.format(Locale.ENGLISH,
            "MERGE (start:%s { %s: $startKeyValue }) "
                + "MERGE (end:%s { %s: $endKeyValue }) "
                + "MERGE (start)-[r:%s]->(end) SET r += $properties",
            startLabel, startKey, endLabel, endKey, relType);
    }

    /**
     * 组装节点参数。
     */
    private Map<String, Object> buildNodeParameters(final GraphNode node) {
        final GraphNodeReference reference = node.getReference();
        final Map<String, Object> params = new HashMap<>();
        params.put("keyValue", reference.getKeyValue());
        params.put("properties", node.getProperties());
        return params;
    }

    /**
     * 组装关系参数。
     */
    private Map<String, Object> buildRelationshipParameters(final GraphRelationship relationship) {
        final Map<String, Object> params = new HashMap<>();
        params.put("startKeyValue", relationship.getStartNode().getKeyValue());
        params.put("endKeyValue", relationship.getEndNode().getKeyValue());
        params.put("properties", relationship.getProperties());
        return params;
    }

    /**
     * 清理标签名称，避免 Cypher 注入。
     */
    private String sanitizeLabel(final String label) {
        return label.replaceAll("[^A-Za-z0-9_]", "");
    }

    /**
     * 清理属性名称，避免 Cypher 注入。
     */
    private String sanitizeProperty(final String property) {
        return property.replaceAll("[^A-Za-z0-9_]", "");
    }
}
