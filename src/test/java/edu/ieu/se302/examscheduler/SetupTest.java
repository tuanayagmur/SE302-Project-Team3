package edu.ieu.se302.examscheduler;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.Connection;
import java.sql.DriverManager;
import org.junit.jupiter.api.Test;

/** Checks that the project is set up correctly: the SQLite driver can be loaded. */
class SetupTest {

    @Test
    void sqliteDriverWorks() throws Exception {
        try (Connection c = DriverManager.getConnection("jdbc:sqlite::memory:")) {
            assertTrue(c.isValid(1));
        }
    }
}
