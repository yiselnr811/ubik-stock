package com.yemg.ubikstock

import android.content.Context
import androidx.room.*
import kotlinx.coroutines.flow.Flow

// Importes en centavos (Long) para evitar errores de redondeo.
@Entity data class Product(@PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String, val cost: Long, val price: Long, val stock: Int)
@Entity data class Sale(@PrimaryKey val id: String, val date: Long, val total: Long,
    val payment: String, val cancelled: Boolean = false)
@Entity data class Line(@PrimaryKey(autoGenerate = true) val id: Long = 0, val saleId: String,
    val productId: Long, val name: String, val qty: Int, val price: Long, val cost: Long)

@Entity data class Expense(@PrimaryKey(autoGenerate = true) val id: Long = 0,
    val date: Long, val concept: String, val amount: Long)

@Dao interface StoreDao {
    @Query("SELECT * FROM Expense ORDER BY date DESC") fun expenses(): Flow<List<Expense>>
    @Insert suspend fun insert(e: Expense)
    @Delete suspend fun delete(e: Expense)
    @Query("SELECT * FROM Product") suspend fun allProducts(): List<Product>
    @Query("SELECT * FROM Sale") suspend fun allSales(): List<Sale>
    @Query("SELECT * FROM Line") suspend fun allLines(): List<Line>
    @Query("SELECT * FROM Expense") suspend fun allExpenses(): List<Expense>
    @Insert suspend fun insertProducts(p: List<Product>)
    @Query("SELECT * FROM Product ORDER BY name") fun products(): Flow<List<Product>>
    @Query("SELECT * FROM Sale ORDER BY date DESC") fun sales(): Flow<List<Sale>>
    @Upsert suspend fun save(p: Product)
    @Delete suspend fun delete(p: Product)
    @Query("SELECT * FROM Product WHERE id = :id") suspend fun product(id: Long): Product?
    @Query("UPDATE Product SET stock = stock - :q WHERE id = :id AND stock >= :q") suspend fun take(id: Long, q: Int): Int
    @Query("UPDATE Product SET stock = stock + :q WHERE id = :id") suspend fun giveBack(id: Long, q: Int)
    @Insert suspend fun insert(s: Sale)
    @Insert suspend fun insert(l: List<Line>)
    @Query("SELECT * FROM Line WHERE saleId = :id") suspend fun lines(id: String): List<Line>
    @Query("SELECT Line.* FROM Line JOIN Sale ON Sale.id = Line.saleId WHERE Sale.date >= :from AND Sale.cancelled = 0")
    suspend fun linesSince(from: Long): List<Line>
    @Query("UPDATE Sale SET cancelled = 1 WHERE id = :id AND cancelled = 0") suspend fun markCancelled(id: String): Int
}

@Database(entities = [Product::class, Sale::class, Line::class, Expense::class], version = 2, exportSchema = false)
abstract class Db : RoomDatabase() {
    abstract fun dao(): StoreDao

    suspend fun sell(cart: Map<Long, Int>, payment: String) = withTransaction {
        require(cart.isNotEmpty()) { "Carrito vacío" }
        val saleId = java.util.UUID.randomUUID().toString()
        val lines = cart.map { (id, q) ->
            val p = requireNotNull(dao().product(id)) { "Producto eliminado" }
            require(q > 0 && dao().take(id, q) == 1) { "Existencia insuficiente: ${p.name}" }
            Line(saleId = saleId, productId = id, name = p.name, qty = q, price = p.price, cost = p.cost)
        }
        dao().insert(Sale(saleId, System.currentTimeMillis(), lines.sumOf { it.price * it.qty }, payment))
        dao().insert(lines)
    }

    suspend fun cancel(id: String) = withTransaction {
        if (dao().markCancelled(id) == 1) dao().lines(id).forEach { dao().giveBack(it.productId, it.qty) }
    }

    companion object {
        private val migration = object : androidx.room.migration.Migration(1, 2) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) = db.execSQL(
                "CREATE TABLE IF NOT EXISTS `Expense` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `date` INTEGER NOT NULL, `concept` TEXT NOT NULL, `amount` INTEGER NOT NULL)")
        }
        @Volatile private var instance: Db? = null
        fun get(c: Context) = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(c.applicationContext, Db::class.java, "ubik.db").addMigrations(migration).build().also { instance = it }
        }
    }
}
