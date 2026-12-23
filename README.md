# IndexScout

Finds missing SQLite indexes in Kotlin Multiplatform apps that use Room, and checks each fix with SQLite's own query planner.

> Work in progress. Nothing is published yet.

## Targets

Android, iOS and JVM.

## Run the tests

```bash
./gradlew :indexscout:jvmTest :indexscout:iosSimulatorArm64Test
```

## License

Apache-2.0. See [LICENSE](LICENSE).
