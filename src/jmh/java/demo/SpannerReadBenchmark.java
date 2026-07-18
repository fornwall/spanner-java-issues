package demo;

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
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import org.openjdk.jmh.annotations.Benchmark;
import org.openjdk.jmh.annotations.BenchmarkMode;
import org.openjdk.jmh.annotations.Fork;
import org.openjdk.jmh.annotations.Measurement;
import org.openjdk.jmh.annotations.Mode;
import org.openjdk.jmh.annotations.OutputTimeUnit;
import org.openjdk.jmh.annotations.Scope;
import org.openjdk.jmh.annotations.Setup;
import org.openjdk.jmh.annotations.State;
import org.openjdk.jmh.annotations.TearDown;
import org.openjdk.jmh.annotations.Warmup;
import org.openjdk.jmh.infra.Blackhole;
import org.testcontainers.gcloud.SpannerEmulatorContainer;

/**
 * "before" and "after" are identical on the main branch. On an issue branch,
 * change one of them (or the client setup) to compare the two.
 */
@State(Scope.Benchmark)
@BenchmarkMode(Mode.Throughput)
@OutputTimeUnit(TimeUnit.SECONDS)
@Warmup(iterations = 2, time = 2)
@Measurement(iterations = 3, time = 2)
@Fork(1)
public class SpannerReadBenchmark {

    static final String PROJECT = "test-project";
    static final String INSTANCE = "test-instance";
    static final String DATABASE = "test-database";
    static final int ROWS = 1_000;

    SpannerEmulatorContainer emulator;
    Spanner spanner;
    DatabaseClient client;

    @Setup
    public void setUp() throws Exception {
        emulator = new SpannerEmulatorContainer("gcr.io/cloud-spanner-emulator/emulator:latest");
        emulator.start();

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
                        .setDisplayName("Benchmark instance")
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

        List<Mutation> batch = new ArrayList<>();
        for (long id = 1; id <= ROWS; id++) {
            batch.add(Mutation.newInsertBuilder("Singers")
                    .set("SingerId").to(id)
                    .set("FirstName").to("FirstName-" + id)
                    .set("LastName").to("LastName-" + id)
                    .build());
            if (batch.size() == 500) {
                client.write(batch);
                batch.clear();
            }
        }
        if (!batch.isEmpty()) {
            client.write(batch);
        }
    }

    @TearDown
    public void tearDown() {
        spanner.close();
        emulator.stop();
    }

    void readAllRows(Blackhole bh) {
        try (ResultSet rs = client.singleUse().executeQuery(
                Statement.of("SELECT SingerId, FirstName, LastName FROM Singers"))) {
            while (rs.next()) {
                bh.consume(rs.getLong(0));
                bh.consume(rs.getString(1));
                bh.consume(rs.getString(2));
            }
        }
    }

    @Benchmark
    public void before(Blackhole bh) {
        readAllRows(bh);
    }

    @Benchmark
    public void after(Blackhole bh) {
        readAllRows(bh);
    }
}
