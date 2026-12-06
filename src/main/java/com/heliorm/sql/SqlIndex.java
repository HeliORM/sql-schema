package com.heliorm.sql;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.HashMap;
import java.util.Map;
import java.util.OptionalInt;
import java.util.Set;

/** Implementation of Index that is populated by reading from SQL
 *
 */
final class SqlIndex implements Index {

    private final Table table;
    private final String name;
    private final boolean unique;
    // LinkedHashMap, not HashMap: columns are added in the order DatabaseMetaData.getIndexInfo()
    // reports them (its ORDINAL_POSITION order), which is the index's real column order - a
    // composite index is only usable for a lookup on its leading column(s), so that order matters
    // and must survive into columns().
    private final Map<String, Column> columns;
    private final Map<String, Integer> prefixes = new HashMap<>();

    public SqlIndex(Table table, String name, boolean unique) {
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

    void addColunm(Column column) {
        columns.put(column.name(), column);
    }

    void addColunm(Column column, int prefixLength) {
        columns.put(column.name(), column);
        prefixes.put(column.name(), prefixLength);
    }

    @Override
    public OptionalInt prefixLength(Column column) {
        var length = prefixes.get(column.name());
        return length == null ? OptionalInt.empty() : OptionalInt.of(length);
    }
}
