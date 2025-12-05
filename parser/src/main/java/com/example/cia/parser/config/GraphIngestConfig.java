package com.example.cia.parser.config;

import java.util.Locale;
import java.util.Objects;

/**
 * 图谱落库相关配置，控制解析结果是否写入图数据库。
 */
public final class GraphIngestConfig {

    private boolean enabled;
    private String backend = "neo4j";
    private Neo4jConfig neo4j = new Neo4jConfig();

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(final boolean enabled) {
        this.enabled = enabled;
    }

    public String getBackend() {
        return backend;
    }

    public void setBackend(final String backend) {
        this.backend = backend == null ? "neo4j" : backend;
    }

    public Neo4jConfig getNeo4j() {
        return neo4j;
    }

    public void setNeo4j(final Neo4jConfig neo4j) {
        this.neo4j = neo4j == null ? new Neo4jConfig() : neo4j;
    }

    /**
     * 校验图谱写入配置，仅在启用时触发。
     */
    public void validate() {
        if (!enabled) {
            return;
        }
        if (!"neo4j".equalsIgnoreCase(backend)) {
            throw new IllegalStateException(
                String.format(Locale.CHINA, "暂不支持的图数据库类型: %s", backend));
        }
        neo4j.validate();
    }

    /**
     * Neo4j 连接参数定义。
     */
    public static final class Neo4jConfig {

        private String uri = "bolt://localhost:7687";
        private String username = "neo4j";
        private String password = "neo4j";
        private boolean useEncryption;
        private int maxConnectionPoolSize = 50;

        public String getUri() {
            return uri;
        }

        public void setUri(final String uri) {
            this.uri = Objects.requireNonNull(uri, "uri");
        }

        public String getUsername() {
            return username;
        }

        public void setUsername(final String username) {
            this.username = Objects.requireNonNull(username, "username");
        }

        public String getPassword() {
            return password;
        }

        public void setPassword(final String password) {
            this.password = Objects.requireNonNull(password, "password");
        }

        public boolean isUseEncryption() {
            return useEncryption;
        }

        public void setUseEncryption(final boolean useEncryption) {
            this.useEncryption = useEncryption;
        }

        public int getMaxConnectionPoolSize() {
            return maxConnectionPoolSize;
        }

        public void setMaxConnectionPoolSize(final int maxConnectionPoolSize) {
            this.maxConnectionPoolSize = maxConnectionPoolSize;
        }

        private void validate() {
            if (uri == null || uri.trim().isEmpty()) {
                throw new IllegalStateException("graphIngest.neo4j.uri 不能为空");
            }
            if (username == null || username.trim().isEmpty()) {
                throw new IllegalStateException("graphIngest.neo4j.username 不能为空");
            }
            if (password == null) {
                throw new IllegalStateException("graphIngest.neo4j.password 不能为空");
            }
            if (maxConnectionPoolSize <= 0) {
                throw new IllegalStateException("graphIngest.neo4j.maxConnectionPoolSize 必须大于 0");
            }
        }
    }
}
