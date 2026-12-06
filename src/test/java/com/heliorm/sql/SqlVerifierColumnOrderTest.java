package com.heliorm.sql;

import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.sql.JDBCType;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Column order is the order the model lists the columns in, on create, on add and when read back. */
class SqlVerifierColumnOrderTest extends AbstractSqlTest {

    // enough names that a hash-ordered set is all but certain to differ from this order
    private static final List<String> NAMES = List.of("zulu", "yankee", "alpha", "mike", "bravo", "x_ray",
            "charlie", "papa", "delta", "quebec", "echo", "tango");

    @BeforeAll
    static void mysqlOnly() {
        Assumptions.assumeTrue(isMysql(), "these tests set tables up with MySQL/MariaDB DDL");
    }

    @Test
    void readTableReturnsColumnsInDatabaseOrder() throws Exception {
        exec("DROP TABLE IF EXISTS ordered_read",
                "CREATE TABLE ordered_read (" + String.join(" INT NULL, ", NAMES) + " INT NULL)");

        var read = modeller.readTable(db, "ordered_read");

        assertEquals(NAMES, names(read.getColumns().stream().toList()));
    }

    @Test
    void createTableEmitsColumnsInModelOrder() throws Exception {
        exec("DROP TABLE IF EXISTS ordered_create");
        var table = modelOf("ordered_create");

        verifier.synchronizeDatabaseTable(table);

        assertEquals(NAMES, columnOrderOnDisk("ordered_create"));
    }

    @Test
    void columnsAddedToAnExistingTableAreAddedInModelOrder() throws Exception {
        exec("DROP TABLE IF EXISTS ordered_add", "CREATE TABLE ordered_add (id INT NULL)");
        var table = modelOf("ordered_add");
        table.addColumn(new TestIntegerColumn(table, "id", JDBCType.INTEGER, true, false, false));

        var actions = gentle().synchronizeDatabaseTable(table);

        var added = actions.stream().map(Action::message).toList();
        var expected = NAMES.stream().map(n -> "Added column " + n + " to table ordered_add in database test").toList();
        assertEquals(expected, added);
        var onDisk = new ArrayList<>(columnOrderOnDisk("ordered_add"));
        onDisk.remove("id");
        assertEquals(NAMES, onDisk);
    }

    private static SqlVerifier gentle() {
        return SqlVerifier.forModeller(modeller, false, false);
    }

    private static TestTable modelOf(String tableName) {
        var table = new TestTable(db, tableName);
        for (var name : NAMES) {
            table.addColumn(new TestIntegerColumn(table, name, JDBCType.INTEGER, true, false, false));
        }
        return table;
    }

    private static List<String> names(List<Column> columns) {
        return columns.stream().map(Column::name).toList();
    }

    private static List<String> columnOrderOnDisk(String tableName) {
        var ddl = showCreateTable(tableName);
        var order = new ArrayList<String>();
        for (var line : ddl.split("\n")) {
            line = line.trim();
            if (line.startsWith("`")) {
                order.add(line.substring(1, line.indexOf('`', 1)));
            }
        }
        return order;
    }
}
