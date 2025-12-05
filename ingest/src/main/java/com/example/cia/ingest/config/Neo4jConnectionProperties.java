package com.example.cia.ingest.config;

import java.util.Objects;

/**
 * Neo4j 连接属性配置。
 */
public final class Neo4jConnectionProperties {

    private final String uri;
    private final String username;
    private final String password;
    private final boolean useEncryption;
    private final int maxConnectionPoolSize;

    private Neo4jConnectionProperties(final Builder builder) {
        this.uri = builder.uri;
        this.username = builder.username;
        this.password = builder.password;
        this.useEncryption = builder.useEncryption;
        this.maxConnectionPoolSize = builder.maxConnectionPoolSize;
    }

    /**
     * 构造属性 Builder。
     */
    public static Builder builder() {
        return new Builder();
    }

    /**
     * 校验必填的连接参数。
     */
    public void validate() {
        if (uri == null || uri.trim().isEmpty()) {
            throw new IllegalArgumentException("Neo4j uri 不能为空");
        }
        if (username == null || username.trim().isEmpty()) {
            throw new IllegalArgumentException("Neo4j 用户名不能为空");
        }
        if (password == null) {
            throw new IllegalArgumentException("Neo4j 密码不能为空");
        }
        if (maxConnectionPoolSize <= 0) {
            throw new IllegalArgumentException("maxConnectionPoolSize 必须大于 0");
        }
    }

    public String getUri() {
        return uri;
    }

    public String getUsername() {
        return username;
    }

    public String getPassword() {
        return password;
    }

    public boolean isUseEncryption() {
        return useEncryption;
    }

    public int getMaxConnectionPoolSize() {
        return maxConnectionPoolSize;
    }

    /**
     * Builder 实现。
     */
    public static final class Builder {

        private String uri;
        private String username;
        private String password;
        private boolean useEncryption;
        private int maxConnectionPoolSize = 50;

        private Builder() {
        }

        public Builder uri(final String uri) {
            this.uri = Objects.requireNonNull(uri, "uri");
            return this;
        }

        public Builder username(final String username) {
            this.username = Objects.requireNonNull(username, "username");
            return this;
        }

        public Builder password(final String password) {
            this.password = Objects.requireNonNull(password, "password");
            return this;
        }

        public Builder useEncryption(final boolean useEncryption) {
            this.useEncryption = useEncryption;
            return this;
        }

        public Builder maxConnectionPoolSize(final int maxConnectionPoolSize) {
            this.maxConnectionPoolSize = maxConnectionPoolSize;
            return this;
        }

        public Neo4jConnectionProperties build() {
            return new Neo4jConnectionProperties(this);
        }
    }
}
