package io.github.isllamm.indexscout

import io.github.isllamm.indexscout.report.HealthReport

/**
 * Runs [block] and fails the test if one of its queries needs an index.
 *
 * Only queries that run inside [block] are checked, so call the DAO or the repository there. A query
 * that cannot be checked does not fail the test. [IndexScout.analyze] lists it.
 */
public inline fun <T> IndexScout.assertHealthy(block: () -> T): T {
    clear()
    val result = block()
    analyze().throwIfUnhealthy()
    return result
}

@PublishedApi
internal fun HealthReport.throwIfUnhealthy() {
    if (checkedQueries == 0) {
        throw AssertionError("IndexScout checked no query. Is this IndexScout passed to setDriver()?\n$this")
    }
    if (!isHealthy) throw AssertionError(toString())
}
