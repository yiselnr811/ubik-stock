package com.yemg.ubikstock

import android.content.Context
import android.content.Intent
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import androidx.core.content.FileProvider
import java.io.File
import java.util.Date

fun shareReport(c: Context, title: String, lines: List<Line>) {
    val rows = lines.groupBy { it.productId }.values.map { g ->
        "${g[0].name.take(28)}: ${g.sumOf { it.qty }} u. | ${money(g.sumOf { it.price * it.qty })}"
    }
    val all = listOf("UBIK STOCK by YEMG", title, "Generado: ${Date()}", "") + rows + listOf("",
        "Total vendido: ${money(lines.sumOf { it.price * it.qty })}",
        "Costo de mercancía: ${money(lines.sumOf { it.cost * it.qty })}",
        "Ganancia bruta: ${money(lines.sumOf { (it.price - it.cost) * it.qty })}")
    val doc = PdfDocument()
    val paint = Paint().apply { textSize = 12f }
    all.chunked(40).forEachIndexed { n, chunk ->
        val page = doc.startPage(PdfDocument.PageInfo.Builder(595, 842, n + 1).create())
        chunk.forEachIndexed { i, t -> page.canvas.drawText(t, 40f, 50f + i * 18, paint) }
        page.canvas.drawText("Página ${n + 1}", 500f, 815f, paint)
        doc.finishPage(page)
    }
    val file = File(c.cacheDir, "reporte.pdf")
    file.outputStream().use { doc.writeTo(it) }
    doc.close()
    val uri = FileProvider.getUriForFile(c, "${c.packageName}.files", file)
    val send = Intent(Intent.ACTION_SEND).setType("application/pdf")
        .putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    c.startActivity(Intent.createChooser(send, "Compartir PDF"))
}
