package com.heliorm.sql;

import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.sql.JDBCType;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Prefix indexes, e.g. {@code KEY username (username(32))}. */
class SqlVerifierPrefixIndexTest extends AbstractSqlTest {

    private static SqlVerifier gentle;

    @BeforeAll
    static void mysqlOnly() {
        Assumptions.assumeTrue(isMysql(), "these tests set tables up with MySQL/MariaDB DDL");
        gentle = SqlVerifier.forModeller(modeller, false, false);
    }

    @Test
    void readTableReportsThePrefixLength() throws Exception {
        exec("DROP TABLE IF EXISTS prefix_read",
                "CREATE TABLE prefix_read (username VARCHAR(64) NOT NULL DEFAULT '', other VARCHAR(8) NOT NULL DEFAULT '', "
                        + "KEY u (username(32), other))");

        var index = modeller.readTable(db, "prefix_read").getIndex("u");
        var columns = List.copyOf(index.columns());

        assertEquals(java.util.OptionalInt.of(32), index.prefixLength(columns.get(0)));
        assertEquals(java.util.OptionalInt.empty(), index.prefixLength(columns.get(1)));
    }

    @Test
    void aModelWithTheSamePrefixIsInSync() throws Exception {
        exec("DROP TABLE IF EXISTS prefix_same",
                "CREATE TABLE prefix_same (username VARCHAR(64) NOT NULL DEFAULT '', KEY u (username(32)))");
        var table = modelWithIndex("prefix_same", 32);

        assertEquals(List.of(), gentle.synchronizeDatabaseTable(table));
        assertTrue(showCreateTable("prefix_same").contains("KEY `u` (`username`(32))"), showCreateTable("prefix_same"));
    }

    @Test
    void aDifferentPrefixLengthIsCorrectedAndKept() throws Exception {
        exec("DROP TABLE IF EXISTS prefix_diff",
                "CREATE TABLE prefix_diff (username VARCHAR(64) NOT NULL DEFAULT '', KEY u (username(16)))");
        var table = modelWithIndex("prefix_diff", 32);

        var actions = gentle.synchronizeDatabaseTable(table);

        assertEquals(1, actions.size());
        assertEquals(Action.Type.MODIFY_INDEX, actions.getFirst().type());
        assertTrue(showCreateTable("prefix_diff").contains("KEY `u` (`username`(32))"), showCreateTable("prefix_diff"));
    }

    @Test
    void aModelWithoutAPrefixReplacesAnExistingPrefixIndexWithAFullColumnIndex() throws Exception {
        exec("DROP TABLE IF EXISTS prefix_none",
                "CREATE TABLE prefix_none (username VARCHAR(64) NOT NULL DEFAULT '', KEY u (username(16)))");
        var table = modelWithIndex("prefix_none", null);

        var actions = gentle.synchronizeDatabaseTable(table);

        assertEquals(1, actions.size());
        assertTrue(showCreateTable("prefix_none").contains("KEY `u` (`username`)"), showCreateTable("prefix_none"));
    }

    @Test
    void aNewIndexIsCreatedWithItsPrefix() throws Exception {
        exec("DROP TABLE IF EXISTS prefix_new");
        var table = modelWithIndex("prefix_new", 20);

        gentle.synchronizeDatabaseTable(table);

        assertTrue(showCreateTable("prefix_new").contains("KEY `u` (`username`(20))"), showCreateTable("prefix_new"));
    }

    @Test
    void anAddedIndexHasItsPrefix() throws Exception {
        exec("DROP TABLE IF EXISTS prefix_add",
                "CREATE TABLE prefix_add (username VARCHAR(64) NOT NULL DEFAULT '')");
        var table = modelWithIndex("prefix_add", 20);

        var actions = gentle.synchronizeDatabaseTable(table);

        assertEquals(Action.Type.ADD_INDEX, actions.getFirst().type());
        assertTrue(showCreateTable("prefix_add").contains("KEY `u` (`username`(20))"), showCreateTable("prefix_add"));
    }

    private static TestTable modelWithIndex(String tableName, Integer prefix) {
        var table = new TestTable(db, tableName);
        var username = new TestStringColumn(table, "username", JDBCType.VARCHAR, false, "", false, false, 64);
        table.addColumn(username);
        var index = new TestIndex(table, "u", false);
        if (prefix == null) {
            index.addColumn(username);
        } else {
            index.addColumn(username, prefix);
        }
        table.addIndex(index);
        return table;
    }
}
