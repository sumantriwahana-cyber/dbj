package com.example.ui.receipt

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.CancellationSignal
import android.os.Environment
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.example.R
import com.example.data.local.AppSettingsEntity
import com.example.data.local.OrderWithDetails
import com.example.data.repository.SyncConflictResolver
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import java.text.NumberFormat
import java.util.Locale

object ReceiptGenerator {

    private const val PAGE_WIDTH = 595
    private const val BITMAP_WIDTH = 840
    private val idLocale = Locale("in", "ID")

    fun formatRupiah(amount: Long): String {
        val fmt = NumberFormat.getNumberInstance(idLocale)
        return "Rp${fmt.format(amount)}"
    }

    fun buildPdfFileName(orderNumber: String): String {
        val safe = orderNumber.replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
        return "Struk_$safe.pdf"
    }

    fun buildJpgFileName(orderNumber: String): String {
        val safe = orderNumber.replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
        return "Struk_$safe.jpg"
    }

    fun printReceipt(
        context: Context,
        order: OrderWithDetails,
        settings: AppSettingsEntity
    ) {
        val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager
            ?: throw IllegalStateException("Layanan cetak perangkat tidak tersedia.")
        val jobName = "Struk_${order.order.orderNumber}"
        val adapter = ReceiptPrintDocumentAdapter(
            context = context.applicationContext,
            order = order,
            settings = settings
        )
        printManager.print(jobName, adapter, PrintAttributes.Builder().build())
    }

    fun exportPdfToCache(
        context: Context,
        order: OrderWithDetails,
        settings: AppSettingsEntity
    ): File {
        val dir = File(context.cacheDir, "receipts").apply { mkdirs() }
        val file = File(dir, buildPdfFileName(order.order.orderNumber))
        FileOutputStream(file).use { out ->
            writePdfToStream(context, order, settings, out)
        }
        return file
    }

    fun exportJpgToCache(
        context: Context,
        order: OrderWithDetails,
        settings: AppSettingsEntity
    ): File {
        val dir = File(context.cacheDir, "receipts").apply { mkdirs() }
        val file = File(dir, buildJpgFileName(order.order.orderNumber))
        val bitmap = renderReceiptBitmap(context, order, settings)
        try {
            FileOutputStream(file).use { out ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 95, out)
            }
        } finally {
            bitmap.recycle()
        }
        return file
    }

    fun savePdfToDownloadsQPlus(
        context: Context,
        order: OrderWithDetails,
        settings: AppSettingsEntity
    ): String {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            throw UnsupportedOperationException("Gunakan pemilih file untuk Android 9 ke bawah.")
        }
        val fileName = buildPdfFileName(order.order.orderNumber)
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, fileName)
            put(MediaStore.Downloads.MIME_TYPE, "application/pdf")
            put(
                MediaStore.Downloads.RELATIVE_PATH,
                "${Environment.DIRECTORY_DOWNLOADS}/DapurBumbuJawa"
            )
            put(MediaStore.Downloads.IS_PENDING, 1)
        }
        val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
            ?: throw IllegalStateException("Gagal membuat berkas PDF di folder Download.")
        try {
            resolver.openOutputStream(uri)?.use { out ->
                writePdfToStream(context, order, settings, out)
            } ?: throw IllegalStateException("Gagal membuka aliran penyimpanan PDF.")
            val completed = ContentValues().apply {
                put(MediaStore.Downloads.IS_PENDING, 0)
            }
            resolver.update(uri, completed, null, null)
            return "Download/DapurBumbuJawa/$fileName"
        } catch (t: Throwable) {
            resolver.delete(uri, null, null)
            throw t
        }
    }

    fun writePdfToUri(
        context: Context,
        uri: Uri,
        order: OrderWithDetails,
        settings: AppSettingsEntity
    ) {
        context.contentResolver.openOutputStream(uri)?.use { out ->
            writePdfToStream(context, order, settings, out)
        } ?: throw IllegalStateException("Tidak dapat menulis ke lokasi berkas yang dipilih.")
    }

    fun createShareIntent(
        context: Context,
        file: File,
        mimeType: String,
        order: OrderWithDetails
    ): Intent {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        val summary = buildString {
            append("Struk Pesanan Dapur Bumbu Jawa\n")
            append("No: ${order.order.orderNumber}\n")
            append("Pelanggan: ${order.order.customerNameSnapshot}\n")
            append("Total: ${formatRupiah(order.order.totalRupiah)}\n")
            append("Status: ${order.order.paymentStatus.label}")
        }
        return Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "Struk ${order.order.orderNumber} - Dapur Bumbu Jawa")
            putExtra(Intent.EXTRA_TEXT, summary)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    fun writePdfToStream(
        context: Context,
        order: OrderWithDetails,
        settings: AppSettingsEntity,
        outputStream: OutputStream
    ) {
        val lines = buildReceiptLines(order, settings)
        val pageHeight = estimateHeight(lines, scale = 1f).coerceAtLeast(620)
        val pdf = PdfDocument()
        try {
            val pageInfo = PdfDocument.PageInfo.Builder(PAGE_WIDTH, pageHeight, 1).create()
            val page = pdf.startPage(pageInfo)
            drawReceipt(context, page.canvas, PAGE_WIDTH.toFloat(), order, settings, lines)
            pdf.finishPage(page)
            pdf.writeTo(outputStream)
        } finally {
            pdf.close()
        }
    }

    fun renderReceiptBitmap(
        context: Context,
        order: OrderWithDetails,
        settings: AppSettingsEntity
    ): Bitmap {
        val lines = buildReceiptLines(order, settings)
        val scale = BITMAP_WIDTH.toFloat() / PAGE_WIDTH.toFloat()
        val height = (estimateHeight(lines, scale = 1f) * scale).toInt().coerceAtLeast(880)
        val bitmap = Bitmap.createBitmap(BITMAP_WIDTH, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.WHITE)
        canvas.save()
        canvas.scale(scale, scale)
        drawReceipt(context, canvas, PAGE_WIDTH.toFloat(), order, settings, lines)
        canvas.restore()
        return bitmap
    }

    private data class ReceiptLines(
        val itemCount: Int,
        val hasNotes: Boolean,
        val hasDeliveryAddress: Boolean
    )

    private fun buildReceiptLines(order: OrderWithDetails, settings: AppSettingsEntity): ReceiptLines {
        return ReceiptLines(
            itemCount = order.items.size,
            hasNotes = order.order.notes.isNotBlank(),
            hasDeliveryAddress = order.order.deliveryAddress.isNotBlank()
        )
    }

    private fun estimateHeight(lines: ReceiptLines, scale: Float): Int {
        val base = 470 + (lines.itemCount * 42) +
            (if (lines.hasDeliveryAddress) 46 else 0) +
            (if (lines.hasNotes) 32 else 0)
        return (base * scale).toInt()
    }

    private fun drawReceipt(
        context: Context,
        canvas: Canvas,
        width: Float,
        details: OrderWithDetails,
        settings: AppSettingsEntity,
        lines: ReceiptLines
    ) {
        val order = details.order
        val margin = 36f
        val contentWidth = width - margin * 2f

        val maroon = Color.rgb(110, 13, 27)
        val gold = Color.rgb(184, 138, 28)
        val charcoal = Color.rgb(30, 25, 24)
        val muted = Color.rgb(106, 94, 92)
        val dividerColor = Color.rgb(225, 215, 208)
        val green = Color.rgb(27, 138, 75)

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = maroon
            textSize = 22f
            typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val subtitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = gold
            textSize = 12f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val metaCenterPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = muted
            textSize = 10.5f
            textAlign = Paint.Align.CENTER
        }
        val sectionPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = maroon
            textSize = 12.5f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = charcoal
            textSize = 12f
        }
        val boldBodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = charcoal
            textSize = 12f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val rightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = charcoal
            textSize = 12f
            textAlign = Paint.Align.RIGHT
        }
        val rightBoldPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = charcoal
            textSize = 13.5f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textAlign = Paint.Align.RIGHT
        }
        val mutedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = muted
            textSize = 10.5f
        }
        val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = dividerColor
            strokeWidth = 1.2f
        }

        canvas.drawColor(Color.WHITE)

        var y = 34f
        val logoBitmap = runCatching {
            BitmapFactory.decodeResource(context.resources, R.drawable.img_brand_logo)
        }.getOrNull()
        if (logoBitmap != null) {
            val logoSize = 58
            val left = ((width - logoSize) / 2f).toInt()
            val dest = Rect(left, y.toInt(), left + logoSize, y.toInt() + logoSize)
            canvas.drawBitmap(logoBitmap, null, dest, null)
            logoBitmap.recycle()
            y += logoSize + 18f
        }

        canvas.drawText(settings.restaurantName.uppercase(idLocale), width / 2f, y, titlePaint)
        y += 16f
        canvas.drawText(settings.tagline, width / 2f, y, subtitlePaint)
        y += 15f
        canvas.drawText(settings.address.take(68), width / 2f, y, metaCenterPaint)
        y += 14f
        canvas.drawText("WhatsApp: ${settings.whatsappNumber}", width / 2f, y, metaCenterPaint)
        y += 16f

        canvas.drawLine(margin, y, width - margin, y, linePaint)
        y += 22f

        canvas.drawText("STRUK / RESI PESANAN", margin, y, sectionPaint)
        canvas.drawText(order.orderNumber, width - margin, y, rightBoldPaint)
        y += 18f

        fun drawPair(label: String, value: String, valueColor: Int = charcoal) {
            bodyPaint.color = muted
            canvas.drawText(label, margin, y, bodyPaint)
            rightPaint.color = valueColor
            canvas.drawText(value.take(44), width - margin, y, rightPaint)
            y += 17f
        }

        drawPair("Tanggal Pesan", SyncConflictResolver.formatWibDateTime(order.orderCreatedAtEpochMs))
        drawPair("Jadwal Layanan", SyncConflictResolver.formatWibDateTime(order.scheduledDateTimeEpochMs))
        drawPair("Pelanggan", order.customerNameSnapshot)
        drawPair("No. WhatsApp", order.customerWhatsappSnapshot)
        drawPair("Jenis Layanan", order.orderType.label)
        if (lines.hasDeliveryAddress) {
            val addr = order.deliveryAddress.take(72)
            bodyPaint.color = muted
            canvas.drawText("Alamat:", margin, y, bodyPaint)
            bodyPaint.color = charcoal
            canvas.drawText(addr, margin + 58f, y, bodyPaint)
            y += 18f
        }

        y += 4f
        canvas.drawLine(margin, y, width - margin, y, linePaint)
        y += 20f

        canvas.drawText("RINCIAN PESANAN", margin, y, sectionPaint)
        y += 18f

        details.items.forEach { item ->
            val title = "${item.quantity}x ${item.menuNameSnapshot}".take(42)
            canvas.drawText(title, margin, y, boldBodyPaint)
            rightPaint.color = charcoal
            canvas.drawText(formatRupiah(item.subtotalRupiah), width - margin, y, rightPaint)
            y += 15f
            val subDetail = buildString {
                if (item.variantNameSnapshot.isNotBlank()) append(item.variantNameSnapshot)
                if (item.unitPriceSnapshotRupiah > 0L) {
                    if (isNotEmpty()) append(" • ")
                    append("@${formatRupiah(item.unitPriceSnapshotRupiah)}")
                }
            }
            if (subDetail.isNotBlank()) {
                canvas.drawText(subDetail.take(56), margin + 10f, y, mutedPaint)
                y += 15f
            } else {
                y += 4f
            }
        }

        if (lines.hasNotes) {
            y += 4f
            canvas.drawText("Catatan: ${order.notes.take(64)}", margin, y, mutedPaint)
            y += 16f
        }

        y += 4f
        canvas.drawLine(margin, y, width - margin, y, linePaint)
        y += 20f

        drawPair("Subtotal", formatRupiah(order.subtotalRupiah))
        if (order.discountRupiah > 0L) {
            drawPair("Diskon", "-${formatRupiah(order.discountRupiah)}", green)
        }
        if (order.deliveryFeeRupiah > 0L) {
            drawPair("Ongkos Kirim", formatRupiah(order.deliveryFeeRupiah))
        }

        y += 2f
        val totalLabelPaint = Paint(boldBodyPaint).apply {
            color = maroon
            textSize = 14f
        }
        val totalValuePaint = Paint(rightBoldPaint).apply {
            color = maroon
            textSize = 15f
        }
        canvas.drawText("TOTAL TAGIHAN", margin, y, totalLabelPaint)
        canvas.drawText(formatRupiah(order.totalRupiah), width - margin, y, totalValuePaint)
        y += 20f

        drawPair("Sudah Dibayar", formatRupiah(order.paidAmountRupiah), green)
        drawPair(
            "Sisa Tagihan",
            formatRupiah(order.remainingAmountRupiah),
            if (order.remainingAmountRupiah == 0L) green else maroon
        )
        drawPair("Status Pembayaran", order.paymentStatus.label)
        drawPair("Status Pesanan", order.orderStatus.label)

        y += 8f
        canvas.drawLine(margin, y, width - margin, y, linePaint)
        y += 20f
        canvas.drawText("Terima kasih telah memesan di ${settings.restaurantName}!", width / 2f, y, metaCenterPaint)
        y += 14f
        canvas.drawText("Simpan struk ini sebagai bukti pesanan yang sah.", width / 2f, y, metaCenterPaint)

        // Subtle outer border for clean receipt framing
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = dividerColor
            style = Paint.Style.STROKE
            strokeWidth = 1.5f
        }
        canvas.drawRoundRect(
            18f,
            18f,
            width - 18f,
            (y + 24f).coerceAtLeast(520f),
            14f,
            14f,
            borderPaint
        )
        contentWidth // keep explicit reference clean
    }

    private class ReceiptPrintDocumentAdapter(
        private val context: Context,
        private val order: OrderWithDetails,
        private val settings: AppSettingsEntity
    ) : PrintDocumentAdapter() {

        override fun onLayout(
            oldAttributes: PrintAttributes?,
            newAttributes: PrintAttributes?,
            cancellationSignal: CancellationSignal?,
            callback: LayoutResultCallback?,
            extras: Bundle?
        ) {
            if (cancellationSignal?.isCanceled == true) {
                callback?.onLayoutCancelled()
                return
            }
            val info = PrintDocumentInfo.Builder(buildPdfFileName(order.order.orderNumber))
                .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                .setPageCount(1)
                .build()
            callback?.onLayoutFinished(info, true)
        }

        override fun onWrite(
            pages: Array<out PageRange>?,
            destination: ParcelFileDescriptor?,
            cancellationSignal: CancellationSignal?,
            callback: WriteResultCallback?
        ) {
            if (cancellationSignal?.isCanceled == true) {
                callback?.onWriteCancelled()
                return
            }
            val fd = destination ?: run {
                callback?.onWriteFailed("Tujuan cetak tidak valid.")
                return
            }
            try {
                FileOutputStream(fd.fileDescriptor).use { out ->
                    writePdfToStream(context, order, settings, out)
                }
                callback?.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
            } catch (e: Exception) {
                callback?.onWriteFailed(e.localizedMessage ?: "Gagal mencetak struk.")
            }
        }
    }
}
