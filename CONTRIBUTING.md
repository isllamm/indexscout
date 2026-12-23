# Contributing

Issues and pull requests are welcome.

## Report a wrong or a missing suggestion

Open an issue with three things: the `CREATE TABLE` statements, the query, and the report that you got.

## Run the checks

You need JDK 21 and the Android SDK. The iOS tests run only on a Mac with Xcode.

```bash
./gradlew check
```

The Android tests need a phone or an emulator:

```bash
./gradlew :indexscout:connectedAndroidDeviceTest
```

## Change a rule

1. Add a case to [docs/detection_rules.py](docs/detection_rules.py), and run it with `python3 docs/detection_rules.py`. It needs no build, so it is the fastest way to try an idea.
2. Add the same case to [RuleCases.kt](indexscout/src/commonTest/kotlin/io/github/isllamm/indexscout/analysis/RuleCases.kt), and see the test fail.
3. Change the code until it passes.

Each case is also tested the other way round: after you add the suggested index, there must be nothing left to report.

## Before you push

- `./gradlew spotlessApply` fixes the format.
- `./gradlew :indexscout:updateKotlinAbi` accepts a change to the public API. Commit the changed files in `indexscout/api`.
- Add a line to [CHANGELOG.md](CHANGELOG.md) if users will notice the change.

[docs/PLAN.md](docs/PLAN.md) explains the design and which package may use which.
