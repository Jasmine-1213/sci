package com.example.cia.parser.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.dataformat.yaml.YAMLFactory;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 负责加载解析配置文件。
 */
public final class ParserConfigLoader {

    private static final Logger LOGGER = LoggerFactory.getLogger(ParserConfigLoader.class);
    private static final String DEFAULT_CONFIG_PATH = "parser-config.yml";

    private ParserConfigLoader() {
    }

    /**
     * 从默认路径或系统属性指定路径加载配置。
     */
    public static ParserRuntimeConfig loadConfig() {
        final String configPath = System.getProperty("parser.config", DEFAULT_CONFIG_PATH);
        final Path path = Paths.get(configPath).toAbsolutePath().normalize();
        final ObjectMapper mapper = new ObjectMapper(new YAMLFactory());
        if (Files.exists(path)) {
            LOGGER.info("加载解析配置文件：{}", path);
            try {
                return mapper.readValue(path.toFile(), ParserRuntimeConfig.class);
            } catch (IOException ioException) {
                throw new IllegalStateException("读取配置文件失败：" + path, ioException);
            }
        }

        // 尝试从类路径中读取
        LOGGER.info("未在文件系统找到配置，尝试从类路径读取：{}", configPath);
        try (java.io.InputStream stream = ParserConfigLoader.class.getClassLoader().getResourceAsStream(configPath)) {
            if (stream == null) {
                throw new IllegalStateException("找不到配置文件：" + configPath);
            }
            return mapper.readValue(stream, ParserRuntimeConfig.class);
        } catch (IOException ioException) {
            throw new IllegalStateException("读取配置文件失败：" + configPath, ioException);
        }
    }
}

