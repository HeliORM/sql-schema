package com.heliorm.sql;

import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;
import java.sql.JDBCType;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@code SqlVerifier} decides whether an index in the database already matches the one a caller
 * declared, and only reaches for {@code modeller.modifyIndex(...)} when it doesn't. Two indexes with
 * the same columns in a different order are not the same index - (login, sender) can't serve a lookup
 * that only supplies {@code login}, the way (sender, login) can't either - so this must say so, or an
 * existing wrongly-ordered index is never corrected.
 */
class SqlVerifierIndexOrderTest {

    @Test
    void anIndexWithTheSameColumnsInADifferentOrderIsNotTheSame() throws Exception {
        var table = new TestTable(new TestDatabase("test"), "Thing");
        var login = new TestStringColumn(table, "login", JDBCType.VARCHAR, 128);
        var sender = new TestStringColumn(table, "sender", JDBCType.VARCHAR, 128);

        var declared = new TestIndex(table, "thing_login_sender", true);
        declared.addColumn(login);
        declared.addColumn(sender);

        var reversedOnDisk = new TestIndex(table, "thing_login_sender", true);
        reversedOnDisk.addColumn(sender);
        reversedOnDisk.addColumn(login);

        assertFalse(isSame(declared, reversedOnDisk));
    }

    @Test
    void anIndexWithTheSameColumnsInTheSameOrderIsTheSame() throws Exception {
        var table = new TestTable(new TestDatabase("test"), "Thing");
        var login = new TestStringColumn(table, "login", JDBCType.VARCHAR, 128);
        var sender = new TestStringColumn(table, "sender", JDBCType.VARCHAR, 128);

        var declared = new TestIndex(table, "thing_login_sender", true);
        declared.addColumn(login);
        declared.addColumn(sender);

        var onDisk = new TestIndex(table, "thing_login_sender", true);
        onDisk.addColumn(login);
        onDisk.addColumn(sender);

        assertTrue(isSame(declared, onDisk));
    }

    private boolean isSame(Index one, Index other) throws Exception {
        // typesAreCompatible() is pure (no connection use), so a modeller that never gets a real
        // connection is fine here.
        var verifier = SqlVerifier.forModeller(SqlModeller.mysql(() -> null));
        Method method = SqlVerifier.class.getDeclaredMethod("isSame", Index.class, Index.class);
        method.setAccessible(true);
        return (boolean) method.invoke(verifier, one, other);
    }
}
