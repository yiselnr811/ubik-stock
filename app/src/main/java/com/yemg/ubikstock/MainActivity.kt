package com.yemg.ubikstock

import androidx.compose.runtime.LaunchedEffect

import androidx.compose.foundation.layout.heightIn

import androidx.compose.foundation.verticalScroll

import androidx.compose.foundation.rememberScrollState

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date

class MainActivity : ComponentActivity() {
    private var busy = false
    private fun launchTask(block: suspend () -> Unit) {
        if (busy) return
        busy = true
        lifecycleScope.launch {
            try { block() } catch (e: Exception) {
                Toast.makeText(this@MainActivity, e.message ?: "Error", Toast.LENGTH_LONG).show()
            } finally { busy = false }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val db = Db.get(this)
        val productFlow = db.dao().products()
        val saleFlow = db.dao().sales()
        setContent {
            MaterialTheme(colorScheme = lightColorScheme(primary = Color(0xFF102A43),
                secondaryContainer = Color(0xFF14B8A6), background = Color(0xFFF8FAFC))) {
                val products by productFlow.collectAsState(emptyList())
                val sales by saleFlow.collectAsState(emptyList())
                var tab by remember { mutableStateOf(0) }
                var query by remember { mutableStateOf("") }
                var cart by remember { mutableStateOf(mapOf<Long, Int>()) }
                var editing by remember { mutableStateOf<Product?>(null) }
                var deleting by remember { mutableStateOf<Product?>(null) }
                var cancelling by remember { mutableStateOf<Sale?>(null) }
                var selectedSale by remember { mutableStateOf<Sale?>(null) }
                var selectedSaleLines by remember { mutableStateOf<List<Line>>(emptyList()) }
                val context = LocalContext.current
                LaunchedEffect(selectedSale?.id) {
                    selectedSaleLines = selectedSale?.let { db.dao().lines(it.id) } ?: emptyList()
                }
                Scaffold(bottomBar = {
                    NavigationBar {
                        listOf("📦" to "Inventario", "🛒" to "Venta", "📊" to "Reportes", "⚙️" to "Más").forEachIndexed { i, (icon, label) ->
                            NavigationBarItem(selected = tab == i, onClick = { tab = i }, icon = { Text(icon) }, label = { Text(label) })
                        }
                    }
                }) { pad ->
                    Column(Modifier.padding(pad).padding(12.dp)) {
                        if (tab < 2) OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), label = { Text("Buscar") })
                        if (tab == 0) Button({ editing = Product(name = "", cost = 0, price = 0, stock = 0) }) { Text("Nuevo producto") }
                        if (tab == 1) {
                            val total = products.sumOf { it.price * (cart[it.id] ?: 0) }
                            Text("Total: ${money(total)}", style = MaterialTheme.typography.headlineSmall)
                            Row {
                                listOf("Efectivo", "Transferencia").forEach { method ->
                                    Button({ launchTask { db.sell(cart, method); cart = emptyMap() } }, Modifier.padding(end = 8.dp),
                                        enabled = cart.isNotEmpty()) { Text(method) }
                                }
                                TextButton({ cart = emptyMap() }) { Text("Vaciar") }
                            }
                        }
                        if (tab == 2) {
                            Text("Compartir PDF de ventas:")
                            Row {
                                listOf(1 to "Hoy", 7 to "7 días", 15 to "Quinc.", 30 to "Mes").forEach { (d, label) ->
                                    TextButton({ launchTask { shareReport(context, "Ventas: $label", db.dao().linesSince(periodStart(d))) } }) { Text(label) }
                                }
                            }
                        }
                        if (tab == 3) More(db, products, sales) { task -> launchTask { task() } }
                        else LazyColumn {
                            if (tab < 2) items(products.filter { it.name.contains(query, true) }, key = { it.id }) { p ->
                                Card(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                                    Column(Modifier.clickable {
                                        if (tab == 0) editing = p
                                        else if ((cart[p.id] ?: 0) < p.stock) cart = cart + (p.id to (cart[p.id] ?: 0) + 1)
                                    }.fillMaxWidth().padding(14.dp)) {
                                        Text(p.name, style = MaterialTheme.typography.titleMedium)
                                        Text("${money(p.price)} · ${if (p.stock == 0) "Agotado" else "${p.stock} unidades"}")
                                        if (tab == 0) TextButton({ deleting = p }) { Text("Eliminar") }
                                        else cart[p.id]?.let { Text("En carrito: $it") }
                                    }
                                }
                            } else items(sales, key = { it.id }) { s ->
                                Card(
                                    Modifier.fillMaxWidth()
                                        .padding(vertical = 4.dp)
                                        .clickable { selectedSale = s }
                                ) {
                                    Column(Modifier.padding(14.dp)) {
                                        Text("Pedido ${s.id.take(8)} · ${money(s.total)}",
                                            style = MaterialTheme.typography.titleMedium)
                                        Text("${DateFormat.getDateTimeInstance().format(Date(s.date))} · ${s.payment}")
                                        Text("Toca para consultar los artículos")
                                        if (s.cancelled) {
                                            Text("CANCELADA", color = Color(0xFFF97316))
                                        } else {
                                            TextButton({ cancelling = s }) {
                                                Text("Cancelar venta")
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                editing?.let { p -> ProductDialog(p, { editing = null }) { launchTask { db.dao().save(it); editing = null } } }
                deleting?.let { p -> Confirm("¿Eliminar ${p.name}?", { deleting = null }) { launchTask { db.dao().delete(p); cart = cart - p.id; deleting = null } } }
                cancelling?.let { s ->
                    Confirm("¿Cancelar la venta y reponer inventario?", { cancelling = null }) {
                        launchTask { db.cancel(s.id); cancelling = null }
                    }
                }

                selectedSale?.let { sale ->
                    val cost = selectedSaleLines.sumOf { it.cost * it.qty }
                    val gross = selectedSaleLines.sumOf { (it.price - it.cost) * it.qty }

                    AlertDialog(
                        onDismissRequest = { selectedSale = null },
                        title = { Text("Detalle del pedido ${sale.id.take(8)}") },
                        text = {
                            Column(
                                Modifier.heightIn(max = 420.dp)
                                    .verticalScroll(rememberScrollState())
                            ) {
                                Text(DateFormat.getDateTimeInstance().format(Date(sale.date)))
                                Text("Pago: ${sale.payment}")
                                Text(if (sale.cancelled) "Estado: CANCELADA" else "Estado: COMPLETADA")

                                Spacer(Modifier.height(12.dp))
                                Text("ARTÍCULOS", style = MaterialTheme.typography.titleMedium)

                                if (selectedSaleLines.isEmpty()) {
                                    Text("No hay artículos registrados en este pedido.")
                                } else {
                                    selectedSaleLines.forEach { line ->
                                        Column(Modifier.padding(vertical = 6.dp)) {
                                            Text(line.name, style = MaterialTheme.typography.titleSmall)
                                            Text("${line.qty} × ${money(line.price)} = ${money(line.price * line.qty)}")
                                        }
                                    }
                                }

                                Spacer(Modifier.height(12.dp))
                                Text("Total de la venta: ${money(sale.total)}")
                                Text("Costo de mercancía: ${money(cost)}")
                                Text("Ganancia bruta: ${money(gross)}")
                            }
                        },
                        confirmButton = {
                            TextButton({ selectedSale = null }) { Text("Cerrar pedido") }
                        }
                    )
                }
            }
        }
    }
}

@Composable fun Confirm(text: String, close: () -> Unit, ok: () -> Unit) = AlertDialog(
    onDismissRequest = close, text = { Text(text) },
    confirmButton = { TextButton(ok) { Text("Confirmar") } },
    dismissButton = { TextButton(close) { Text("Volver") } })

@Composable fun ProductDialog(p: Product, close: () -> Unit, save: (Product) -> Unit) {
    var name by remember { mutableStateOf(p.name) }
    var cost by remember { mutableStateOf(money(p.cost).removeSuffix(" CUP")) }
    var price by remember { mutableStateOf(money(p.price).removeSuffix(" CUP")) }
    var stock by remember { mutableStateOf(p.stock.toString()) }
    val c = cents(cost); val v = cents(price); val q = stock.toIntOrNull()
    AlertDialog(onDismissRequest = close,
        text = {
            Column {
                OutlinedTextField(name, { name = it }, label = { Text("Nombre") })
                OutlinedTextField(cost, { cost = it }, label = { Text("Costo") })
                OutlinedTextField(price, { price = it }, label = { Text("Precio de venta") })
                OutlinedTextField(stock, { stock = it }, label = { Text("Existencia") })
            }
        },
        confirmButton = {
            TextButton({ save(p.copy(name = name.trim(), cost = c!!, price = v!!, stock = q!!)) },
                enabled = name.isNotBlank() && c != null && v != null && q != null && q >= 0) { Text("Guardar") }
        },
        dismissButton = { TextButton(close) { Text("Volver") } })
}
