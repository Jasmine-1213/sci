package com.example.cia.parser.graph;

/**
 * 图数据库写入器抽象，负责持久化解析结果。
 */
public interface GraphWriter extends AutoCloseable {

    /**
     * 将图结构写入目标图数据库。
     */
    void write(GraphModel model);

    @Override
    default void close() {
        // 默认无需额外释放资源
    }
}
