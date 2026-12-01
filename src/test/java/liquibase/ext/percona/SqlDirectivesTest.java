package liquibase.ext.percona;

/*
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

public class SqlDirectivesTest {

    @Test
    void hasDirectives() {
        assertFalse(SqlDirectives.hasDirectives(null));
        assertFalse(SqlDirectives.hasDirectives(""));
        assertFalse(SqlDirectives.hasDirectives("alter table person add column a int;"));
        assertFalse(SqlDirectives.hasDirectives("-- just a comment\nalter table person add column a int;"));
        // directive not on a separate line:
        assertFalse(SqlDirectives.hasDirectives("select 1; -- liquibasePercona:usePercona=\"true\""));

        assertTrue(SqlDirectives.hasDirectives("--liquibasePercona:usePercona=\"true\"\nalter table t add column a int;"));
        assertTrue(SqlDirectives.hasDirectives("  -- liquibasePercona:usePercona=\"true\"\nalter table t add column a int;"));
        assertTrue(SqlDirectives.hasDirectives("alter table t add column a int;\n--liquibasePercona:usePercona=\"true\""));
        assertTrue(SqlDirectives.hasDirectives("--LIQUIBASEPERCONA:usePercona=\"true\""));
        assertTrue(SqlDirectives.hasDirectives("--liquibasePercona:somethingUnknown"));
    }

    @Test
    void withoutDirectives() {
        assertEquals("alter table t add column a int;",
                SqlDirectives.withoutDirectives("--liquibasePercona:usePercona=\"true\"\nalter table t add column a int;"));
        assertEquals("alter table t add column a int;",
                SqlDirectives.withoutDirectives("  -- liquibasePercona:usePercona=\"true\"\r\n"
                        + "\t--liquibasePercona:perconaOptions=\"--alter-foreign-keys-method=auto\"\r\n"
                        + "alter table t add column a int;"));
        assertEquals("alter table t add column a int;\n",
                SqlDirectives.withoutDirectives("alter table t add column a int;\n--liquibasePercona:usePercona=\"false\""));
        assertEquals("-- a comment\nalter table t add column a int;",
                SqlDirectives.withoutDirectives("-- a comment\n--liquibasePercona:usePercona=\"true\"\nalter table t add column a int;"));
        assertEquals("alter table t add column a int;",
                SqlDirectives.withoutDirectives("alter table t add column a int;"));
        // directive not on a separate line is kept, the sql before it must not be removed:
        assertEquals("select 1; -- liquibasePercona:usePercona=\"true\"",
                SqlDirectives.withoutDirectives("select 1; -- liquibasePercona:usePercona=\"true\""));
        // the directive on the first line is kept, the directive on the second line is removed (starts on a separate line):
        assertEquals("select 1; --liquibasePercona:usePercona=\"true\"\nselect 2;",
                SqlDirectives.withoutDirectives("select 1; --liquibasePercona:usePercona=\"true\"\n"
                        + "--liquibasePercona:usePercona=\"true\"\nselect 2;"));
    }

    @Test
    void usePercona() {
        assertNull(SqlDirectives.usePercona(null));
        assertNull(SqlDirectives.usePercona("alter table t add column a int;"));
        assertNull(SqlDirectives.usePercona("--liquibasePercona:usePercona=\"maybe\""));
        assertNull(SqlDirectives.usePercona("--liquibasePercona:perconaOptions=\"--foo\""));

        assertEquals(Boolean.TRUE, SqlDirectives.usePercona("--liquibasePercona:usePercona=\"true\"\nalter table t add column a int;"));
        assertEquals(Boolean.FALSE, SqlDirectives.usePercona("--liquibasePercona:usePercona=\"false\"\nalter table t add column a int;"));
        assertEquals(Boolean.TRUE, SqlDirectives.usePercona("  -- liquibasePercona:usePercona=\"TRUE\"  \r\nalter table t add column a int;"));
        assertEquals(Boolean.FALSE, SqlDirectives.usePercona("alter table t add column a int;\n--liquibasePercona:usePercona=\"false\""));
    }

    @Test
    void perconaOptions() {
        assertNull(SqlDirectives.perconaOptions(null));
        assertNull(SqlDirectives.perconaOptions("alter table t add column a int;"));
        assertNull(SqlDirectives.perconaOptions("--liquibasePercona:usePercona=\"true\""));

        assertEquals("--alter-foreign-keys-method=auto --nocheck-unique-key-change",
                SqlDirectives.perconaOptions("--liquibasePercona:usePercona=\"true\"\n"
                        + "-- liquibasePercona:perconaOptions=\"--alter-foreign-keys-method=auto --nocheck-unique-key-change\"\r\n"
                        + "alter table t add column a int;"));
        assertEquals("", SqlDirectives.perconaOptions("--liquibasePercona:perconaOptions=\"\""));
    }
}
