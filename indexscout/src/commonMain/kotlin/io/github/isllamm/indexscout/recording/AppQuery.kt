package io.github.isllamm.indexscout.recording

private val checkedKeywords = setOf("SELECT", "WITH", "UPDATE", "DELETE")

/** Room's own statements contain one of these. */
private val roomMarkers = listOf(
    "room_master_table",
    "room_table_modification_log",
    "sqlite_master",
    "last_insert_rowid()",
    "changes()",
)

private val placeholderList = Regex("""\bIN\s*\(\s*\?(\s*,\s*\?)+\s*\)""", RegexOption.IGNORE_CASE)

/** True for queries that the app wrote and an index can help. */
internal fun isAppQuery(sql: String): Boolean {
    val keyword = withoutLeadingComments(sql).takeWhile(Char::isLetter).uppercase()
    return keyword in checkedKeywords && roomMarkers.none { it in sql }
}

/** Room writes `IN (?,?,?)` with one `?` per value. This gives every list size the same text. */
internal fun withOnePlaceholderPerList(sql: String): String = placeholderList.replace(sql, "IN (?)")

/** Room keeps the comments that a developer writes in `@Query`. */
private tailrec fun withoutLeadingComments(sql: String): String {
    val text = sql.trimStart()
    return when {
        text.startsWith("--") -> withoutLeadingComments(text.substringAfter('\n', missingDelimiterValue = ""))
        text.startsWith("/*") -> withoutLeadingComments(text.substringAfter("*/", missingDelimiterValue = ""))
        else -> text
    }
}
