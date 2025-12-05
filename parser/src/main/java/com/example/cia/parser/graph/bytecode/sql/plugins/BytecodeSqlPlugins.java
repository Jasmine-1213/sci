package com.example.cia.parser.graph.bytecode.sql.plugins;

import com.example.cia.parser.graph.bytecode.sql.BytecodeSqlPlugin;
import java.util.Collections;
import java.util.List;

/**
 * Factory for built-in SQL bytecode plugins. Initially empty.
 */
public final class BytecodeSqlPlugins {
    private BytecodeSqlPlugins() {}

    public static List<BytecodeSqlPlugin> createDefault() {
        return java.util.Arrays.asList(
            new MyBatisXmlBytecodeSqlPlugin(),
            new MyBatisAnnotationBytecodeSqlPlugin(),
            new JdbcTemplateBytecodeSqlPlugin(),
            new MyBatisPlusBytecodeSqlPlugin()
        );
    }
}




