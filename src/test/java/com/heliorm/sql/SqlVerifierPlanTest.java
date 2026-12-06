package com.heliorm.sql;

import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.sql.JDBCType;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** {@code plan()} says what {@code synchronizeDatabaseTable()} would do, and changes nothing. */
class SqlVerifierPlanTest extends AbstractSqlTest {

    private static SqlVerifier gentle;

    @BeforeAll
    static void mysqlOnly() {
        Assumptions.assumeTrue(isMysql(), "these tests set tables up with MySQL/MariaDB DDL");
        gentle = SqlVerifier.forModeller(modeller, false, false);
    }

    @Test
    void planForAMissingTableIsToCreateItAndCreatesNothing() throws Exception {
        exec("DROP TABLE IF EXISTS plan_missing");
        var table = new TestTable(db, "plan_missing");
        table.addColumn(new TestIntegerColumn(table, "a", JDBCType.INTEGER, true, false, false));

        var plan = gentle.plan(table);

        assertEquals(List.of(Action.Type.CREATE_TABLE), plan.stream().map(Action::type).toList());
        assertFalse(modeller.tableExists(table), "plan must not create the table");
        // and the real run then does exactly what was planned
        assertEquals(plan, gentle.synchronizeDatabaseTable(table));
        assertTrue(modeller.tableExists(table));
    }

    @Test
    void planForATableInSyncIsEmpty() throws Exception {
        exec("DROP TABLE IF EXISTS plan_sync", "CREATE TABLE plan_sync (a INT NULL)");
        var table = new TestTable(db, "plan_sync");
        table.addColumn(new TestIntegerColumn(table, "a", JDBCType.INTEGER, true, false, false));

        assertEquals(List.of(), gentle.plan(table));
    }

    @Test
    void planForADriftedTableChangesNothingAndMatchesWhatSynchronizeDoes() throws Exception {
        exec("DROP TABLE IF EXISTS plan_drift",
                "CREATE TABLE plan_drift (a VARCHAR(10) NOT NULL DEFAULT '', b INT NULL, KEY ia (a))");
        var before = showCreateTable("plan_drift");
        var table = new TestTable(db, "plan_drift");
        // a is wider than in the database (modify), c is new (add), ia is on the modified column, ic is new
        var a = new TestStringColumn(table, "a", JDBCType.VARCHAR, false, "", false, false, 20);
        var b = new TestIntegerColumn(table, "b", JDBCType.INTEGER, true, false, false);
        var c = new TestIntegerColumn(table, "c", JDBCType.INTEGER, true, false, false);
        table.addColumn(a);
        table.addColumn(b);
        table.addColumn(c);
        var ia = new TestIndex(table, "ia", false);
        ia.addColumn(a);
        table.addIndex(ia);
        var ic = new TestIndex(table, "ic", false);
        ic.addColumn(c);
        table.addIndex(ic);

        var plan = gentle.plan(table);

        assertEquals(before, showCreateTable("plan_drift"), "plan must not change the table");
        assertEquals(List.of(Action.Type.ADD_COLUMN, Action.Type.MODIFY_COLUMN, Action.Type.ADD_INDEX),
                plan.stream().map(Action::type).sorted().toList());
        assertEquals(plan, gentle.synchronizeDatabaseTable(table), "what was planned is what is done");
        assertEquals(List.of(), gentle.plan(table), "nothing is left to do afterwards");
    }
}
