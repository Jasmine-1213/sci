package com.example.cia.parser.model;

/**
 * SQL 字段角色枚举，表示某个 SQL 中字段出现的位置/用途。
 * INSERT/UPDATE/SELECT/WHERE/JOIN/GROUP/ORDER 分别对应常见子句。
 */
public enum SqlColumnRole {
    INSERT,
    UPDATE,
    SELECT,
    WHERE,
    JOIN,
    GROUP,
    ORDER
}