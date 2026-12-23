package io.github.isllamm.indexscout

import androidx.room3.RoomDatabase
import androidx.sqlite.SQLiteDriver

/** Room has its builders on each platform, but not in common code. */
expect inline fun <reified T : RoomDatabase> inMemoryDatabase(): RoomDatabase.Builder<T>

expect inline fun <reified T : RoomDatabase> fileDatabase(path: String): RoomDatabase.Builder<T>

/** Gives [block] the path of a new folder, and deletes the folder afterwards. */
expect suspend fun withTempFolder(block: suspend (path: String) -> Unit)

/** Opens the database on [driver] and closes it after [block]. */
suspend fun <D : RoomDatabase, T> RoomDatabase.Builder<D>.use(driver: SQLiteDriver, block: suspend (D) -> T): T {
    val db = setDriver(driver).build()
    return try {
        block(db)
    } finally {
        db.close()
    }
}
