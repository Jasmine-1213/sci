package com.example.cia.parser.model;

/**
 * 表示解析过程中识别到的方法调用类型。
 */
public enum CallType {
    /** 完全基于源码静态解析得到的调用。 */
    SOURCE,
    /** 通过字节码（如第三方 Jar）分析得到的调用。 */
    BYTECODE,
    /** 静态解析无法完全确定时的启发式结果。 */
    HEURISTIC
}
