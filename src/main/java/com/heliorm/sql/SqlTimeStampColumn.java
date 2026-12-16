package com.heliorm.sql;

import java.sql.JDBCType;

public class SqlTimeStampColumn extends SqlColumn implements TimeStampColumn{

    private final int precision;

    SqlTimeStampColumn(Table table, String name, JDBCType jdbcType, boolean nullable, String defaultValue, int precision) {
        super(table, name, jdbcType, nullable, defaultValue, false);
        this.precision = precision;
    }

    @Override
    public int precision() {
        return precision;
    }
}
