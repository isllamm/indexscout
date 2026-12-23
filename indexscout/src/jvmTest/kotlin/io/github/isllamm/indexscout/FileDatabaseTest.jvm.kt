package io.github.isllamm.indexscout

import androidx.room3.Room
import androidx.sqlite.SQLiteDriver
import java.nio.file.Files

actual suspend fun withShopFile(driver: SQLiteDriver, block: suspend (ShopDao) -> Unit) {
    val folder = Files.createTempDirectory("indexscout").toFile()
    val db = Room.databaseBuilder<ShopDatabase>(folder.resolve("shop.db").path).setDriver(driver).build()
    try {
        block(db.shop())
    } finally {
        db.close()
        folder.deleteRecursively()
    }
}
