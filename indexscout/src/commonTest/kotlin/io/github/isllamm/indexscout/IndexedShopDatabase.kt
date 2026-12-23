package io.github.isllamm.indexscout

import androidx.room3.ConstructedBy
import androidx.room3.Dao
import androidx.room3.Database
import androidx.room3.Entity
import androidx.room3.Index
import androidx.room3.PrimaryKey
import androidx.room3.Query
import androidx.room3.RoomDatabase
import androidx.room3.RoomDatabaseConstructor

@Entity(tableName = "orders", indices = [Index("customerId")])
data class IndexedOrder(@PrimaryKey val id: Long, val customerId: Long, val status: String, val total: Double)

@Dao
interface IndexedShopDao {
    @Query("SELECT * FROM orders WHERE customerId = :customerId")
    suspend fun ordersOf(customerId: Long): List<IndexedOrder>
}

@Database(entities = [IndexedOrder::class], version = 1, exportSchema = false)
@ConstructedBy(IndexedShopDatabaseConstructor::class)
abstract class IndexedShopDatabase : RoomDatabase() {
    abstract fun shop(): IndexedShopDao
}

@Suppress("KotlinNoActualForExpect")
expect object IndexedShopDatabaseConstructor : RoomDatabaseConstructor<IndexedShopDatabase> {
    override fun initialize(): IndexedShopDatabase
}
