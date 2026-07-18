# spanner-java-issues

Template project for reproducing [Spanner Java client](https://github.com/googleapis/java-spanner) issues, using the [Spanner emulator](https://cloud.google.com/spanner/docs/emulator) started via Testcontainers.

## Requirements

- Docker (for the Spanner emulator)
- Java 25 is fetched automatically by the Gradle toolchain

## Usage

```sh
./gradlew test   # run the reproducer test
./gradlew jmh    # run the before/after benchmark
```

## Reproducing an issue

Create a branch per issue and adapt the test, the benchmark, or both:

1. `git checkout -b issue-<number-or-description>`
2. For a correctness issue: edit [`src/test/java/demo/SpannerEmulatorTest.java`](src/test/java/demo/SpannerEmulatorTest.java) so the test demonstrates the problem.
3. For a performance issue: edit [`src/jmh/java/demo/SpannerReadBenchmark.java`](src/jmh/java/demo/SpannerReadBenchmark.java). The `before` and `after` benchmarks start out identical — change one of them to compare the two variants.
4. Pin or change the client version in [`build.gradle.kts`](build.gradle.kts) if the issue is version-specific.
