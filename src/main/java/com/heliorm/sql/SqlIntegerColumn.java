package com.heliorm.sql;

import java.sql.JDBCType;

/** An implementation of an integer column read from SQL */
final class SqlIntegerColumn extends SqlColumn implements IntegerColumn {

    private final boolean unsigned;

    SqlIntegerColumn(Table table, String name, JDBCType jdbcType, boolean nullable, String defVal, boolean autoIncrement) {
        this(table, name, jdbcType, nullable, defVal, autoIncrement, false);
    }

    SqlIntegerColumn(Table table, String name, JDBCType jdbcType, boolean nullable, String defVal, boolean autoIncrement, boolean unsigned) {
        super(table, name, jdbcType, nullable, defVal, autoIncrement);
        this.unsigned = unsigned;
    }

    @Override
    public boolean unsigned() {
        return unsigned;
    }

}
