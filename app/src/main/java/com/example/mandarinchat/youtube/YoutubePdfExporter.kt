package com.example.mandarinchat.youtube

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import com.example.mandarinchat.data.YoutubePracticeDeck
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Genera un PDF con las palabras marcadas de un repaso de YouTube.
 * Página A4 (595 x 842 pt), tabla con: nº, chino, pinyin, significado y nivel HSK.
 */
object YoutubePdfExporter {

    private const val PAGE_W = 595
    private const val PAGE_H = 842
    private const val MARGIN = 40f
    private const val CONTENT_W = PAGE_W - 2 * MARGIN

    // Columnas de la tabla (suman CONTENT_W)
    private const val NUM_X = 0f
    private const val NUM_W = 28f
    private const val HANZI_X = 30f
    private const val HANZI_W = 90f
    private const val PINYIN_X = 125f
    private const val PINYIN_W = 110f
    private const val MEANING_X = 240f
    private const val MEANING_W = 200f
    private const val LEVEL_X = 445f
    private const val LEVEL_W = 70f

    fun export(context: Context, deck: YoutubePracticeDeck): File {
        val selected = deck.items.filter { !it.excluded }
        val dateFormat = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault())

        val titlePaint = textPaint(16f, bold = true)
        val metaPaint = textPaint(10f, color = Color.DKGRAY)
        val headerPaint = textPaint(10f, bold = true, color = Color.DKGRAY)
        val hanziPaint = textPaint(18f, bold = true)
        val pinyinPaint = textPaint(11f, color = Color.rgb(25, 90, 160))
        val meaningPaint = textPaint(11f)
        val levelPaint = textPaint(10f, color = Color.DKGRAY)
        val linePaint = Paint().apply { color = Color.LTGRAY; strokeWidth = 0.5f }

        val pdf = PdfDocument()
        var pageNumber = 1
        var page = pdf.startPage(PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, pageNumber).create())
        var canvas = page.canvas
        var y = MARGIN

        fun drawTableHeader() {
            canvas.drawText("Nº", MARGIN + NUM_X, y + 10f, headerPaint)
            canvas.drawText("Chino", MARGIN + HANZI_X, y + 10f, headerPaint)
            canvas.drawText("Pinyin", MARGIN + PINYIN_X, y + 10f, headerPaint)
            canvas.drawText("Significado", MARGIN + MEANING_X, y + 10f, headerPaint)
            canvas.drawText("Nivel", MARGIN + LEVEL_X, y + 10f, headerPaint)
            y += 16f
            canvas.drawLine(MARGIN, y, MARGIN + CONTENT_W, y, linePaint)
            y += 4f
        }

        fun newPage() {
            pdf.finishPage(page)
            pageNumber++
            page = pdf.startPage(PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, pageNumber).create())
            canvas = page.canvas
            y = MARGIN
            drawTableHeader()
        }

        // Cabecera del documento (solo en la primera página)
        val title = layoutFor(deck.title, titlePaint, CONTENT_W.toInt())
        canvas.save()
        canvas.translate(MARGIN, y)
        title.draw(canvas)
        canvas.restore()
        y += title.height + 6f

        val meta = listOf(
            "Video: ${deck.videoUrl}",
            "Pista: ${deck.trackLabel}" + if (deck.hasPinyin) " (con pinyin)" else "",
            "Palabras exportadas: ${selected.size} de ${deck.items.size}",
            "Generado: ${dateFormat.format(Date())}"
        )
        meta.forEach { line ->
            canvas.drawText(line, MARGIN, y + 10f, metaPaint)
            y += 14f
        }
        y += 10f
        drawTableHeader()

        selected.forEachIndexed { index, item ->
            val hanziLayout = layoutFor(item.chinese, hanziPaint, HANZI_W.toInt())
            val pinyinLayout = layoutFor(item.pinyin, pinyinPaint, PINYIN_W.toInt())
            val meaningLayout = layoutFor(
                item.meaning.ifBlank { "(sin traducción)" }, meaningPaint, MEANING_W.toInt()
            )
            val rowH = maxOf(hanziLayout.height, pinyinLayout.height, meaningLayout.height).toFloat() + 8f

            if (y + rowH > PAGE_H - MARGIN) newPage()

            canvas.drawText("${index + 1}", MARGIN + NUM_X, y + 14f, metaPaint)
            drawLayout(canvas, hanziLayout, MARGIN + HANZI_X, y)
            drawLayout(canvas, pinyinLayout, MARGIN + PINYIN_X, y + 2f)
            drawLayout(canvas, meaningLayout, MARGIN + MEANING_X, y + 2f)
            canvas.drawText(item.hskLevel?.let { "HSK $it" } ?: "Fuera HSK", MARGIN + LEVEL_X, y + 14f, levelPaint)

            y += rowH
            canvas.drawLine(MARGIN, y, MARGIN + CONTENT_W, y, linePaint)
        }

        pdf.finishPage(page)

        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val file = File(dir, "repaso_${deck.videoId}.pdf")
        FileOutputStream(file).use { pdf.writeTo(it) }
        pdf.close()
        return file
    }

    private fun drawLayout(c: Canvas, layout: StaticLayout, x: Float, y: Float) {
        c.save()
        c.translate(x, y)
        layout.draw(c)
        c.restore()
    }

    private fun layoutFor(text: String, paint: TextPaint, width: Int): StaticLayout =
        StaticLayout.Builder.obtain(text, 0, text.length, paint, width)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setIncludePad(false)
            .build()

    private fun textPaint(size: Float, bold: Boolean = false, color: Int = Color.BLACK): TextPaint =
        TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = size
            this.color = color
            isFakeBoldText = bold
        }
}
