package com.heliorm.sql.mysql;

import com.heliorm.sql.BinaryColumn;
import com.heliorm.sql.BitColumn;
import com.heliorm.sql.BooleanColumn;
import com.heliorm.sql.Column;
import com.heliorm.sql.Database;
import com.heliorm.sql.DateColumn;
import com.heliorm.sql.DateTimeColumn;
import com.heliorm.sql.DecimalColumn;
import com.heliorm.sql.DoubleColumn;
import com.heliorm.sql.EnumColumn;
import com.heliorm.sql.Index;
import com.heliorm.sql.IntegerColumn;
import com.heliorm.sql.SetColumn;
import com.heliorm.sql.SqlModeller;
import com.heliorm.sql.SqlModellerException;
import com.heliorm.sql.StringColumn;
import com.heliorm.sql.Table;
import com.heliorm.sql.TimeColumn;
import com.heliorm.sql.TimeStampColumn;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.JDBCType;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Locale;
import java.util.Set;
import java.util.StringJoiner;
import java.util.function.Supplier;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import static java.lang.String.format;

/**
 * An implementation of the SQL modeller that deals with MySQL/MariaDB syntax.
 */
public final class MysqlModeller extends SqlModeller {
    private final boolean anonymousDb;

    /**
     * Create a new modeller with the given connection supplier.
     *
     * @param supplier The connection supplier
     */
    public MysqlModeller(Supplier<Connection> supplier, boolean anonymousDb) {
        super(supplier);
        this.anonymousDb = anonymousDb;
    }

    @Override
    protected String makeCreateTableQuery(Table table) {
        var body = new StringJoiner(",");
        for (var column : table.getColumns()) {
            body.add(format("%s %s", getColumnName(column), getCreateType(column)));
        }
        for (var index : table.getIndexes()) {
            body.add(format("%sKEY %s (%s)",
                    index.unique() ? "UNIQUE " : "",
                    getIndexName(index),
                    indexColumnList(index)));
        }
        return format("CREATE TABLE %s (", getTableName(table)) +
                body +
                ")";
    }

    @Override
    protected String indexColumn(Index index, Column column) {
        var prefix = index.prefixLength(column);
        return prefix.isPresent() ? format("%s(%d)", getColumnName(column), prefix.getAsInt()) : getColumnName(column);
    }

    @Override
    protected Map<String, Integer> readIndexPrefixLengths(Database database, String table) throws SqlModellerException {
        var prefixes = new HashMap<String, Integer>();
        var query = anonymousDb
                ? "SELECT INDEX_NAME, COLUMN_NAME, SUB_PART FROM information_schema.STATISTICS "
                + "WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = ? AND SUB_PART IS NOT NULL"
                : "SELECT INDEX_NAME, COLUMN_NAME, SUB_PART FROM information_schema.STATISTICS "
                + "WHERE TABLE_SCHEMA = ? AND TABLE_NAME = ? AND SUB_PART IS NOT NULL";
        try (var con = con(); var stmt = con.prepareStatement(query)) {
            var next = 1;
            if (!anonymousDb) {
                stmt.setString(next++, database.name());
            }
            stmt.setString(next, table);
            try (var rs = stmt.executeQuery()) {
                while (rs.next()) {
                    prefixes.put(rs.getString(1) + "\u0000" + rs.getString(2), rs.getInt(3));
                }
            }
        } catch (SQLException ex) {
            throw new SqlModellerException(format("Error reading index prefix lengths of table '%s' (%s)", table, ex.getMessage()), ex);
        }
        return prefixes;
    }

    @Override
    public void modifyIndex(Index index) throws SqlModellerException {
        // One statement, so a failure (say a unique index over duplicate rows) leaves the old index in place
        // instead of leaving the table without one.
        try (var con = con(); var stmt = con.createStatement()) {
            stmt.executeUpdate(makeModifyIndexQuery(index));
        } catch (SQLException ex) {
            throw new SqlModellerException(format("Error modifying index '%s' in table '%s' (%s)", index.name(), index.table().getName(), ex.getMessage()), ex);
        }
    }

    @Override
    public boolean supportsSet() {
        return true;
    }

    @Override
    public boolean caseSensitiveNames() {
        return false;
    }

    @Override
    protected boolean isEnumColumn(String columnName, JDBCType jdbcType, String typeName) {
        return typeName.equals("ENUM");
    }

    @Override
    protected String getDatabaseName(Database database) {
        return format("`%s`", database.name());
    }

    @Override
    protected String getTableName(Table table) {
        return anonymousDb ? format("`%s`", table.getName()) : format("`%s`.`%s`", table.getDatabase().name(), table.getName());
    }

    @Override
    protected String getCreateType(Column column) {
        return getCreateType(column, false);
    }

    private String getCreateType(Column column, boolean skipKey) {
        return getCreateType(column, skipKey, false);
    }

    private String getCreateType(Column column, boolean skipKey, boolean keepUnsigned) {
        String typeName = column.jdbcType().getName();
        StringBuilder type = new StringBuilder();
        switch (column) {
            case EnumColumn ec -> {
                Set<String> enumValues = ec.enumValues();
                typeName = "ENUM("
                        + enumValues.stream()
                        .map(val -> "'" + val + "'")
                        .collect(Collectors.joining(","))
                        + ")";
            }
            case SetColumn ec -> {
                Set<String> values = ec.setValues();
                typeName = "SET("
                        + values.stream()
                        .map(val -> "'" + val + "'")
                        .collect(Collectors.joining(","))
                        + ")";
            }
            case StringColumn stringColumn -> {
                int length = stringColumn.getLength();
                if (length >= 16777215) {
                    typeName = "LONGTEXT";
                } else if (length > 65535) {
                    typeName = "MEDIUMTEXT";
                } else if (length > 255) {
                    typeName = "TEXT";
                } else {
                    typeName = format("VARCHAR(%d)", length);
                }
            }
            case DecimalColumn decimalColumn ->
                    typeName = format("DECIMAL(%d,%d)", decimalColumn.precision(), decimalColumn.scale());
            case BinaryColumn binaryColumn -> {
                int length = binaryColumn.length();
                if (length >= 16777215) {
                    typeName = "LONGBLOB";
                } else if (length > 65535) {
                    typeName = "MEDIUMBLOB";
                } else if (length > 255) {
                    typeName = "BLOB";
                } else {
                    typeName = "TINYBLOB";
                }
            }
            case IntegerColumn ic -> {
                if (ic.unsigned() || keepUnsigned) {
                    typeName = typeName + " UNSIGNED";
                }
            }
            case DateColumn ignored -> typeName = "DATE";
            case TimeColumn ignored -> typeName = "TIME";
            case DateTimeColumn c -> typeName = withPrecision("DATETIME", c.precision());
            case TimeStampColumn c -> typeName = withPrecision("TIMESTAMP", c.precision());
            case DoubleColumn ignored -> typeName = "DOUBLE";
            case BooleanColumn ignored -> typeName = "BOOLEAN";
            case BitColumn bitColumn -> typeName = format("BIT(%d)", bitColumn.bits());
            default -> {
            }
        }
        type.append(typeName);
        if (!column.nullable()) {
            type.append(" NOT NULL");
        }
        if ((column.defaultValue() != null) && !column.autoIncrement()) {
            type.append(" DEFAULT ").append(switch (column) {
                case StringColumn sc -> "'" + sc.defaultValue() + "'";
                case EnumColumn ec -> "'" + ec.defaultValue() + "'";
                case DateColumn c -> temporalDefault(c.defaultValue());
                case TimeColumn c -> temporalDefault(c.defaultValue());
                case DateTimeColumn c -> temporalDefault(c.defaultValue());
                case TimeStampColumn c -> temporalDefault(c.defaultValue());
                default -> column.defaultValue();
            });
        }
        if (!skipKey) {
            if (column.autoIncrement()) {
                type.append(" AUTO_INCREMENT");
            }
            if (column.key()) {
                type.append(" PRIMARY KEY");
            }
        }
        return type.toString();
    }

    @Override
    protected String getColumnName(Column column) {
        return format("`%s`", column.name());
    }

    @Override
    protected String getIndexName(Index index) {
        return format("`%s`", index.name());
    }

    @Override
    protected Set<String> readEnumValues(EnumColumn column) throws SqlModellerException {
        String query = format("SELECT SUBSTRING(COLUMN_TYPE,5) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA='%s' " +
                        "AND TABLE_NAME='%s' AND COLUMN_NAME='%s'",
                column.table().getDatabase().name(),
                column.table().getName(),
                column.name());
        try (Connection con = con(); Statement stmt = con.createStatement(); ResultSet ers = stmt.executeQuery(query)) {
            if (ers.next()) {
                return Arrays.stream(ers.getString(1).replace("enum", "").replace("(", "").replace(")", "")
                                .split(","))
                        .map(val -> val.substring(1, val.length() - 1))
                        .collect(Collectors.toSet());
            }
            return Collections.emptySet();
        } catch (SQLException ex) {
            throw new SqlModellerException(format("Error reading enum values from %s.%s.%s (%s)",
                    column.table().getDatabase().name(), column.table().getName(), column.name(), ex.getMessage()), ex);
        }
    }

    @Override
    protected String makeRenameIndexQuery(Index current, Index changed) {
        return format("ALTER TABLE %s RENAME INDEX %s TO %s", getTableName(current.table()), getIndexName(current), getIndexName(changed));
    }

    @Override
    protected boolean isSetColumn(String columnName, JDBCType jdbcType, String typeName) {
        return typeName.equals("SET");
    }

    @Override
    protected String makeReadSetQuery(SetColumn column) {
        return format("SELECT SUBSTRING(COLUMN_TYPE,5) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA='%s' " +
                "AND TABLE_NAME='%s' AND COLUMN_NAME='%s'", column.table().getDatabase().name(), column.table().getName(), column.name());
    }

    @Override
    protected Set<String> extractSetValues(String text) {
        return Arrays.stream(text.replace("enum", "").replace("(", "").replace(")", "")
                        .split(","))
                .map(val -> val.substring(1, val.length() - 1))
                .collect(Collectors.toSet());
    }

    protected List<String> makeModifyColumnQuery(Column column) {
        var res = new ArrayList<String>();
        if (column.key()) {
            res.add(dropKey(column));
        }
        res.add(modify(column));
        return res;
    }

    @Override
    protected List<String> makeModifyColumnQuery(Column current, Column changed) {
        var res = new ArrayList<String>();
        if (current.key()) {
            res.add(dropKey(current));
        }
        // the model may not say an integer column is unsigned, but the one in the database is: keep it so
        var keepUnsigned = current instanceof IntegerColumn ci && ci.unsigned() && changed instanceof IntegerColumn;
        res.add(modify(changed, keepUnsigned));
        return res;
    }

    @Override
    protected String makeAddColumnQuery(Column column) {
        return format("ALTER TABLE %s ADD COLUMN %s %s",
                getTableName(column.table()),
                getColumnName(column),
                getCreateType(column));
    }

    @Override
    protected String makeRemoveIndexQuery(Index index) {
        return format("DROP INDEX %s on %s",
                getIndexName(index),
                getTableName(index.table()));
    }

    @Override
    protected String makeModifyIndexQuery(Index index) {
        return format("ALTER TABLE %s DROP INDEX %s, ADD %sINDEX %s (%s)",
                getTableName(index.table()),
                getIndexName(index),
                index.unique() ? "UNIQUE " : "",
                getIndexName(index),
                indexColumnList(index));
    }

    @Override
    protected boolean typesAreCompatible(Column one, Column other) {
        if (one instanceof EnumColumn) {
            if (other instanceof EnumColumn) {
                Set<String> ones = ((EnumColumn) one).enumValues();
                Set<String> others = ((EnumColumn) other).enumValues();
                return others.containsAll(ones)
                        && (ones.containsAll(others));
            }
            return false;
        } else if (one instanceof SetColumn) {
            if (other instanceof SetColumn) {
                Set<String> ones = ((SetColumn) one).setValues();
                Set<String> others = ((SetColumn) other).setValues();
                return others.containsAll(ones)
                        && (ones.containsAll(others));
            }
            return false;
        } else if (one instanceof BitColumn) {
            if (other instanceof BitColumn) {
                return ((BitColumn) one).bits() == ((BitColumn) other).bits();
            }
            if (other instanceof BooleanColumn) {
                return ((BitColumn) one).bits() == 1;
            }
            return false;
        } else if (one instanceof BooleanColumn) {
            if (other instanceof BooleanColumn) {
                return true;
            } else if (other instanceof BitColumn) {
                return ((BitColumn) other).bits() == 1;
            }
            return false;
        } else if (one instanceof StringColumn) {
            if (other instanceof StringColumn) {
                return actualTextLength((StringColumn) one) == actualTextLength((StringColumn) other);
            }
            return false;
        } else if (one instanceof DecimalColumn) {
            if (other instanceof DecimalColumn) {
                return ((DecimalColumn) one).precision() == ((DecimalColumn) other).precision()
                        && ((DecimalColumn) one).scale() == ((DecimalColumn) other).scale();
            }
            return false;
        } else if (one instanceof DateColumn) {
            if (other instanceof DateColumn) {
                return true;
            }
        } else if (one instanceof TimeColumn) {
            if (other instanceof TimeColumn) {
                return true;
            }
        } else if (one instanceof DateTimeColumn dateTime) {
            if (other instanceof DateTimeColumn otherDateTime) {
                return dateTime.precision() == otherDateTime.precision();
            }
        } else if (one instanceof DoubleColumn) {
            if (other instanceof DoubleColumn) {
                return true;
            }
        } else if (one instanceof TimeStampColumn timeStamp) {
            if (other instanceof TimeStampColumn otherTimeStamp) {
                return timeStamp.precision() == otherTimeStamp.precision();
            }
            return false;
        } else if (one instanceof BinaryColumn bin1) {
            if (other instanceof BinaryColumn bin2) {
                return actualLength(bin1) == actualLength(bin2);
            }
            return false;
        }
        return one.jdbcType() == other.jdbcType();
    }

    private static String withPrecision(String typeName, int precision) {
        return precision > 0 ? format("%s(%d)", typeName, precision) : typeName;
    }

    @Override
    protected String extractDefault(String text) {
        return switch (text) {
            case "NULL" -> null;
            case "''" -> "";
            default -> {
                if (text.length() == 1) {
                    yield text;
                } else {
                    if (text.startsWith("'") && text.endsWith("'")) {
                        yield text.substring(1, text.length() - 1);
                    }
                }
                yield text;
            }
        };
    }

    private static final Pattern CURRENT_TIME = Pattern.compile("(current_timestamp|now|localtime|localtimestamp)(\\((\\d*)\\))?");

    @Override
    protected String normalizeDefault(Column column, String value) {
        var text = value.trim();
        switch (column) {
            case IntegerColumn ignored -> {
                return normalizeNumber(text);
            }
            case DoubleColumn ignored -> {
                return normalizeNumber(text);
            }
            case DecimalColumn ignored -> {
                return normalizeNumber(text);
            }
            case DateColumn ignored -> {
                return normalizeTemporal(text);
            }
            case TimeColumn ignored -> {
                return normalizeTemporal(text);
            }
            case DateTimeColumn ignored -> {
                return normalizeTemporal(text);
            }
            case TimeStampColumn ignored -> {
                return normalizeTemporal(text);
            }
            default -> {
                return value;
            }
        }
    }

    /** A number, whether or not quoted, spelled the same whatever its trailing zeros: 5, '5', 5.0 and 5.00 are one default. */
    private static String normalizeNumber(String text) {
        try {
            return new BigDecimal(unquote(text)).stripTrailingZeros().toPlainString();
        } catch (NumberFormatException ex) {
            return text;
        }
    }

    /** CURRENT_TIMESTAMP, now(), current_timestamp() and so on are one default; a literal is compared without quotes. */
    private static String normalizeTemporal(String text) {
        var matcher = CURRENT_TIME.matcher(text.toLowerCase(Locale.ROOT));
        if (matcher.matches()) {
            return "current_timestamp(" + (matcher.group(3) == null ? "" : matcher.group(3)) + ")";
        }
        return unquote(text);
    }

    private static String unquote(String text) {
        return text.length() >= 2 && text.startsWith("'") && text.endsWith("'")
                ? text.substring(1, text.length() - 1)
                : text;
    }

    /** A temporal default is either a function (current_timestamp) which stays bare, or a literal, which must be quoted. */
    private static String temporalDefault(String value) {
        var text = value.trim();
        return CURRENT_TIME.matcher(text.toLowerCase(Locale.ROOT)).matches() || text.startsWith("'")
                ? text
                : "'" + text + "'";
    }

    private String dropKey(Column column) {
        return format("ALTER TABLE %s MODIFY COLUMN %s %s",
                getTableName(column.table()),
                getColumnName(column),
                getCreateType(column, true)) + ", DROP PRIMARY KEY;";
    }

    private String modify(Column column) {
        return modify(column, false);
    }

    private String modify(Column column, boolean keepUnsigned) {
        return format("ALTER TABLE %s MODIFY COLUMN %s %s",
                getTableName(column.table()),
                getColumnName(column),
                getCreateType(column, false, keepUnsigned));
    }

}
