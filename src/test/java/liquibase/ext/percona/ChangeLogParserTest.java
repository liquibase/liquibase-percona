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

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.logging.Handler;
import java.util.logging.Level;
import java.util.logging.LogRecord;
import java.util.logging.Logger;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import liquibase.change.Change;
import liquibase.change.core.RawSQLChange;
import liquibase.change.core.TagDatabaseChange;
import liquibase.changelog.ChangeLogParameters;
import liquibase.changelog.ChangeSet;
import liquibase.changelog.DatabaseChangeLog;
import liquibase.changeset.ChangeSetServiceFactory;
import liquibase.database.core.MySQLDatabase;
import liquibase.parser.ChangeLogParser;
import liquibase.parser.ChangeLogParserFactory;
import liquibase.precondition.Precondition;
import liquibase.precondition.core.NotPrecondition;
import liquibase.precondition.core.PreconditionContainer;
import liquibase.precondition.core.SqlPrecondition;
import liquibase.resource.DirectoryResourceAccessor;
import liquibase.resource.ResourceAccessor;
import liquibase.statement.SqlStatement;
import liquibase.statement.core.RawSqlStatement;

@ExtendWith(RestoreSystemPropertiesExtension.class)
public class ChangeLogParserTest {

    private ResourceAccessor resourceAccessor;

    @BeforeEach
    public void setup() throws IOException {
        String packagePath = ChangeLogParserTest.class.getPackage().getName().replaceAll("\\.", "/");
        resourceAccessor = new DirectoryResourceAccessor(
                new File("target/test-classes/" + packagePath + "/changelog/")
                        .getCanonicalFile());
    }

    @AfterEach
    public void unregisterDelegate() {
        ChangeLogParserFactory.getInstance().getParsers().stream()
                .filter(DelegatingTestFormattedSqlChangeLogParser.class::isInstance)
                .forEach(ChangeLogParserFactory.getInstance()::unregister);
        DelegatingTestFormattedSqlChangeLogParser.CREATED.clear();
        CastingTestChangeSetService.setActive(false);
    }

    private DatabaseChangeLog loadChangeLog(String filename) throws Exception {
        ChangeLogParserFactory parserFactory = ChangeLogParserFactory.getInstance();
        ChangeLogParser parser = parserFactory.getParser(filename, resourceAccessor);
        return parser.parse(filename, new ChangeLogParameters(), resourceAccessor);
    }

    private static void assertChange(Change change, Class<? extends PerconaChange> type, Boolean usePercona,
            String perconaOptions) {
        Assertions.assertEquals(type, change.getClass());
        Assertions.assertEquals(usePercona, ((PerconaChange)change).getUsePercona());
        Assertions.assertEquals(perconaOptions, ((PerconaChange)change).getPerconaOptions());
    }

    private static void assertChangeLog(DatabaseChangeLog changelog) {
        Assertions.assertEquals(4, changelog.getChangeSets().size());
        Change change = changelog.getChangeSets().get(1).getChanges().get(0);
        assertChange(change, PerconaAddColumnChange.class, Boolean.FALSE, null);
        change = changelog.getChangeSets().get(2).getChanges().get(0);
        assertChange(change, PerconaAddColumnChange.class, null, "--foo");

        ChangeSet changeSet = changelog.getChangeSets().get(3);
        Assertions.assertEquals(PreconditionContainer.FailOption.WARN, changeSet.getPreconditions().getOnFail());
        Assertions.assertInstanceOf(NotPrecondition.class, changeSet.getPreconditions().getNestedPreconditions().get(0));
        Assertions.assertEquals("Comments should go after the precondition. Otherwise, Liquibase returns an error.", changeSet.getComments());
    }

    @Test
    public void testReadLiquibaseUsePerconaFlagYAML() throws Exception {
        DatabaseChangeLog changelog = loadChangeLog("test-changelog.yaml");
        assertChangeLog(changelog);
    }

    @Test
    public void testReadLiquibaseUsePerconaFlagXML() throws Exception {
        DatabaseChangeLog changelog = loadChangeLog("test-changelog.xml");
        assertChangeLog(changelog);
    }

    @Test
    public void testReadLiquibaseUsePerconaFlagSQL() throws Exception {
        DatabaseChangeLog changelog = loadChangeLog("test-changelog.sql");
        Assertions.assertEquals(5, changelog.getChangeSets().size());

        // changeset 1
        ChangeSet changeSet = changelog.getChangeSets().get(0);
        Change change = changeSet.getChanges().get(0);
        assertChange(change, PerconaRawSQLChange.class, null, null);
        Assertions.assertEquals(1, changeSet.getRollback().getChanges().size());
        Change rollback = changeSet.getRollback().getChanges().get(0);
        assertChange(rollback, PerconaRawSQLChange.class, null, null);

        // changeset 2
        changeSet = changelog.getChangeSets().get(1);
        change = changeSet.getChanges().get(0);
        assertChange(change, PerconaRawSQLChange.class, Boolean.FALSE, null);
        rollback = changeSet.getRollback().getChanges().get(0);
        assertChange(rollback, PerconaRawSQLChange.class, Boolean.FALSE, null);

        // changeset 3
        changeSet = changelog.getChangeSets().get(2);
        change = changeSet.getChanges().get(0);
        assertChange(change, PerconaRawSQLChange.class, null, "--foo");
        rollback = changeSet.getRollback().getChanges().get(0);
        assertChange(rollback, PerconaRawSQLChange.class, null, "--foo");

        // changeset 4
        changeSet = changelog.getChangeSets().get(3);
        change = changeSet.getChanges().get(0);
        assertChange(change, PerconaRawSQLChange.class, Boolean.TRUE, null);
        rollback = changeSet.getRollback().getChanges().get(0);
        assertChange(rollback, PerconaRawSQLChange.class, Boolean.TRUE, null);

        // changeset 5 - with preconditions
        changeSet = changelog.getChangeSets().get(4);
        change = changeSet.getChanges().get(0);
        assertChange(change, PerconaRawSQLChange.class, null, null);
        Assertions.assertEquals(PreconditionContainer.FailOption.WARN, changeSet.getPreconditions().getOnFail());
        Precondition precondition = changeSet.getPreconditions().getNestedPreconditions().get(0);
        Assertions.assertInstanceOf(SqlPrecondition.class, precondition);
        Assertions.assertEquals("SELECT COUNT(*) FROM example_table", ((SqlPrecondition) precondition).getSql());
        Assertions.assertEquals("/* Comments should go after the precondition. Otherwise, Liquibase returns an error. */", changeSet.getComments());
    }

    @Test
    public void testReadLiquibaseUsePerconaFlagSQL_defaultOff() throws Exception {
        System.setProperty(Configuration.DEFAULT_ON, "false");
        DatabaseChangeLog changelog = loadChangeLog("test-changelog.sql");
        Assertions.assertEquals(5, changelog.getChangeSets().size());

        // changeset 1
        ChangeSet changeSet = changelog.getChangeSets().get(0);
        Change change = changeSet.getChanges().get(0);
        Assertions.assertSame(RawSQLChange.class, change.getClass());
        Assertions.assertFalse(change instanceof PerconaRawSQLChange);
        Assertions.assertEquals(1, changeSet.getRollback().getChanges().size());
        Change rollback = changeSet.getRollback().getChanges().get(0);
        Assertions.assertSame(RawSQLChange.class, rollback.getClass());
        Assertions.assertFalse(rollback instanceof PerconaRawSQLChange);

        // changeset 2 - converted although percona is not used, so its directive line is not sent to the database
        changeSet = changelog.getChangeSets().get(1);
        change = changeSet.getChanges().get(0);
        assertChange(change, PerconaRawSQLChange.class, Boolean.FALSE, null);
        rollback = changeSet.getRollback().getChanges().get(0);
        Assertions.assertSame(RawSQLChange.class, rollback.getClass());
        Assertions.assertFalse(rollback instanceof PerconaRawSQLChange);

        // changeset 3 - also carries a directive line
        changeSet = changelog.getChangeSets().get(2);
        change = changeSet.getChanges().get(0);
        assertChange(change, PerconaRawSQLChange.class, null, "--foo");
        rollback = changeSet.getRollback().getChanges().get(0);
        Assertions.assertSame(RawSQLChange.class, rollback.getClass());
        Assertions.assertFalse(rollback instanceof PerconaRawSQLChange);

        // changeset 4 - the only one, that explicitly uses percona
        changeSet = changelog.getChangeSets().get(3);
        change = changeSet.getChanges().get(0);
        assertChange(change, PerconaRawSQLChange.class, Boolean.TRUE, null);
        rollback = changeSet.getRollback().getChanges().get(0);
        assertChange(rollback, PerconaRawSQLChange.class, Boolean.TRUE, null);

        // changeset 5 - with preconditions
        changeSet = changelog.getChangeSets().get(4);
        change = changeSet.getChanges().get(0);
        Assertions.assertSame(RawSQLChange.class, change.getClass());
        Assertions.assertFalse(change instanceof PerconaRawSQLChange);
        Assertions.assertEquals(PreconditionContainer.FailOption.WARN, changeSet.getPreconditions().getOnFail());
        Precondition precondition = changeSet.getPreconditions().getNestedPreconditions().get(0);
        Assertions.assertInstanceOf(SqlPrecondition.class, precondition);
        Assertions.assertEquals("SELECT COUNT(*) FROM example_table", ((SqlPrecondition) precondition).getSql());
    }

    @Test
    public void testDirectiveLinesNotSentWhenPerconaIsOff() throws Exception {
        System.setProperty(Configuration.DEFAULT_ON, "false");
        DatabaseChangeLog changelog = loadChangeLog("test-changelog-directives.sql");

        ChangeSet keepsComments = changelog.getChangeSets().get(0);
        PerconaRawSQLChange change = (PerconaRawSQLChange) keepsComments.getChanges().get(0);
        Assertions.assertSame(keepsComments, change.getChangeSet());
        Assertions.assertFalse(change.isStripCommentsUsedDefaultValue());
        SqlStatement[] statements = change.generateStatements(new MySQLDatabase());
        Assertions.assertEquals(1, statements.length);
        Assertions.assertEquals("CREATE TABLE person (id INT)", ((RawSqlStatement) statements[0]).getSql());

        ChangeSet usesDefault = changelog.getChangeSets().get(1);
        PerconaRawSQLChange defaultChange = (PerconaRawSQLChange) usesDefault.getChanges().get(0);
        Assertions.assertTrue(defaultChange.isStripCommentsUsedDefaultValue());
    }

    @Test
    public void testReadLiquibaseUsePerconaFlagSQL_keepsLabelsAndContexts() throws Exception {
        DatabaseChangeLog changelog = loadChangeLog("test-changelog-labels.sql");
        ChangeSet changeSet = changelog.getChangeSets().get(0);
        assertChange(changeSet.getChanges().get(0), PerconaRawSQLChange.class, Boolean.TRUE, null);
        Assertions.assertTrue(changeSet.getLabels().getLabels().contains("keep"));
        Assertions.assertEquals("ctx", changeSet.getContextFilter().toString());
    }

    @Test
    public void testReadLiquibaseUsePerconaFlagSQL_delegatesToNextFormattedSqlParser() throws Exception {
        ChangeLogParserFactory.getInstance().register(new DelegatingTestFormattedSqlChangeLogParser());
        DatabaseChangeLog changelog = loadChangeLog("test-changelog-delegated-root.sql");

        Assertions.assertEquals(3, changelog.getChangeSets().size());
        ChangeSet included = changelog.getChangeSets().get(0);
        Assertions.assertEquals("included", included.getId());
        assertChange(included.getChanges().get(0), PerconaRawSQLChange.class, Boolean.TRUE, null);
        Assertions.assertEquals(1, included.getRollback().getChanges().size());
        assertChange(included.getRollback().getChanges().get(0), PerconaRawSQLChange.class, Boolean.TRUE, null);

        ChangeSet root = changelog.getChangeSets().get(1);
        Assertions.assertEquals("root", root.getId());
        assertChange(root.getChanges().get(0), PerconaRawSQLChange.class, Boolean.TRUE, null);

        for (ChangeSet changeSet : changelog.getChangeSets()) {
            Assertions.assertTrue(DelegatingTestFormattedSqlChangeLogParser.CREATED.stream().anyMatch(c -> c == changeSet),
                    "changeset " + changeSet.getId() + " was replaced instead of kept");
        }
    }

    @Test
    public void testReadLiquibaseUsePerconaFlagSQL_leavesChangeSetsWithOtherChangesAlone() throws Exception {
        ChangeLogParserFactory.getInstance().register(new DelegatingTestFormattedSqlChangeLogParser());
        DatabaseChangeLog changelog = loadChangeLog("test-changelog-delegated-root.sql");

        ChangeSet tagged = changelog.getChangeSets().get(2);
        Assertions.assertEquals("tagged", tagged.getId());
        Assertions.assertEquals(2, tagged.getChanges().size());
        Assertions.assertSame(RawSQLChange.class, tagged.getChanges().get(0).getClass());
        Assertions.assertInstanceOf(TagDatabaseChange.class, tagged.getChanges().get(1));
    }

    @Test
    public void testReadLiquibaseUsePerconaFlagSQL_warnsWhenPerconaIsRequestedWithOtherChanges() throws Exception {
        List<String> warnings = new ArrayList<>();
        Handler handler = new Handler() {
            @Override
            public void publish(LogRecord logRecord) {
                if (logRecord.getLevel() == Level.WARNING) {
                    warnings.add(logRecord.getMessage());
                }
            }

            @Override
            public void flush() {
                // nothing is buffered
            }

            @Override
            public void close() {
                // nothing to release
            }
        };
        // liquibase names its java.util.logging loggers after the first two package segments
        Logger logger = Logger.getLogger("liquibase.ext");
        logger.addHandler(handler);
        try {
            ChangeLogParserFactory.getInstance().register(new DelegatingTestFormattedSqlChangeLogParser());
            loadChangeLog("test-changelog-delegated-root.sql");
        } finally {
            logger.removeHandler(handler);
        }

        Assertions.assertEquals(1, warnings.size(), warnings.toString());
        Assertions.assertTrue(warnings.get(0).contains("::tagged::Bob"), warnings.get(0));
    }

    @Test
    public void testReadLiquibaseUsePerconaFlagSQL_keepsChangeSetsOfAnotherChangeSetService() throws Exception {
        ChangeSetServiceFactory.getInstance().register(new CastingTestChangeSetService());
        CastingTestChangeSetService.setActive(true);
        DatabaseChangeLog changelog = loadChangeLog("test-changelog.sql");

        Assertions.assertEquals(5, changelog.getChangeSets().size());
        int rollbackChanges = 0;
        for (ChangeSet changeSet : changelog.getChangeSets()) {
            Assertions.assertInstanceOf(CastingTestChangeSetService.CastingTestChangeSet.class, changeSet);
            Assertions.assertFalse(changeSet.getChanges().isEmpty());
            for (Change change : changeSet.getChanges()) {
                assertBelongsTo(changeSet, change);
            }
            for (Change change : changeSet.getRollback().getChanges()) {
                assertBelongsTo(changeSet, change);
                rollbackChanges++;
            }
        }
        Assertions.assertEquals(4, rollbackChanges);
    }

    private static void assertBelongsTo(ChangeSet changeSet, Change change) {
        Assertions.assertSame(PerconaRawSQLChange.class, change.getClass());
        Assertions.assertSame(changeSet, change.getChangeSet());
        Assertions.assertEquals(CastingTestChangeSetService.END_DELIMITER, ((PerconaRawSQLChange) change).getEndDelimiter());
        Assertions.assertDoesNotThrow(((PerconaRawSQLChange) change)::getTargetTableName);
    }
}
