# spanner-java-issues

Template project for reproducing [Spanner Java client](https://github.com/googleapis/java-spanner) issues, using the [Spanner emulator](https://cloud.google.com/spanner/docs/emulator) started via Testcontainers.

The client library itself is built from a **local checkout of [google-cloud-java](https://github.com/googleapis/google-cloud-java)** (typically your own fork), so client code changes can be tested directly.

## Requirements

- Docker (for the Spanner emulator)
- Maven (to build the client from the local checkout)
- Java 25 is fetched automatically by the Gradle toolchain

## Usage

```sh
# clone google-cloud-java, or your fork of it:
git clone https://github.com/googleapis/google-cloud-java ~/src/google-cloud-java

./gradlew installLocalSdkPlatform    # one-time: build sdk-platform-java into ~/.m2
./gradlew installLocalSpannerClient  # build the Spanner client from the checkout into ~/.m2
./gradlew test                       # run the reproducer test
./gradlew jmh                        # run the before/after benchmark
```

Re-run `./gradlew installLocalSpannerClient` after every change to the client checkout — the test and benchmark resolve the client from `~/.m2`, not from the checkout's source directly.

The checkout path is hardcoded to `~/src/google-cloud-java` in the `googleCloudJavaCheckout` value at the top of [`build.gradle.kts`](build.gradle.kts) — edit that line to use a different path.

## Reproducing an issue

Create a branch per issue and adapt the test, the benchmark, or both:

1. `git checkout -b issue-<number-or-description>`
2. For a correctness issue: edit [`src/test/java/demo/SpannerEmulatorTest.java`](src/test/java/demo/SpannerEmulatorTest.java) so the test demonstrates the problem.
3. For a performance issue: edit [`src/jmh/java/demo/SpannerReadBenchmark.java`](src/jmh/java/demo/SpannerReadBenchmark.java). The `before` and `after` benchmarks start out identical — change one of them to compare the two variants.
4. To test a client-side fix, edit the code in the local `google-cloud-java` checkout and re-run `./gradlew installLocalSpannerClient`.

The `Singers` table and its data are just a starting point — change the schema (the `CREATE TABLE` DDL in the setup), the number of rows (`ROWS` in the benchmark), or the column types and values to whatever is needed to reproduce the issue at hand.
