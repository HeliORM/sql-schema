package com.heliorm.sql;

import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.sql.JDBCType;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** A DATETIME column's fractional-second precision is created, read back and kept in step. */
class SqlVerifierDateTimePrecisionTest extends AbstractSqlTest {

    private static SqlVerifier gentle;

    @BeforeAll
    static void mysqlOnly() {
        Assumptions.assumeTrue(isMysql(), "precision is modelled for MySQL/MariaDB only");
        gentle = SqlVerifier.forModeller(modeller, false, false);
    }

    private static TestTable tableWith(String name, int precision) {
        var table = new TestTable(db, name);
        table.addColumn(new TestDateTimeColumn(table, "at", JDBCType.TIMESTAMP, false).withPrecision(precision));
        return table;
    }

    @Test
    void createdColumnHasThePrecision() throws Exception {
        exec("DROP TABLE IF EXISTS dt_create");
        gentle.synchronizeDatabaseTable(tableWith("dt_create", 3));

        assertTrue(showCreateTable("dt_create").contains("datetime(3)"), showCreateTable("dt_create"));
    }

    @Test
    void columnWithTheSamePrecisionIsInSync() throws Exception {
        exec("DROP TABLE IF EXISTS dt_same", "CREATE TABLE dt_same (at DATETIME(3) NOT NULL)");

        assertEquals(List.of(), gentle.plan(tableWith("dt_same", 3)));
    }

    @Test
    void wholeSecondColumnIsInSyncWithPrecisionZero() throws Exception {
        exec("DROP TABLE IF EXISTS dt_zero", "CREATE TABLE dt_zero (at DATETIME NOT NULL)");

        assertEquals(List.of(), gentle.plan(tableWith("dt_zero", 0)));
    }

    @Test
    void changedPrecisionIsModified() throws Exception {
        exec("DROP TABLE IF EXISTS dt_change", "CREATE TABLE dt_change (at DATETIME NOT NULL)");
        gentle.synchronizeDatabaseTable(tableWith("dt_change", 3));

        assertTrue(showCreateTable("dt_change").contains("datetime(3)"), showCreateTable("dt_change"));
    }
}
