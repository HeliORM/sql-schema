package com.heliorm.sql;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Tool for verifying if a user supplied SQL data structure is the same as the one in a database.
 */
public final class SqlVerifier {

    private final SqlModeller modeller;
    private final boolean deleteMissingColumns;
    private final boolean deleteMissingIndexes;

    /**
     * Create a new verifier for the supplied SQL modeller.
     *
     * @param modeller The modeller to use
     * @return The verifier
     */
    public static SqlVerifier forModeller(SqlModeller modeller, boolean deleteMissingColumns, boolean deleteMissingIndexes) {
        return new SqlVerifier(modeller, deleteMissingColumns, deleteMissingIndexes);
    }

    public static SqlVerifier forModeller(SqlModeller modeller) {
        return forModeller(modeller, false, false);
    }

    /**
     * Verify that a table in a SQL database is the same as the abstraction supplied, and change the database
     * to conform if not.
     *
     * @param table The table
     * @return The changes made to synchronize the table.
     */
    public List<Action> synchronizeDatabaseTable(Table table) throws SqlModellerException {
        return run(table, true);
    }

    /**
     * Work out what {@link #synchronizeDatabaseTable(Table)} would change to make a table in a SQL database the same
     * as the abstraction supplied, without changing anything. The database is only read.
     *
     * <p>The actions are those that a call to {@code synchronizeDatabaseTable} would return, in the same order, so this
     * can be used to show a plan for approval, or to verify a database the caller does not own: a non-empty plan
     * means the database differs from the model.
     *
     * @param table The table
     * @return The changes that would be made to synchronize the table, empty if it is already in sync
     */
    public List<Action> plan(Table table) throws SqlModellerException {
        return run(table, false);
    }

    private List<Action> run(Table table, boolean apply) throws SqlModellerException {
        if (!modeller.tableExists(table)) {
            if (apply) {
                modeller.createTable(table);
            }
            return Collections.singletonList(Action.createTable(table));
        } else {
            var actions = new ArrayList<Action>();
            actions.addAll(synchronizeColumns(table, apply));
            actions.addAll(synchronizeIndexes(table, apply));
            return actions;
        }
    }

    private List<Action> synchronizeColumns(Table table, boolean apply) throws SqlModellerException {
        Table sqlTable = modeller.readTable(table.getDatabase(), table.getName());
        Map<String, Column> tableColumns = table.getColumns().stream()
                .collect(Collectors.toMap(Column::name, col -> col, (a, b) -> b, LinkedHashMap::new));
        Map<String, Column> sqlColumns = sqlTable.getColumns().stream()
                .collect(Collectors.toMap(Column::name, col -> col, (a, b) -> b, LinkedHashMap::new));
        List<Action> actions = new ArrayList<>();
        for (var name : tableColumns.keySet()) {
            var tableColumn = tableColumns.get(name);
            if (!sqlColumns.keySet().stream().anyMatch(key -> key.equalsIgnoreCase(name))) {
                if (apply) {
                    modeller.addColumn(tableColumn);
                }
                actions.add(Action.addColumn(tableColumn));
            } else {
                var opt = sqlColumns.keySet().stream().filter(key -> key.equalsIgnoreCase(name))
                        .map(n -> sqlColumns.get(n)).findFirst();
                if (opt.isPresent()) {
                    var sqlColumn = opt.get();
                    if (!sqlColumn.name().equals(tableColumn.name()) && modeller.caseSensitiveNames()) {
                        if (apply) {
                    modeller.renameColumn(sqlColumn, tableColumn);
                }
                        actions.add(Action.renameColumn(sqlColumn, tableColumn));
                    }
                    if (isNotSame(tableColumn, sqlColumn)) {
                        if (apply) {
                    modeller.modifyColumn(sqlColumn, tableColumn);
                }
                        actions.add(Action.modifyColumn(tableColumn));
                    }
                }
            }
        }
        for (var name : sqlColumns.keySet()) {
            var sqlColumn = sqlColumns.get(name);
            // names are matched ignoring case above, so a column that only differs in case is not "missing"
            if (tableColumns.keySet().stream().noneMatch(key -> key.equalsIgnoreCase(name))) {
                if (deleteMissingColumns) {
                    if (apply) {
                    modeller.deleteColumn(sqlColumn);
                }
                    actions.add(Action.deleteColumn(sqlColumn));
                } else {
                    // A NOT NULL column the model doesn't mention would make inserts that omit it fail, so it is
                    // relaxed to nullable. A column with a default fills itself in, and so does a key or
                    // auto-increment column (altering one means dropping and re-adding the table's primary
                    // key), so those are never touched.
                    if (!sqlColumn.nullable() && sqlColumn.defaultValue() == null
                            && !sqlColumn.key() && !sqlColumn.autoIncrement()) {
                        if (sqlColumn instanceof SqlColumn) {
                            ((SqlColumn) sqlColumn).setNullable(true);
                            if (apply) {
                    modeller.modifyColumn(sqlColumn);
                }
                            actions.add(Action.modifyColumn(sqlColumn));
                        }
                    }
                }
            }
        }
        return actions;
    }

    private List<Action> synchronizeIndexes(Table table, boolean apply) throws SqlModellerException {
        Table sqlTable = modeller.readTable(table.getDatabase(), table.getName());
        Map<String, Index> tableIndexes = table.getIndexes().stream()
                .collect(Collectors.toMap(index -> nameKey(index.name()), col -> col, (a, b) -> b, LinkedHashMap::new));
        Map<String, Index> sqlIndexes = sqlTable.getIndexes().stream()
                .collect(Collectors.toMap(index -> nameKey(index.name()), col -> col, (a, b) -> b, LinkedHashMap::new));
        List<Action> actions = new ArrayList<>();
        for (String name : tableIndexes.keySet()) {
            Index tableIndex = tableIndexes.get(name);
            if (!sqlIndexes.containsKey(name)) {
                if (apply) {
                    modeller.addIndex(tableIndex);
                }
                actions.add(Action.addIndex(tableIndex));
            } else {
                Index sqlIndex = sqlIndexes.get(name);
                if (!isSame(tableIndex, sqlIndex)) {
                    if (apply) {
                    modeller.modifyIndex(tableIndex);
                }
                    actions.add(Action.modifyIndex(tableIndex));
                }
            }
        }
        for (String name : sqlIndexes.keySet()) {
            Index sqlIndex = sqlIndexes.get(name);
            if (!tableIndexes.containsKey(name)) {
                if (deleteMissingIndexes) {
                    if (apply) {
                    modeller.removeIndex(sqlIndex);
                }
                    actions.add(Action.deleteIndex(sqlIndex));
                }
            }
        }
        return actions;
    }

    private boolean isNotSame(Column one, Column other) {
        return one.autoIncrement() != other.autoIncrement()
                || one.nullable() != other.nullable()
                || one.key() != other.key()
                || !sameName(one.name(), other.name())
                || !modeller.typesAreCompatible(one, other)
                || !isSameDefault(one, other);
    }

    private boolean isSame(Index one, Index other) {
        var same = sameName(one.name(), other.name())
                && (one.unique() == other.unique());
        if (same && isSame(one.columns(), other.columns())) {
            // a prefix index and a full column index on the same column are different indexes
            var oneColumns = List.copyOf(one.columns());
            var otherColumns = List.copyOf(other.columns());
            for (var i = 0; i < oneColumns.size(); i++) {
                if (!one.prefixLength(oneColumns.get(i)).equals(other.prefixLength(otherColumns.get(i)))) {
                    return false;
                }
            }
            return true;
        }
        return false;
    }

    // Order-sensitive: a composite index is only usable for a lookup on its leading column(s), so
    // (login, sender) and (sender, login) are different indexes even though they cover the same
    // columns. columns() has no order of its own (it is declared as a Set), but both the model side
    // (how a caller builds the Index it wants) and the read side (SqlIndex, built from
    // DatabaseMetaData.getIndexInfo()'s ORDINAL_POSITION order) are expected to iterate it in the
    // index's real column order - that is what is compared here.
    private boolean isSame(Set<Column> one, Set<Column> other) {
        if (one.size() != other.size()) {
            return false;
        }
        var oneColumns = List.copyOf(one);
        var otherColumns = List.copyOf(other);
        for (var i = 0; i < oneColumns.size(); i++) {
            var oneColumn = oneColumns.get(i);
            var otherColumn = otherColumns.get(i);
            if (!sameName(oneColumn.name(), otherColumn.name())) {
                return false;
            }
        }
        return true;
    }

    /** Two names refer to the same column or index: exactly equal, or equal ignoring case where the database does. */
    private boolean sameName(String one, String other) {
        return modeller.caseSensitiveNames() ? one.equals(other) : one.equalsIgnoreCase(other);
    }

    /** The key under which a name is looked up: folded to lower case where the database ignores case. */
    private String nameKey(String name) {
        return modeller.caseSensitiveNames() ? name : name.toLowerCase(Locale.ROOT);
    }

    private boolean isSameDefault(Column one, Column other) {
        if (one.defaultValue() == null) {
            return other.defaultValue() == null;
        }
        if (other.defaultValue() == null) {
            return false;
        }
        return switch (one) {
            case BooleanColumn bc -> booleanValue(bc) == booleanValue(other);
            case BitColumn bc -> switch (other) {
                case BooleanColumn obc -> booleanValue(bc) == booleanValue(obc);
                default -> sameDefaultText(one, other);
            };
            case IntegerColumn ic -> switch (other) {
                case BooleanColumn bc -> booleanValue(bc) == booleanValue(ic);
                default -> sameDefaultText(one, other);
            };
            default -> sameDefaultText(one, other);
        };
    }

    /** Compare two defaults in the database's canonical spelling, see {@link SqlModeller#normalizeDefault}. */
    private boolean sameDefaultText(Column one, Column other) {
        return modeller.normalizeDefault(one, one.defaultValue())
                .equals(modeller.normalizeDefault(other, other.defaultValue()));
    }

    private boolean booleanValue(Column column) {
        return switch (column.defaultValue()) {
            case "1", "TRUE", "true" -> true;
            default -> false;
        };
    }

    private SqlVerifier(SqlModeller modeller, boolean deleteMissingColumns, boolean deleteMissingIndexes) {
        this.modeller = modeller;
        this.deleteMissingColumns = deleteMissingColumns;
        this.deleteMissingIndexes = deleteMissingIndexes;
    }
}
