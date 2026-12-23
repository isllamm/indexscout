# IndexScout

Finds missing SQLite indexes in Kotlin Multiplatform apps that use Room, and checks each fix with SQLite's own query planner.

> Work in progress. Nothing is published yet.

## Targets

Android, iOS and JVM.

## Run the checks

This runs the tests on the JVM and on an iOS simulator, and checks the code format.

```bash
./gradlew check
```

## License

Apache-2.0. See [LICENSE](LICENSE).
