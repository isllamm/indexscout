package io.github.isllamm.indexscout.analysis

/** How many steps of a query plan do work that an index could save. */
internal fun countSlowSteps(plan: List<String>): Int = plan.count(::isSlow)

private fun isSlow(step: String): Boolean = readsEverything(step) || sortsByHand(step) || buildsIndexOnEveryRun(step)

/** `SEARCH` without `USING` is how SQLite prints MIN and MAX on a column that has no index. */
private fun readsEverything(step: String): Boolean =
    step.startsWith("SCAN ") || (step.startsWith("SEARCH ") && " USING " !in step)

private fun sortsByHand(step: String): Boolean = "TEMP B-TREE" in step

private fun buildsIndexOnEveryRun(step: String): Boolean = " USING AUTOMATIC " in step
