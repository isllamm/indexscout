package io.github.isllamm.indexscout

import androidx.room3.Room
import androidx.room3.RoomDatabase
import kotlinx.cinterop.ExperimentalForeignApi
import platform.Foundation.NSFileManager
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.NSUUID

actual inline fun <reified T : RoomDatabase> inMemoryDatabase(): RoomDatabase.Builder<T> =
    Room.inMemoryDatabaseBuilder<T>()

actual inline fun <reified T : RoomDatabase> fileDatabase(path: String): RoomDatabase.Builder<T> =
    Room.databaseBuilder<T>(path)

@OptIn(ExperimentalForeignApi::class)
actual suspend fun withTempFolder(block: suspend (path: String) -> Unit) {
    val files = NSFileManager.defaultManager
    val folder = NSTemporaryDirectory() + NSUUID().UUIDString
    files.createDirectoryAtPath(folder, withIntermediateDirectories = true, attributes = null, error = null)
    try {
        block(folder)
    } finally {
        files.removeItemAtPath(folder, error = null)
    }
}
