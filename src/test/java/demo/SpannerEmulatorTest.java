package demo;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.cloud.NoCredentials;
import com.google.cloud.spanner.DatabaseClient;
import com.google.cloud.spanner.DatabaseId;
import com.google.cloud.spanner.InstanceConfigId;
import com.google.cloud.spanner.InstanceId;
import com.google.cloud.spanner.InstanceInfo;
import com.google.cloud.spanner.Mutation;
import com.google.cloud.spanner.ResultSet;
import com.google.cloud.spanner.Spanner;
import com.google.cloud.spanner.SpannerOptions;
import com.google.cloud.spanner.Statement;
import java.util.List;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.testcontainers.gcloud.SpannerEmulatorContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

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

    @Test
    void readsBackInsertedRows() {
        try (ResultSet rs = client.singleUse().executeQuery(
                Statement.of("SELECT SingerId, FirstName, LastName FROM Singers ORDER BY SingerId"))) {
            assertTrue(rs.next());
            assertEquals(1, rs.getLong("SingerId"));
            assertEquals("Marc", rs.getString("FirstName"));
            assertEquals("Richards", rs.getString("LastName"));

            assertTrue(rs.next());
            assertEquals(2, rs.getLong("SingerId"));
            assertEquals("Catalina", rs.getString("FirstName"));

            assertTrue(rs.next());
            assertEquals(3, rs.getLong("SingerId"));
            assertEquals("Alice", rs.getString("FirstName"));

            assertFalse(rs.next());
        }
    }
}
