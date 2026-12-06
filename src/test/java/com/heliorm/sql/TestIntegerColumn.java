package com.heliorm.sql;

import java.sql.JDBCType;
import java.util.Collections;

public final class TestIntegerColumn extends TestColumn implements IntegerColumn{

    private boolean unsigned;

    /** This column, made unsigned. */
    public TestIntegerColumn asUnsigned() {
        this.unsigned = true;
        return this;
    }

    @Override
    public boolean unsigned() {
        return unsigned;
    }

    public TestIntegerColumn(Table table, String name, JDBCType jdbcType) {
        super(table, name, jdbcType);
    }

    public TestIntegerColumn(Table table, String name, JDBCType jdbcType, boolean nullable, boolean key, boolean autoIncrement) {
        super(table, name, jdbcType, nullable,  null, key, autoIncrement, Collections.emptySet());
    }

    public TestIntegerColumn(Table table, String name, JDBCType jdbcType, boolean nullable, String defaultValue, boolean key) {
        super(table, name, jdbcType, nullable,  defaultValue, key, false, Collections.emptySet());
    }

}
