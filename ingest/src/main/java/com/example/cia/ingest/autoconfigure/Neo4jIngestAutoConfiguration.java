package com.example.cia.ingest.autoconfigure;

import com.example.cia.ingest.config.Neo4jConnectionProperties;
import com.example.cia.ingest.config.Neo4jDriverFactory;
import com.example.cia.ingest.service.Neo4jIngestService;
import org.neo4j.driver.Driver;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@ConditionalOnClass(Driver.class)
@EnableConfigurationProperties(Neo4jIngestProperties.class)
@ConditionalOnProperty(prefix = "cia.ingest.neo4j", name = "enabled", havingValue = "true", matchIfMissing = true)
public class Neo4jIngestAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    public Driver neo4jDriver(final Neo4jIngestProperties props) {
        final Neo4jConnectionProperties p = Neo4jConnectionProperties.builder()
                .uri(props.getUri())
                .username(props.getUsername())
                .password(props.getPassword())
                .useEncryption(props.isUseEncryption())
                .maxConnectionPoolSize(props.getMaxConnectionPoolSize())
                .build();
        return new Neo4jDriverFactory().createDriver(p);
    }

    @Bean
    @ConditionalOnMissingBean
    public Neo4jIngestService neo4jIngestService(final Driver driver) {
        return new Neo4jIngestService(driver);
    }
}
