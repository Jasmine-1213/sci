package com.example.cia.ingest.autoconfigure;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "cia.ingest.neo4j")
public class Neo4jIngestProperties {
    /** Enable auto-configured Neo4j ingest. */
    private boolean enabled = true;
    /** Bolt URI, e.g. bolt://localhost:7687 */
    private String uri;
    private String username;
    private String password;
    private boolean useEncryption = false;
    private int maxConnectionPoolSize = 50;

    public boolean isEnabled() { return enabled; }
    public void setEnabled(boolean enabled) { this.enabled = enabled; }
    public String getUri() { return uri; }
    public void setUri(String uri) { this.uri = uri; }
    public String getUsername() { return username; }
    public void setUsername(String username) { this.username = username; }
    public String getPassword() { return password; }
    public void setPassword(String password) { this.password = password; }
    public boolean isUseEncryption() { return useEncryption; }
    public void setUseEncryption(boolean useEncryption) { this.useEncryption = useEncryption; }
    public int getMaxConnectionPoolSize() { return maxConnectionPoolSize; }
    public void setMaxConnectionPoolSize(int maxConnectionPoolSize) { this.maxConnectionPoolSize = maxConnectionPoolSize; }
}
