package com.heliorm.sql;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

final class TestIndex implements Index {

    private final Table table;
    private final String name;
    private final boolean unique;
    private final Map<String, Column> columns;
    private final Map<String, Integer> prefixes = new java.util.HashMap<>();

    public TestIndex(Table table, String name, boolean unique) {
        this.table = table;
        this.name = name;
        this.unique = unique;
        this.columns = new LinkedHashMap<>();
    }

    @Override
    public String name() {
        return name;
    }

    @Override
    public Table table() {
        return table;
    }

    @Override
    public Set<Column> columns() {
        return new LinkedHashSet<>(columns.values());
    }

    @Override
    public boolean unique() {
        return unique;
    }

    void addColumn(Column column) {
        columns.put(column.name(), column);
    }

    void addColumn(Column column, int prefixLength) {
        columns.put(column.name(), column);
        prefixes.put(column.name(), prefixLength);
    }

    @Override
    public java.util.OptionalInt prefixLength(Column column) {
        var length = prefixes.get(column.name());
        return length == null ? java.util.OptionalInt.empty() : java.util.OptionalInt.of(length);
    }
}