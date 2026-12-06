package com.heliorm.sql;

import java.sql.JDBCType;

public final class TestDecimalColumn extends TestColumn implements DecimalColumn{
    private final int precision;
    private final  int scale;

    public TestDecimalColumn(Table table, String name, JDBCType jdbcType) {
        super(table, name, jdbcType);
        this.precision = 18;
        this.scale = 2;
    }

    public TestDecimalColumn(Table table, String name, int precision, int scale, boolean nullable, String defaultValue) {
        super(table, name, JDBCType.DECIMAL, nullable, defaultValue, false, false, null);
        this.precision = precision;
        this.scale = scale;
    }

    public TestDecimalColumn(Table table, String name, int precision, int scale) {
        super(table, name, JDBCType.DECIMAL);
        this.precision = precision;
        this.scale = scale;
    }

    @Override
    public int precision() {
        return precision;
    }

    @Override
    public int scale() {
        return scale;
    }
}
