package com.heliorm.sql;

import org.junit.jupiter.api.Test;

import java.sql.JDBCType;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * {@code SqlIndex} is how {@code SqlModeller.readTable()} reports a composite index read back from the
 * database - its columns are added in {@code DatabaseMetaData.getIndexInfo()}'s ORDINAL_POSITION order,
 * which is the index's real column order. A lookup can only use a composite index's leading column(s),
 * so that order has to survive into {@code columns()}, not just the set of names.
 */
class SqlIndexTest {

    @Test
    void columnsAreReturnedInTheOrderTheyWereAdded() {
        var table = new TestTable(new TestDatabase("test"), "Thing");
        var sender = new TestStringColumn(table, "sender", JDBCType.VARCHAR, 128);
        var login = new TestStringColumn(table, "login", JDBCType.VARCHAR, 128);

        var index = new SqlIndex(table, "thing_login_sender", true);
        index.addColunm(login);
        index.addColunm(sender);

        assertEquals(List.of("login", "sender"), index.columns().stream().map(Column::name).toList());
    }
}
