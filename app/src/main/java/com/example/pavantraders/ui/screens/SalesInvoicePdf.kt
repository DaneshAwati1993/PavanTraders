
package com.example.pavantraders.ui.screens

import android.content.ClipData
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import android.provider.MediaStore
import com.example.pavantraders.R
import com.example.pavantraders.data.database.Sale
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object SalesInvoicePdf {

    private const val PAGE_WIDTH = 595
    private const val PAGE_HEIGHT = 842

    @Suppress("UNUSED_PARAMETER")
    fun createPdf(
        context: Context,
        sale: Sale,
        duplicate: Boolean = false
    ): File {

        val document = PdfDocument()

        try {
            val pageInfo = PdfDocument.PageInfo.Builder(
                PAGE_WIDTH,
                PAGE_HEIGHT,
                1
            ).create()

            val page = document.startPage(pageInfo)

            drawInvoice(
                context = context,
                canvas = page.canvas,
                sale = sale
            )

            document.finishPage(page)

            val directory = File(
                context.cacheDir,
                "sales_invoices"
            )

            if (!directory.exists() && !directory.mkdirs()) {
                throw IOException("Unable to create invoice folder.")
            }

            val safeNumber = sale.saleNumber.replace(
                Regex("[^A-Za-z0-9_-]"),
                "_"
            )

            val file = File(
                directory,
                "${safeNumber}_${System.currentTimeMillis()}.pdf"
            )

            FileOutputStream(file).use {
                document.writeTo(it)
            }

            return file

        } finally {
            document.close()
        }
    }

    fun savePdfToDownloads(
        context: Context,
        pdfFile: File,
        saleNumber: String
    ): Uri {

        val safeNumber = saleNumber.replace(
            Regex("[^A-Za-z0-9_-]"),
            "_"
        )

        val values = ContentValues().apply {
            put(
                MediaStore.MediaColumns.DISPLAY_NAME,
                "${safeNumber}_${System.currentTimeMillis()}.pdf"
            )

            put(
                MediaStore.MediaColumns.MIME_TYPE,
                "application/pdf"
            )

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(
                    MediaStore.MediaColumns.RELATIVE_PATH,
                    "Download/PavanTraders"
                )

                put(
                    MediaStore.MediaColumns.IS_PENDING,
                    1
                )
            }
        }

        val resolver = context.contentResolver

        val uri = resolver.insert(
            MediaStore.Downloads.EXTERNAL_CONTENT_URI,
            values
        ) ?: throw IOException("Unable to create PDF in Downloads.")

        try {
            resolver.openOutputStream(uri)?.use { output ->
                pdfFile.inputStream().use { input ->
                    input.copyTo(output)
                }
            } ?: throw IOException("Unable to save PDF.")

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val completedValues = ContentValues().apply {
                    put(MediaStore.MediaColumns.IS_PENDING, 0)
                }

                resolver.update(uri, completedValues, null, null)
            }

            return uri

        } catch (e: Exception) {
            resolver.delete(uri, null, null)
            throw e
        }
    }

    fun sharePdf(
        context: Context,
        uri: Uri,
        saleNumber: String
    ) {

        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"

            putExtra(Intent.EXTRA_STREAM, uri)

            putExtra(
                Intent.EXTRA_SUBJECT,
                "PAVAN TRADER'S Sales Invoice - $saleNumber"
            )

            clipData = ClipData.newUri(
                context.contentResolver,
                "Sales Invoice",
                uri
            )

            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }

        context.startActivity(
            Intent.createChooser(
                intent,
                "Share Sales Invoice"
            )
        )
    }

    private fun drawInvoice(
        context: Context,
        canvas: Canvas,
        sale: Sale
    ) {

        val navy = android.graphics.Color.rgb(20, 48, 90)
        val green = android.graphics.Color.rgb(20, 135, 55)
        val lightBlue = android.graphics.Color.rgb(235, 243, 255)
        val gray = android.graphics.Color.LTGRAY
        val black = android.graphics.Color.BLACK
        val white = android.graphics.Color.WHITE

        val paint = Paint(Paint.ANTI_ALIAS_FLAG)

        val left = 40f
        val right = 555f
        var y = 45f

        fun drawText(
            text: String,
            x: Float,
            top: Float,
            size: Float = 11f,
            bold: Boolean = false,
            color: Int = black
        ) {
            paint.color = color
            paint.textSize = size
            paint.typeface = if (bold) {
                Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            } else {
                Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
            }

            canvas.drawText(text, x, top, paint)
        }

        fun drawRight(
            text: String,
            x: Float,
            top: Float,
            size: Float = 11f,
            bold: Boolean = false,
            color: Int = black
        ) {
            paint.textSize = size
            paint.typeface = if (bold) {
                Typeface.DEFAULT_BOLD
            } else {
                Typeface.DEFAULT
            }

            paint.color = color

            canvas.drawText(
                text,
                x - paint.measureText(text),
                top,
                paint
            )
        }

        fun drawLine(top: Float, color: Int = gray) {
            paint.color = color
            paint.strokeWidth = 1.2f
            canvas.drawLine(left, top, right, top, paint)
        }

        fun drawBox(
            rect: RectF,
            color: Int,
            radius: Float = 8f
        ) {
            paint.color = color
            paint.style = Paint.Style.FILL
            canvas.drawRoundRect(rect, radius, radius, paint)
            paint.style = Paint.Style.FILL
        }

        // White invoice background
        canvas.drawColor(white)

        // Outer border
        paint.color = navy
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 2f
        canvas.drawRect(
            15f,
            15f,
            580f,
            827f,
            paint
        )
        paint.style = Paint.Style.FILL

        // Logo
        val logoBitmap = BitmapFactory.decodeResource(
            context.resources,
            R.drawable.pavan_traders_logos
        )

        if (logoBitmap != null) {
            val logoRect = RectF(
                35f,
                30f,
                150f,
                115f
            )

            canvas.drawBitmap(
                logoBitmap,
                null,
                logoRect,
                paint
            )

            logoBitmap.recycle()
        }

        // Company heading
        drawText(
            "PAVAN TRADER'S",
            165f,
            60f,
            23f,
            true,
            navy
        )

        drawText(
            "APMC YARD, VIJAYAPUR",
            165f,
            83f,
            12f,
            true,
            green
        )

        drawText(
            "Quality Trade... Trusted Partner...",
            165f,
            105f,
            10f,
            true,
            navy
        )

        y = 135f
        drawLine(y, navy)

        // Invoice title
        y += 35f

        drawBox(
            RectF(170f, y - 27f, 425f, y + 10f),
            navy,
            8f
        )

        drawText(
            "SALES INVOICE",
            205f,
            y,
            20f,
            true,
            white
        )

        // No duplicate marking is displayed.

        y += 45f

        drawText(
            "Invoice No: ${sale.saleNumber}",
            left,
            y,
            11f,
            true,
            navy
        )

        val date = SimpleDateFormat(
            "dd MMM yyyy",
            Locale.getDefault()
        ).format(Date(sale.saleDate))

        drawRight(
            "Date: $date",
            right,
            y,
            11f,
            true,
            navy
        )

        y += 25f
        drawLine(y)
        y += 25f

        // Customer details
        drawBox(
            RectF(left - 8f, y - 18f, right + 8f, y + 65f),
            lightBlue
        )

        drawText(
            "CUSTOMER DETAILS",
            left,
            y,
            12f,
            true,
            navy
        )

        y += 25f

        drawText(
            "Customer: ${sale.customerName}",
            left,
            y,
            11f
        )

        y += 25f

        y += 10f
        drawLine(y)
        y += 25f

        // Product details
        drawText(
            "PRODUCT DETAILS",
            left,
            y,
            12f,
            true,
            navy
        )

        y += 28f

        // Table header
        drawBox(
            RectF(left - 8f, y - 19f, right + 8f, y + 8f),
            navy,
            4f
        )

        drawText("Product", left, y, 10f, true, white)
        drawRight("Quantity", 350f, y, 10f, true, white)
        drawRight("Weight (KG)", 455f, y, 10f, true, white)
        drawRight("Amount", right, y, 10f, true, white)

        y += 35f

        drawText(
            sale.productName.take(25),
            left,
            y,
            10f,
            true
        )

        drawRight(
            "%.2f %s".format(
                sale.quantity,
                sale.quantityUnit
            ),
            350f,
            y,
            9f
        )

        drawRight(
            "%.2f".format(sale.totalWeightKg),
            455f,
            y,
            9f
        )

        drawRight(
            "Rs. %.2f".format(sale.totalAmount),
            right,
            y,
            9f
        )

        y += 20f
        drawLine(y)
        y += 25f

        drawText(
            "Rate: Rs. %.2f per %s".format(
                sale.saleRate,
                sale.rateUnit
            ),
            left,
            y,
            11f,
            true,
            navy
        )

        y += 35f
        drawLine(y, navy)
        y += 30f

        // Payment summary
        drawBox(
            RectF(left - 8f, y - 20f, right + 8f, y + 115f),
            lightBlue
        )

        drawText(
            "PAYMENT SUMMARY",
            left,
            y,
            13f,
            true,
            navy
        )

        y += 28f

        drawText("Total Amount", left, y, 11f)
        drawRight(
            "Rs. %.2f".format(sale.totalAmount),
            right,
            y,
            11f,
            true
        )

        y += 25f

        drawText("Amount Received", left, y, 11f)
        drawRight(
            "Rs. %.2f".format(sale.amountReceived),
            right,
            y,
            11f
        )

        y += 25f

        drawText(
            "Balance Due",
            left,
            y,
            12f,
            true,
            navy
        )

        drawRight(
            "Rs. %.2f".format(sale.pendingAmount),
            right,
            y,
            12f,
            true,
            navy
        )

        y += 28f

        drawText(
            "Payment Mode: ${sale.paymentMode}",
            left,
            y,
            10f,
            true
        )

        if (sale.notes.isNotBlank()) {
            y += 45f

            drawText(
                "Notes: ${sale.notes.take(80)}",
                left,
                y,
                10f
            )
        }

        // Footer
        y = 720f
        drawLine(y, navy)

        y += 35f

        drawText(
            "Thank you for your business!",
            left,
            y,
            14f,
            true,
            navy
        )

        drawRight(
            "PAVAN TRADER'S",
            right,
            y,
            12f,
            true,
            navy
        )

        y += 35f

        drawLine(y)

        y += 25f

        drawText(
            "This is a computer-generated sales invoice.",
            left,
            y,
            9f,
            false,
            navy
        )
    }

    fun printPdf(
        context: Context,
        pdfFile: File,
        jobName: String
    ) {

        val printManager = context.getSystemService(
            Context.PRINT_SERVICE
        ) as PrintManager

        printManager.print(
            jobName,
            object : PrintDocumentAdapter() {

                override fun onLayout(
                    oldAttributes: PrintAttributes?,
                    newAttributes: PrintAttributes?,
                    cancellationSignal: CancellationSignal?,
                    callback: LayoutResultCallback,
                    extras: Bundle?
                ) {

                    if (cancellationSignal?.isCanceled == true) {
                        callback.onLayoutCancelled()
                        return
                    }

                    val info = PrintDocumentInfo.Builder(pdfFile.name)
                        .setContentType(
                            PrintDocumentInfo.CONTENT_TYPE_DOCUMENT
                        )
                        .setPageCount(1)
                        .build()

                    callback.onLayoutFinished(info, true)
                }

                override fun onWrite(
                    pages: Array<out PageRange>,
                    destination: ParcelFileDescriptor,
                    cancellationSignal: CancellationSignal,
                    callback: WriteResultCallback
                ) {

                    try {
                        if (cancellationSignal.isCanceled) {
                            callback.onWriteCancelled()
                            return
                        }

                        pdfFile.inputStream().use { input ->
                            ParcelFileDescriptor.AutoCloseOutputStream(
                                destination
                            ).use { output ->
                                input.copyTo(output)
                            }
                        }

                        callback.onWriteFinished(
                            arrayOf(PageRange.ALL_PAGES)
                        )

                    } catch (e: IOException) {
                        callback.onWriteFailed(
                            e.localizedMessage
                                ?: "Unable to print invoice"
                        )
                    }
                }
            },
            PrintAttributes.Builder()
                .setMediaSize(PrintAttributes.MediaSize.ISO_A4)
                .setResolution(
                    PrintAttributes.Resolution(
                        "sales_invoice",
                        "Sales Invoice",
                        300,
                        300
                    )
                )
                .setMinMargins(PrintAttributes.Margins.NO_MARGINS)
                .build()
        )
    }
}
