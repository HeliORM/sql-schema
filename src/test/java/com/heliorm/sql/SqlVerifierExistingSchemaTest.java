package com.heliorm.sql;

import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.sql.JDBCType;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * How the verifier treats a table that already exists and was made by something else: it must change
 * what the model says is wrong and leave everything else alone. Uses a verifier that does not delete
 * columns the model doesn't mention.
 */
class SqlVerifierExistingSchemaTest extends AbstractSqlTest {

    private static SqlVerifier gentle;

    @BeforeAll
    static void gentleVerifier() {
        Assumptions.assumeTrue(isMysql(), "these tests set tables up with MySQL/MariaDB DDL");
        gentle = SqlVerifier.forModeller(modeller, false, false);
    }

    @Test
    void aKeyColumnTheModelDoesNotMentionIsNotTouched() throws Exception {
        exec("DROP TABLE IF EXISTS keyed",
                "CREATE TABLE keyed (id BIGINT NOT NULL AUTO_INCREMENT, name VARCHAR(10) NOT NULL, PRIMARY KEY (id))");
        var table = new TestTable(db, "keyed");
        table.addColumn(new TestStringColumn(table, "name", JDBCType.VARCHAR, false, false, 10));

        var actions = gentle.synchronizeDatabaseTable(table);

        // the verifier used to "relax" the unmapped NOT NULL key by dropping and re-adding the primary key
        assertEquals(List.of(), actions);
        var ddl = showCreateTable("keyed");
        assertTrue(ddl.contains("AUTO_INCREMENT"), ddl);
        assertTrue(ddl.contains("PRIMARY KEY (`id`)"), ddl);
    }

    @Test
    void aNotNullColumnWithADefaultThatTheModelDoesNotMentionIsNotTouched() throws Exception {
        exec("DROP TABLE IF EXISTS defaulted",
                "CREATE TABLE defaulted (name VARCHAR(10) NOT NULL, op CHAR(2) NOT NULL DEFAULT '==')");
        var table = new TestTable(db, "defaulted");
        table.addColumn(new TestStringColumn(table, "name", JDBCType.VARCHAR, false, false, 10));

        var actions = gentle.synchronizeDatabaseTable(table);

        // inserts that omit "op" already work, so there is nothing to relax
        assertEquals(List.of(), actions);
        var ddl = showCreateTable("defaulted");
        assertTrue(ddl.contains("`op` char(2) NOT NULL DEFAULT '=='"), ddl);
    }

    @Test
    void aNotNullColumnWithoutADefaultThatTheModelDoesNotMentionIsMadeNullable() throws Exception {
        exec("DROP TABLE IF EXISTS undefaulted",
                "CREATE TABLE undefaulted (name VARCHAR(10) NOT NULL, extra VARCHAR(10) NOT NULL)");
        var table = new TestTable(db, "undefaulted");
        table.addColumn(new TestStringColumn(table, "name", JDBCType.VARCHAR, false, false, 10));

        var actions = gentle.synchronizeDatabaseTable(table);

        // an insert that omits "extra" would fail, so it is relaxed
        assertEquals(1, actions.size());
        assertEquals(Action.Type.MODIFY_COLUMN, actions.getFirst().type());
        var ddl = showCreateTable("undefaulted");
        assertTrue(ddl.contains("`extra` varchar(10) DEFAULT NULL"), ddl);
    }

    @Test
    void aColumnWhoseNameDiffersOnlyInCaseIsNotRenamedOnMysql() throws Exception {
        exec("DROP TABLE IF EXISTS casecol",
                "CREATE TABLE casecol (acctsessionid VARCHAR(10) NOT NULL DEFAULT '')");
        var table = new TestTable(db, "casecol");
        table.addColumn(new TestStringColumn(table, "acctSessionId", JDBCType.VARCHAR, false, "", false, false, 10));

        var actions = gentle.synchronizeDatabaseTable(table);

        // MySQL/MariaDB column names are case-insensitive: renaming changes nothing but the spelling on disk
        assertEquals(List.of(), actions);
        assertTrue(showCreateTable("casecol").contains("`acctsessionid`"), showCreateTable("casecol"));
    }

    @Test
    void aColumnWhoseNameDiffersOnlyInCaseIsNeverDeletedAsMissing() throws Exception {
        exec("DROP TABLE IF EXISTS casedelete",
                "CREATE TABLE casedelete (name VARCHAR(10) NOT NULL DEFAULT '', acctsessionid VARCHAR(10) NOT NULL DEFAULT '')");
        var table = new TestTable(db, "casedelete");
        table.addColumn(new TestStringColumn(table, "name", JDBCType.VARCHAR, false, "", false, false, 10));
        table.addColumn(new TestStringColumn(table, "acctSessionId", JDBCType.VARCHAR, false, "", false, false, 10));
        var deleting = SqlVerifier.forModeller(modeller, true, false);

        var actions = deleting.synchronizeDatabaseTable(table);

        assertEquals(List.of(), actions);
        assertTrue(showCreateTable("casedelete").toLowerCase().contains("`acctsessionid`"), showCreateTable("casedelete"));
    }

    @Test
    void anIndexWhoseNameDiffersOnlyInCaseIsTheSameIndexOnMysql() throws Exception {
        exec("DROP TABLE IF EXISTS caseidx",
                "CREATE TABLE caseidx (username VARCHAR(10) NOT NULL DEFAULT '', KEY username (username))");
        var table = new TestTable(db, "caseidx");
        var username = new TestStringColumn(table, "username", JDBCType.VARCHAR, false, "", false, false, 10);
        table.addColumn(username);
        var index = new TestIndex(table, "Username", false);
        index.addColumn(username);
        table.addIndex(index);

        // used to try to add a second index "Username" and fail with a duplicate key name
        var actions = gentle.synchronizeDatabaseTable(table);

        assertEquals(List.of(), actions);
    }

    @Test
    void aFailedIndexChangeLeavesTheExistingIndexInPlace() throws Exception {
        exec("DROP TABLE IF EXISTS idxfail",
                "CREATE TABLE idxfail (a VARCHAR(10) NOT NULL DEFAULT '', KEY idx (a))",
                "INSERT INTO idxfail (a) VALUES ('x'), ('x')");
        var table = new TestTable(db, "idxfail");
        var a = new TestStringColumn(table, "a", JDBCType.VARCHAR, false, "", false, false, 10);
        table.addColumn(a);
        var unique = new TestIndex(table, "idx", true);
        unique.addColumn(a);
        table.addIndex(unique);

        // the duplicate rows make the unique index impossible: the change fails, and must be all-or-nothing
        assertThrows(SqlModellerException.class, () -> gentle.synchronizeDatabaseTable(table));

        var ddl = showCreateTable("idxfail");
        assertTrue(ddl.contains("KEY `idx` (`a`)"), ddl);
    }

    @Test
    void aChangedIndexIsReplacedInOneStep() throws Exception {
        exec("DROP TABLE IF EXISTS idxchange",
                "CREATE TABLE idxchange (a VARCHAR(10) NOT NULL DEFAULT '', b VARCHAR(10) NOT NULL DEFAULT '', KEY idx (a, b))");
        var table = new TestTable(db, "idxchange");
        var a = new TestStringColumn(table, "a", JDBCType.VARCHAR, false, "", false, false, 10);
        var b = new TestStringColumn(table, "b", JDBCType.VARCHAR, false, "", false, false, 10);
        table.addColumn(a);
        table.addColumn(b);
        var reversed = new TestIndex(table, "idx", false);
        reversed.addColumn(b);
        reversed.addColumn(a);
        table.addIndex(reversed);

        var actions = gentle.synchronizeDatabaseTable(table);

        assertEquals(1, actions.size());
        assertEquals(Action.Type.MODIFY_INDEX, actions.getFirst().type());
        var ddl = showCreateTable("idxchange");
        assertTrue(ddl.contains("KEY `idx` (`b`,`a`)"), ddl);
    }

    @Test
    void modifyingAnUnsignedIntegerColumnKeepsItUnsigned() throws Exception {
        exec("DROP TABLE IF EXISTS unsignedcol",
                "CREATE TABLE unsignedcol (n INT UNSIGNED NULL DEFAULT NULL, other INT UNSIGNED NOT NULL DEFAULT 5)");
        var table = new TestTable(db, "unsignedcol");
        // nullable differs, so "n" has to be modified; its UNSIGNED attribute isn't something the model mentions
        table.addColumn(new TestIntegerColumn(table, "n", JDBCType.INTEGER, false, "0", false));
        table.addColumn(new TestIntegerColumn(table, "other", JDBCType.INTEGER, false, "5", false));

        var actions = gentle.synchronizeDatabaseTable(table);

        assertEquals(1, actions.size());
        var ddl = showCreateTable("unsignedcol");
        assertTrue(ddl.contains("`n` int(10) unsigned NOT NULL DEFAULT 0"), ddl);
    }

    @Test
    void aModelledUnsignedColumnIsCreatedUnsigned() throws Exception {
        exec("DROP TABLE IF EXISTS unsignedmodel");
        var table = new TestTable(db, "unsignedmodel");
        table.addColumn(new TestIntegerColumn(table, "n", JDBCType.BIGINT, false, "0", false).asUnsigned());

        gentle.synchronizeDatabaseTable(table);

        var ddl = showCreateTable("unsignedmodel");
        assertTrue(ddl.contains("`n` bigint(20) unsigned NOT NULL DEFAULT 0"), ddl);
    }

    @Test
    void aCurrentTimestampDefaultIsTheSameWhateverItsSpelling() throws Exception {
        exec("DROP TABLE IF EXISTS tsdefault",
                "CREATE TABLE tsdefault (ts DATETIME NOT NULL DEFAULT current_timestamp())");
        var table = new TestTable(db, "tsdefault");
        table.addColumn(new TestDateTimeColumn(table, "ts", JDBCType.TIMESTAMP, false, "CURRENT_TIMESTAMP"));

        // used to be "modified" on every run, because the engine reports the default in its own spelling
        assertEquals(List.of(), gentle.synchronizeDatabaseTable(table));
    }

    @Test
    void numericDefaultsAreComparedByValue() throws Exception {
        exec("DROP TABLE IF EXISTS numdefault",
                "CREATE TABLE numdefault (amount DECIMAL(10,2) NOT NULL DEFAULT 0.00, n INT NOT NULL DEFAULT 5)");
        var table = new TestTable(db, "numdefault");
        table.addColumn(new TestDecimalColumn(table, "amount", 10, 2, false, "0"));
        table.addColumn(new TestIntegerColumn(table, "n", JDBCType.INTEGER, false, "'5'", false));

        assertEquals(List.of(), gentle.synchronizeDatabaseTable(table));
    }

    @Test
    void aDefaultThatReallyDiffersIsStillModified() throws Exception {
        exec("DROP TABLE IF EXISTS realdiff",
                "CREATE TABLE realdiff (n INT NOT NULL DEFAULT 5, ts DATETIME NOT NULL DEFAULT current_timestamp())");
        var table = new TestTable(db, "realdiff");
        table.addColumn(new TestIntegerColumn(table, "n", JDBCType.INTEGER, false, "6", false));
        table.addColumn(new TestDateTimeColumn(table, "ts", JDBCType.TIMESTAMP, false, "2020-01-01 00:00:00"));

        assertEquals(2, gentle.synchronizeDatabaseTable(table).size());
    }
}
