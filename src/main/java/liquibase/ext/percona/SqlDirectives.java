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

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The {@code --liquibasePercona:} directive lines of formatted SQL changelogs. The parser reads them, and
 * {@link PerconaRawSQLChange} strips them before the sql reaches the database.
 */
final class SqlDirectives {
    private static final String PREFIX = "(?im)^[ \\t]*--[ \\t]*liquibasePercona:";
    private static final Pattern DIRECTIVE_LINE = Pattern.compile(PREFIX + ".*(?:\\r?\\n|$)");
    private static final Pattern USE_PERCONA = Pattern.compile(PREFIX + "usePercona=\"(false|true)\"\\s*$");
    private static final Pattern PERCONA_OPTIONS = Pattern.compile(PREFIX + "perconaOptions=\"(.*)\"\\s*$");

    private SqlDirectives() {
    }

    /**
     * Whether the sql contains a {@code --liquibasePercona:} directive line.
     */
    static boolean hasDirectives(String sql) {
        return sql != null && DIRECTIVE_LINE.matcher(sql).find();
    }

    /**
     * Removes all {@code --liquibasePercona:} directive lines from the sql as
     * they might not be valid SQL comments (MySQL requires a space after "--").
     */
    static String withoutDirectives(String sql) {
        return DIRECTIVE_LINE.matcher(sql).replaceAll("");
    }

    /**
     * The value of the {@code usePercona} directive, or {@code null} if the sql has none.
     */
    static Boolean usePercona(String sql) {
        String value = find(USE_PERCONA, sql);
        return value == null ? null : Boolean.valueOf(value);
    }

    /**
     * The value of the {@code perconaOptions} directive, or {@code null} if the sql has none.
     */
    static String perconaOptions(String sql) {
        return find(PERCONA_OPTIONS, sql);
    }

    private static String find(Pattern pattern, String sql) {
        if (sql == null) {
            return null;
        }
        Matcher matcher = pattern.matcher(sql);
        return matcher.find() ? matcher.group(1) : null;
    }
}
