package com.heliorm.sql;

import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.sql.JDBCType;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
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
}
