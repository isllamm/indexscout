package io.github.isllamm.indexscout.report

/** Says what to do in Room's own words. */
internal fun renderText(report: HealthReport): String = buildString {
    appendLine("IndexScout report")
    appendLine("Queries checked: ${report.checkedQueries}. Missing an index: ${report.findings.size}.")
    report.findings.forEach { finding ->
        appendLine()
        appendFinding(finding)
    }
    if (report.skippedQueries.isNotEmpty()) {
        appendLine()
        appendLine("Not checked:")
        report.skippedQueries.forEach { appendLine("  ${it.sql.onOneLine()} (${it.reason})") }
    }
}.trimEnd()

private fun StringBuilder.appendFinding(finding: Finding) {
    when (finding) {
        is MissingIndex -> appendMissingIndex(finding)
    }
}

private fun StringBuilder.appendMissingIndex(finding: MissingIndex) {
    appendLine(finding.sql.onOneLine())
    appendLine("  runs: ${finding.runs}")
    appendLine("  now:  ${finding.currentPlan.joinToString("; ")}")
    finding.fixes.forEachIndexed { position, fix ->
        val label = if (position == 0) "fix: " else "or:  "
        appendLine("  $label ${fix.indexes.joinToString(" and ") { it.asRoomIndex() }}")
        appendLine("  then: ${fix.newPlan.joinToString("; ")}")
    }
}

private fun SuggestedIndex.asRoomIndex(): String {
    val names = columns.joinToString { "\"$it\"" }
    return "Index($names) on the \"$table\" entity"
}

private fun String.onOneLine(): String = trim().replace(Regex("\\s+"), " ")
