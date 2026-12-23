package io.github.isllamm.indexscout

import androidx.room3.ConstructedBy
import androidx.room3.Dao
import androidx.room3.Database
import androidx.room3.Entity
import androidx.room3.Insert
import androidx.room3.PrimaryKey
import androidx.room3.Query
import androidx.room3.Room
import androidx.room3.RoomDatabase
import androidx.room3.RoomDatabaseConstructor
import androidx.sqlite.SQLiteDriver
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "customer")
data class Customer(@PrimaryKey val id: Long, val name: String)

/** No index on [customerId], on purpose: this is the problem the library should find. */
@Entity(tableName = "orders")
data class Order(@PrimaryKey val id: Long, val customerId: Long, val status: String, val total: Double)

@Dao
interface ShopDao {
    @Insert
    suspend fun insertCustomers(customers: List<Customer>)

    @Insert
    suspend fun insertOrders(orders: List<Order>)

    @Query("SELECT * FROM customer LIMIT :limit")
    suspend fun customers(limit: Int): List<Customer>

    @Query("SELECT * FROM orders WHERE customerId = :customerId")
    suspend fun ordersOf(customerId: Long): List<Order>

    @Query("SELECT * FROM orders WHERE customerId IN (:customerIds)")
    suspend fun ordersOfAny(customerIds: List<Long>): List<Order>

    @Query("SELECT * FROM orders WHERE customerId = :customerId")
    fun watchOrdersOf(customerId: Long): Flow<List<Order>>

    @Query("UPDATE orders SET status = :status WHERE customerId = :customerId")
    suspend fun setStatus(customerId: Long, status: String): Int
}

@Database(entities = [Customer::class, Order::class], version = 1, exportSchema = false)
@ConstructedBy(ShopDatabaseConstructor::class)
abstract class ShopDatabase : RoomDatabase() {
    abstract fun shop(): ShopDao
}

// Room generates the actual object for each platform.
@Suppress("KotlinNoActualForExpect")
expect object ShopDatabaseConstructor : RoomDatabaseConstructor<ShopDatabase> {
    override fun initialize(): ShopDatabase
}

/** Opens a new in-memory shop database on [driver] and closes it after [block]. */
suspend fun <T> withShop(driver: SQLiteDriver, block: suspend (ShopDao) -> T): T {
    val db = Room.inMemoryDatabaseBuilder<ShopDatabase>().setDriver(driver).build()
    return try {
        block(db.shop())
    } finally {
        db.close()
    }
}
