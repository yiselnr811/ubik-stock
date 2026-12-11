package com.yemg.ubikstock

import androidx.room.withTransaction
import org.json.JSONArray
import org.json.JSONObject

private fun <T> List<T>.json(f: (T) -> List<Any>) = JSONArray(map { JSONArray(f(it)) })
private fun <T> JSONObject.list(key: String, f: (JSONArray) -> T): List<T> =
    getJSONArray(key).let { a -> List(a.length()) { f(a.getJSONArray(it)) } }

suspend fun Db.export(): String = withTransaction {
    JSONObject().put("version", 1)
        .put("products", dao().allProducts().json { listOf(it.id, it.name, it.cost, it.price, it.stock) })
        .put("sales", dao().allSales().json { listOf(it.id, it.date, it.total, it.payment, it.cancelled) })
        .put("lines", dao().allLines().json { listOf(it.id, it.saleId, it.productId, it.name, it.qty, it.price, it.cost) })
        .put("expenses", dao().allExpenses().json { listOf(it.id, it.date, it.concept, it.amount) })
        .toString()
}

/** Reemplaza todos los datos. Si el archivo no es válido, no cambia nada. */
suspend fun Db.restore(text: String) {
    val o = JSONObject(text)
    require(o.getInt("version") == 1) { "Respaldo no compatible" }
    val products = o.list("products") { Product(it.getLong(0), it.getString(1), it.getLong(2), it.getLong(3), it.getInt(4)) }
    val sales = o.list("sales") { Sale(it.getString(0), it.getLong(1), it.getLong(2), it.getString(3), it.getBoolean(4)) }
    val lines = o.list("lines") { Line(it.getLong(0), it.getString(1), it.getLong(2), it.getString(3), it.getInt(4), it.getLong(5), it.getLong(6)) }
    val expenses = o.list("expenses") { Expense(it.getLong(0), it.getLong(1), it.getString(2), it.getLong(3)) }
    withTransaction {
        listOf("Line", "Sale", "Product", "Expense").forEach { openHelper.writableDatabase.execSQL("DELETE FROM $it") }
        dao().insertProducts(products)
        sales.forEach { dao().insert(it) }
        dao().insert(lines)
        expenses.forEach { dao().insert(it) }
    }
}
