package com.heliorm.sql;

import java.sql.JDBCType;

public final class TestDateTimeColumn extends TestColumn implements DateTimeColumn{

    private int precision;


    public TestDateTimeColumn(Table table, String name, JDBCType jdbcType) {
        super(table, name, jdbcType);
    }

    public TestDateTimeColumn(Table table, String name, JDBCType jdbcType, boolean nullable, String defaultValue) {
        super(table, name, jdbcType, nullable, defaultValue, false, false, null);
    }

    public TestDateTimeColumn(Table table, String name, JDBCType jdbcType, boolean nullable) {
        super(table, name, jdbcType, nullable, false,false);
    }

    TestDateTimeColumn withPrecision(int precision) {
        this.precision = precision;
        return this;
    }

    @Override
    public int precision() {
        return precision;
    }
}
