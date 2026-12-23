package io.github.isllamm.indexscout.schema

import androidx.sqlite.SQLiteConnection
import kotlin.concurrent.atomics.AtomicReference
import kotlin.concurrent.atomics.ExperimentalAtomicApi

/** Remembers the newest schema that any connection has seen. Safe to use from several threads. */
@OptIn(ExperimentalAtomicApi::class)
internal class SchemaTracker {
    private val newest = AtomicReference(DatabaseSchema.EMPTY)

    val current: DatabaseSchema get() = newest.load()

    /** Call it only while the caller owns [connection]: a connection cannot be shared by threads. */
    fun refresh(connection: SQLiteConnection) {
        if (connection.schemaVersion() != current.version) newest.store(connection.readSchema())
    }
}
