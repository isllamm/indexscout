package io.github.isllamm.indexscout

import androidx.room3.Room
import androidx.sqlite.SQLiteDriver
import kotlinx.cinterop.ExperimentalForeignApi
import platform.Foundation.NSFileManager
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.NSUUID

@OptIn(ExperimentalForeignApi::class)
actual suspend fun withShopFile(driver: SQLiteDriver, block: suspend (ShopDao) -> Unit) {
    val files = NSFileManager.defaultManager
    val folder = NSTemporaryDirectory() + NSUUID().UUIDString
    files.createDirectoryAtPath(folder, withIntermediateDirectories = true, attributes = null, error = null)
    val db = Room.databaseBuilder<ShopDatabase>("$folder/shop.db").setDriver(driver).build()
    try {
        block(db.shop())
    } finally {
        db.close()
        files.removeItemAtPath(folder, error = null)
    }
}
