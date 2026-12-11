package com.yemg.ubikstock

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

@Composable fun More(db: Db, products: List<Product>, sales: List<Sale>, task: (suspend () -> Unit) -> Unit) {
    val context = LocalContext.current
    val flow = remember { db.dao().expenses() }
    val expenses by flow.collectAsState(emptyList())
    var gross by remember { mutableStateOf(0L) }
    LaunchedEffect(sales) { gross = db.dao().linesSince(periodStart(30)).sumOf { (it.price - it.cost) * it.qty } }
    var concept by remember { mutableStateOf("") }
    var amount by remember { mutableStateOf("") }
    var restoring by remember { mutableStateOf<Uri?>(null) }
    var deleting by remember { mutableStateOf<Expense?>(null) }

    fun done() = Toast.makeText(context, "Listo", Toast.LENGTH_SHORT).show()
    fun write(uri: Uri, text: String) {
        requireNotNull(context.contentResolver.openOutputStream(uri, "wt")) { "No se pudo escribir" }
            .bufferedWriter().use { it.write(text) }
        done()
    }
    val backup = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) task { write(uri, db.export()) }
    }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { restoring = it }
    val csv = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) task {
            val rows = products.map { p ->
                val safe = if (p.name.firstOrNull() in listOf('=', '+', '-', '@')) "'" + p.name else p.name
                "\"${safe.replace("\"", "\"\"")}\",${money(p.cost).removeSuffix(" CUP")},${money(p.price).removeSuffix(" CUP")},${p.stock}"
            }
            write(uri, (listOf("nombre,costo,precio,existencia") + rows).joinToString("\n"))
        }
    }

    Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Resumen", style = MaterialTheme.typography.titleLarge)
        listOf(1 to "Hoy", 7 to "7 días", 15 to "Quincena", 30 to "Mes").forEach { (d, label) ->
            val from = periodStart(d)
            Text("Ventas $label: ${money(sales.filter { !it.cancelled && it.date >= from }.sumOf { it.total })}")
        }
        val spent = expenses.filter { it.date >= periodStart(30) }.sumOf { it.amount }
        Text("Mes: ganancia bruta ${money(gross)} · gastos ${money(spent)} · neto ${money(gross - spent)}")
        Text("Agotados: ${products.count { it.stock == 0 }} · Stock bajo (1 a 5): ${products.count { it.stock in 1..5 }}")

        Text("Gastos", style = MaterialTheme.typography.titleLarge)
        OutlinedTextField(concept, { concept = it }, label = { Text("Concepto") })
        OutlinedTextField(amount, { amount = it }, label = { Text("Importe") })
        val value = cents(amount)
        Button({ task {
            db.dao().insert(Expense(date = System.currentTimeMillis(), concept = concept.trim(), amount = value!!))
            concept = ""; amount = ""
        } }, enabled = concept.isNotBlank() && value != null && value > 0) { Text("Registrar gasto") }
        expenses.take(10).forEach { e -> TextButton({ deleting = e }) { Text("${e.concept}: ${money(e.amount)} ✕") } }

        Text("Herramientas", style = MaterialTheme.typography.titleLarge)
        Button({
            val text = "CATÁLOGO UBIK STOCK\n\n" + products.filter { it.stock > 0 }.joinToString("\n\n") {
                "${it.name}\nPrecio: ${money(it.price)}\nExistencia: ${it.stock} unidades"
            }
            context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain")
                .putExtra(Intent.EXTRA_TEXT, text), "Compartir catálogo"))
        }) { Text("Compartir catálogo") }
        Button({ csv.launch("inventario.csv") }) { Text("Exportar CSV") }
        Button({ backup.launch("ubik-respaldo.json") }) { Text("Guardar respaldo") }
        OutlinedButton({ open.launch(arrayOf("*/*")) }) { Text("Restaurar respaldo") }
    }

    restoring?.let { uri ->
        Confirm("Se reemplazarán TODOS los datos. ¿Continuar?", { restoring = null }) {
            restoring = null
            task {
                db.restore(requireNotNull(context.contentResolver.openInputStream(uri)).bufferedReader().use { it.readText() })
                done()
            }
        }
    }
    deleting?.let { e -> Confirm("¿Eliminar el gasto ${e.concept}?", { deleting = null }) { task { db.dao().delete(e); deleting = null } } }
}
