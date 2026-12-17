package com.heliorm.sql;

import java.sql.JDBCType;

final class SqlDateTimeColumn extends SqlColumn implements DateTimeColumn {

    private final int precision;

    SqlDateTimeColumn(Table table, String name, JDBCType jdbcType, boolean nullable, String defVal, int precision) {
        super(table, name, jdbcType, nullable, defVal, false);
        this.precision = precision;
    }

    @Override
    public int precision() {
        return precision;
    }
}
