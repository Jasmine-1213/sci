package com.example.cia.parser.model;

/**
 * SQL 语句的 CRUD 类型。
 */
public enum SqlCrudType {
    /** 读取（SELECT）操作。 */
    READ,
    /** 新增（INSERT）操作。 */
    CREATE,
    /** 更新（UPDATE）操作。 */
    UPDATE,
    /** 删除（DELETE）操作。 */
    DELETE,
    /** 无法确定的类型。 */
    UNKNOWN
}
