package demo;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.cloud.NoCredentials;
import com.google.cloud.spanner.DatabaseClient;
import com.google.cloud.spanner.DatabaseId;
import com.google.cloud.spanner.InstanceConfigId;
import com.google.cloud.spanner.InstanceId;
import com.google.cloud.spanner.InstanceInfo;
import com.google.cloud.spanner.Mutation;
import com.google.cloud.spanner.Options;
import com.google.cloud.spanner.ReadOnlyTransaction;
import com.google.cloud.spanner.ResultSet;
import com.google.cloud.spanner.Spanner;
import com.google.cloud.spanner.SpannerException;
import com.google.cloud.spanner.SpannerOptions;
import com.google.cloud.spanner.Statement;
import java.util.List;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.testcontainers.gcloud.SpannerEmulatorContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * Reproducer for SPANNER-JAVA-REVIEW P0-3: a multi-use read-only transaction using {@link
 * Options.BeginTransactionOption#INLINE} is permanently poisoned when the statement that carries
 * the inline BeginTransaction fails before a transaction id is returned. Every subsequent
 * statement on the transaction then rethrows the stale error of the first statement, even though
 * no transaction was ever started on the backend.
 *
 * <p>Fixed by https://github.com/fornwall/google-cloud-java/pull/3.
 */
@Testcontainers
class SpannerEmulatorTest {

    static final String PROJECT = "test-project";
    static final String INSTANCE = "test-instance";
    static final String DATABASE = "test-database";

    @Container
    static final SpannerEmulatorContainer emulator =
            new SpannerEmulatorContainer("gcr.io/cloud-spanner-emulator/emulator:latest");

    static Spanner spanner;
    static DatabaseClient client;

    @BeforeAll
    static void setUp() throws Exception {
        spanner = SpannerOptions.newBuilder()
                .setProjectId(PROJECT)
                .setEmulatorHost(emulator.getEmulatorGrpcEndpoint())
                .setCredentials(NoCredentials.getInstance())
                .build()
                .getService();

        spanner.getInstanceAdminClient()
                .createInstance(InstanceInfo.newBuilder(InstanceId.of(PROJECT, INSTANCE))
                        .setInstanceConfigId(InstanceConfigId.of(PROJECT, "emulator-config"))
                        .setNodeCount(1)
                        .setDisplayName("Test instance")
                        .build())
                .get();

        spanner.getDatabaseAdminClient()
                .createDatabase(INSTANCE, DATABASE, List.of("""
                        CREATE TABLE Singers (
                          SingerId  INT64 NOT NULL,
                          FirstName STRING(200),
                          LastName  STRING(200),
                        ) PRIMARY KEY (SingerId)"""))
                .get();

        client = spanner.getDatabaseClient(DatabaseId.of(PROJECT, INSTANCE, DATABASE));

        client.write(List.of(
                insertSinger(1, "Marc", "Richards"),
                insertSinger(2, "Catalina", "Smith"),
                insertSinger(3, "Alice", "Trentor")));
    }

    static Mutation insertSinger(long id, String firstName, String lastName) {
        return Mutation.newInsertBuilder("Singers")
                .set("SingerId").to(id)
                .set("FirstName").to(firstName)
                .set("LastName").to(lastName)
                .build();
    }

    @AfterAll
    static void tearDown() {
        spanner.close();
    }

    /**
     * The statement that carries the inline BeginTransaction fails (invalid SQL), so no
     * transaction is ever started. The next, valid statement on the same transaction must then
     * attempt a new inline BeginTransaction and succeed — matching the recovery behavior of the
     * default EXPLICIT begin mode, where a failed BeginTransaction RPC is simply retried by the
     * next statement.
     *
     * <p>Against the current main branch of google-cloud-java this test fails: the second
     * statement rethrows the stale error of the first statement ("Unrecognized name: BadColumn"),
     * and keeps doing so forever.
     */
    @Test
    void inlineBeginReadOnlyTransactionIsNotPoisonedByFailedFirstStatement() {
        try (ReadOnlyTransaction txn = client.readOnlyTransaction(
                Options.beginTransactionOption(Options.BeginTransactionOption.INLINE))) {
            // The first statement fails and therefore never returns a transaction id.
            assertThrows(SpannerException.class, () -> {
                try (ResultSet rs = txn.executeQuery(Statement.of("SELECT BadColumn FROM Singers"))) {
                    rs.next();
                }
            });

            // The transaction must not be poisoned: this valid statement should carry a new
            // inline BeginTransaction and succeed.
            try (ResultSet rs = txn.executeQuery(Statement.of("SELECT COUNT(*) FROM Singers"))) {
                assertTrue(rs.next());
                assertEquals(3, rs.getLong(0));
                assertFalse(rs.next());
            }

            // The recovered transaction is fully functional, with a read timestamp and reusable
            // for further statements.
            try (ResultSet rs = txn.executeQuery(
                    Statement.of("SELECT FirstName FROM Singers WHERE SingerId = 1"))) {
                assertTrue(rs.next());
                assertEquals("Marc", rs.getString(0));
            }
            txn.getReadTimestamp();
        }
    }

    /** Sanity check that the inline-begin read-only transaction works on the happy path. */
    @Test
    void inlineBeginReadOnlyTransactionHappyPath() {
        try (ReadOnlyTransaction txn = client.readOnlyTransaction(
                Options.beginTransactionOption(Options.BeginTransactionOption.INLINE))) {
            try (ResultSet rs = txn.executeQuery(Statement.of("SELECT COUNT(*) FROM Singers"))) {
                assertTrue(rs.next());
                assertEquals(3, rs.getLong(0));
            }
            try (ResultSet rs = txn.executeQuery(
                    Statement.of("SELECT LastName FROM Singers WHERE SingerId = 2"))) {
                assertTrue(rs.next());
                assertEquals("Smith", rs.getString(0));
            }
        }
    }
}
