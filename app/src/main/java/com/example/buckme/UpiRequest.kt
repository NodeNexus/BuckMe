package com.example.buckme

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.core.content.res.ResourcesCompat
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import java.io.File

private val UPI_ID = Regex("^[A-Za-z0-9._-]{2,}@[A-Za-z][A-Za-z0-9.-]+$")

fun isValidUpiId(id: String): Boolean = UPI_ID.matches(id.trim())

/** The standard UPI payment link that payment apps read from the QR code. Amount is in rupees. */
fun upiUri(upiId: String, name: String, rupees: Int): String =
    Uri.Builder().scheme("upi").authority("pay")
        .appendQueryParameter("pa", upiId)
        .appendQueryParameter("pn", name.ifBlank { upiId })
        .appendQueryParameter("am", "$rupees.00")
        .appendQueryParameter("cu", "INR")
        .appendQueryParameter("tn", "BuckMe request")
        .build().toString()
        .replace("%40", "@") // some UPI apps do not decode the @ in the UPI ID

/** A shareable picture: amount, payee and the QR code. Always black on white so it scans. */
private fun qrCard(context: Context, upiId: String, name: String, rupees: Int): Bitmap {
    val width = 900
    val qrSize = 720
    val card = Bitmap.createBitmap(width, 1120, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(card)
    canvas.drawColor(Color.WHITE)
    val font = ResourcesCompat.getFont(context, R.font.googlesans) ?: Typeface.DEFAULT
    fun text(value: String, y: Float, size: Float, color: Int, bold: Boolean = false) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = font; textSize = size; this.color = color
            textAlign = Paint.Align.CENTER; isFakeBoldText = bold
        }
        // shrink long names or IDs to fit the card
        while (paint.measureText(value) > width - 60 && paint.textSize > 20f) paint.textSize -= 2f
        canvas.drawText(value, width / 2f, y, paint)
    }
    text("Scan to pay", 80f, 44f, Color.DKGRAY)
    text("₹${"%,d".format(java.util.Locale.US, rupees)}", 190f, 104f, 0xFF6A2BD9.toInt(), bold = true)

    val bits = QRCodeWriter().encode(
        upiUri(upiId, name, rupees), BarcodeFormat.QR_CODE, qrSize, qrSize,
        mapOf(EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M, EncodeHintType.MARGIN to 2),
    )
    val pixels = IntArray(qrSize * qrSize) { if (bits[it % qrSize, it / qrSize]) Color.BLACK else Color.WHITE }
    canvas.drawBitmap(Bitmap.createBitmap(pixels, qrSize, qrSize, Bitmap.Config.ARGB_8888),
        (width - qrSize) / 2f, 230f, null)

    if (name.isNotBlank()) text(name, 1015f, 46f, Color.BLACK, bold = true)
    text(upiId, 1075f, 34f, Color.DKGRAY)
    return card
}

/**
 * Makes the QR picture and opens WhatsApp, which asks whom to send it to. Falls back to
 * WhatsApp Business, then to Android's share sheet. Returns a short message for the user.
 */
fun shareUpiRequest(context: Context, upiId: String, name: String, rupees: Int): String {
    val file = File(File(context.cacheDir, "qr").apply { mkdirs() }, "upi-request.png")
    file.outputStream().use { qrCard(context, upiId, name, rupees).compress(Bitmap.CompressFormat.PNG, 100, it) }
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "image/png"
        putExtra(Intent.EXTRA_STREAM, uri)
        putExtra(Intent.EXTRA_TEXT, "Please pay ₹$rupees to $upiId. Scan the QR code with any UPI app.")
        clipData = ClipData.newRawUri("UPI QR", uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    for (pkg in listOf("com.whatsapp", "com.whatsapp.w4b")) {
        try {
            context.startActivity(Intent(send).setPackage(pkg))
            return "Choose who to send the ₹$rupees request to"
        } catch (e: ActivityNotFoundException) {
            // not installed, try the next one
        }
    }
    context.startActivity(Intent.createChooser(send, "Send UPI request"))
    return "WhatsApp not found, pick another app"
}
