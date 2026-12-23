package io.github.isllamm.indexscout.analysis

import io.github.isllamm.indexscout.schema.Column
import io.github.isllamm.indexscout.schema.SchemaCopy
import io.github.isllamm.indexscout.schema.SchemaObject

private val word = Regex("""[\p{L}\p{N}_]+""")

/**
 * Columns worth trying: the query mentions both the column and its table.
 *
 * This is a guess on purpose. A wrong guess costs one more trial and never a wrong report, because
 * SQLite decides which index it uses.
 */
internal fun candidateColumns(sql: String, copy: SchemaCopy): List<Column> {
    val words = withViewWords(wordsIn(sql), copy.views)
    return copy.indexableColumns.filter { it.table.lowercase() in words && it.name.lowercase() in words }
}

/** A query on a view reads the view's tables, so the words of the view count too. */
private tailrec fun withViewWords(words: Set<String>, views: List<SchemaObject>): Set<String> {
    val more = words + views.filter { it.name.lowercase() in words }.flatMap { wordsIn(it.createSql) }
    return if (more.size == words.size) words else withViewWords(more, views)
}

private fun wordsIn(sql: String): Set<String> = word.findAll(sql.lowercase()).map { it.value }.toSet()
