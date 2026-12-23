# Changelog

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and the versions follow [Semantic Versioning](https://semver.org).

## [Unreleased]

## [0.1.0] - 2026-12-24

### Added

- `IndexScout`, a `SQLiteDriver` that remembers which queries Room runs, and how often.
- `analyze()`, which finds the queries that need an index and proves each fix with SQLite's own query plan.
- `assertHealthy { }`, which fails a test when a query inside it needs an index.
- `ignoredTables`, for tables that are small enough to read in full.
- `analysisDriver`, for apps that use `AndroidSQLiteDriver`.
- Support for Android (API 23 and up), iOS (arm64 devices and simulators) and the JVM (11 and up).

[Unreleased]: https://github.com/isllamm/indexscout/compare/v0.1.0...HEAD
[0.1.0]: https://github.com/isllamm/indexscout/releases/tag/v0.1.0
