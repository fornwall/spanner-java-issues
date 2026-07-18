# spanner-java-issues

Template project for reproducing [Spanner Java client](https://github.com/googleapis/java-spanner) issues, using the [Spanner emulator](https://cloud.google.com/spanner/docs/emulator) started via Testcontainers.

## This branch: P0-3 — inline-begin read-only transaction permanently poisoned

Reproducer for SPANNER-JAVA-REVIEW P0-3, fixed by
[fornwall/google-cloud-java#3](https://github.com/fornwall/google-cloud-java/pull/3).

A multi-use read-only transaction using `Options.BeginTransactionOption.INLINE` sends the
`BeginTransaction` inlined with its first statement. If that first statement fails before a
transaction id is returned (e.g. invalid SQL), the transaction object is permanently poisoned:
every subsequent statement rethrows the stale error of the first statement, even though no
transaction was ever started on the backend. The default EXPLICIT begin mode recovers from a
failed begin by simply retrying it on the next statement.

The test `inlineBeginReadOnlyTransactionIsNotPoisonedByFailedFirstStatement` in
[`SpannerEmulatorTest`](src/test/java/demo/SpannerEmulatorTest.java) runs a failing query
(`SELECT BadColumn FROM Singers`) as the first statement of an inline-begin read-only
transaction, and then asserts that a valid query on the same transaction succeeds.

### Results

Against `google-cloud-java` **main** (2f915ab1a98) the test **fails** — the second, valid query
(`SELECT COUNT(*) FROM Singers`) throws the first statement's stale error:

```
com.google.cloud.spanner.SpannerException: INVALID_ARGUMENT: io.grpc.StatusRuntimeException:
INVALID_ARGUMENT: Unrecognized name: BadColumn [at 1:8]
SELECT BadColumn FROM Singers
       ^ - Statement: 'SELECT BadColumn FROM Singers'
```

Against the fix branch `fix/p0-3-readonly-inline-begin-poisoned` the test **passes** (see below).

To reproduce, point `googleCloudJavaCheckout` in `build.gradle.kts` at a checkout of
https://github.com/fornwall/google-cloud-java on the respective branch, then run
`./gradlew installLocalSpannerClient test` for each branch.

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
