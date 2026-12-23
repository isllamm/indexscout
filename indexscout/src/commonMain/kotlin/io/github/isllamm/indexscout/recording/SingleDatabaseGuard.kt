package io.github.isllamm.indexscout.recording

import kotlin.concurrent.atomics.AtomicReference
import kotlin.concurrent.atomics.ExperimentalAtomicApi

/** Keeps one scout on one database, so a query is never checked against the wrong schema. */
@OptIn(ExperimentalAtomicApi::class)
internal class SingleDatabaseGuard {
    private val watchedFile = AtomicReference<String?>(null)

    fun requireSameDatabase(fileName: String) {
        val watched = if (watchedFile.compareAndSet(null, fileName)) fileName else watchedFile.load()
        require(watched == fileName) {
            "This IndexScout already watches \"$watched\". Create one IndexScout per database."
        }
    }
}
