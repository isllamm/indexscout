package io.github.isllamm.indexscout.report

/** What `IndexScout.analyze()` found. Print it to read it. */
public class HealthReport internal constructor(
    /** Problems with a proven fix. The query that ran the most is first. */
    public val findings: List<Finding>,
    /** Queries that SQLite could not plan on the empty copy. */
    public val skippedQueries: List<SkippedQuery>,
    /** How many different queries were checked. */
    public val checkedQueries: Int,
) {
    /** True when no checked query needs a new index. */
    public val isHealthy: Boolean get() = findings.isEmpty()

    override fun toString(): String = renderText(this)
}

/** One problem in one query. */
public sealed interface Finding {
    /** The query, as Room sent it. A list of any size is written as `IN (?)`. */
    public val sql: String

    /** How many times it ran. */
    public val runs: Int
}

/** A query that reads or sorts more than it needs to, because an index is missing. */
public class MissingIndex internal constructor(
    override val sql: String,
    override val runs: Int,
    /** What SQLite does today, one line per step. */
    public val currentPlan: List<String>,
    /** Equally good choices. One of them is enough. */
    public val fixes: List<IndexFix>,
) : Finding

/** One index, or several that only help together. */
public class IndexFix internal constructor(
    /** The indexes to add. */
    public val indexes: List<SuggestedIndex>,
    /** What SQLite does once they exist, one line per step. */
    public val newPlan: List<String>,
)

/** An index to add. */
public class SuggestedIndex internal constructor(
    /** The table, as SQLite knows it. */
    public val table: String,
    /** The columns, in order. Version 0.1 always suggests one. */
    public val columns: List<String>,
)

/** A query that could not be checked. */
public class SkippedQuery internal constructor(
    /** The query, as Room sent it. */
    public val sql: String,
    /** What SQLite said about it. */
    public val reason: String,
)
