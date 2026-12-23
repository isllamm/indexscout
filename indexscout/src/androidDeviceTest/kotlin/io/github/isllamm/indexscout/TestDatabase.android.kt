package io.github.isllamm.indexscout

import androidx.room3.Room
import androidx.room3.RoomDatabase
import androidx.test.platform.app.InstrumentationRegistry
import java.util.UUID

actual inline fun <reified T : RoomDatabase> inMemoryDatabase(): RoomDatabase.Builder<T> =
    Room.inMemoryDatabaseBuilder<T>()

actual inline fun <reified T : RoomDatabase> fileDatabase(path: String): RoomDatabase.Builder<T> =
    Room.databaseBuilder<T>(path)

actual suspend fun withTempFolder(block: suspend (path: String) -> Unit) {
    val cache = InstrumentationRegistry.getInstrumentation().targetContext.cacheDir
    val folder = cache.resolve(UUID.randomUUID().toString())
    folder.mkdirs()
    try {
        block(folder.path)
    } finally {
        folder.deleteRecursively()
    }
}
