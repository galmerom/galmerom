package com.galmerom.botbekalut.ui

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.text.Layout
import android.text.SpannableString
import android.text.Spanned
import android.text.StaticLayout
import android.text.TextPaint
import android.text.style.BackgroundColorSpan
import android.widget.Toast
import androidx.core.content.FileProvider
import com.galmerom.botbekalut.domain.ShareCardContent
import com.galmerom.botbekalut.domain.parseHexColor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * «שתף כתמונה» (1.1.1, R7-2): renders a clean Hebrew RTL image card with
 * Canvas (bot header in the bot color, title, body or emphasized yellow
 * quotes, date / «בוט בקלות» footer), saves it to `cacheDir/shared/` and
 * shares it as `image/png` through the existing FileProvider, so it can go
 * straight to WhatsApp. Content building is the pure
 * [com.galmerom.botbekalut.domain.shareCardContent].
 */

private const val CARD_WIDTH_PX = 1080
private const val CARD_PADDING_PX = 72f
private const val HIGHLIGHT_YELLOW = 0xFFFFF59D.toInt()

fun shareCardAsImage(context: Context, card: ShareCardContent, scope: CoroutineScope) {
    scope.launch {
        val file = withContext(Dispatchers.IO) {
            runCatching { renderShareCardPng(context, card) }.getOrNull()
        }
        if (file == null) {
            Toast.makeText(context, "לא ניתן ליצור תמונה", Toast.LENGTH_SHORT).show()
            return@launch
        }
        val uri = runCatching {
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        }.getOrNull()
        if (uri == null) {
            Toast.makeText(context, "לא ניתן לשתף את התמונה", Toast.LENGTH_SHORT).show()
            return@launch
        }
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            clipData = ClipData.newUri(context.contentResolver, "image", uri)
        }
        runCatching {
            context.startActivity(Intent.createChooser(intent, "שתף כתמונה"))
        }.onFailure {
            Toast.makeText(context, "לא ניתן לשתף את התמונה", Toast.LENGTH_SHORT).show()
        }
    }
}

private fun renderShareCardPng(context: Context, card: ShareCardContent): File {
    val bitmap = renderShareCardBitmap(card)
    val dir = File(context.cacheDir, "shared").apply { mkdirs() }
    val file = File(dir, "share_card_${System.currentTimeMillis()}.png")
    file.outputStream().use { output ->
        check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, output)) {
            "PNG compress failed"
        }
    }
    bitmap.recycle()
    check(file.isFile && file.length() > 0L) { "empty share image" }
    return file
}

private fun textPaint(sizePx: Float, color: Int, bold: Boolean = false): TextPaint =
    TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = sizePx
        this.color = color
        typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
    }

private fun staticLayout(
    text: CharSequence,
    paint: TextPaint,
    widthPx: Int,
    lineSpacingMultiplier: Float = 1.25f,
): StaticLayout = StaticLayout.Builder
    .obtain(text, 0, text.length, paint, widthPx)
    .setAlignment(Layout.Alignment.ALIGN_NORMAL)
    .setLineSpacing(0f, lineSpacingMultiplier)
    .setIncludePad(false)
    .build()

/** Draws [layout] right-aligned inside the card (RTL start = physical right). */
private fun drawRtlLayout(canvas: Canvas, layout: StaticLayout, topPx: Float) {
    canvas.save()
    canvas.translate(CARD_PADDING_PX, topPx)
    layout.draw(canvas)
    canvas.restore()
}

internal fun renderShareCardBitmap(card: ShareCardContent): Bitmap {
    val contentWidth = (CARD_WIDTH_PX - 2 * CARD_PADDING_PX).toInt()
    val ink = 0xFF17202B.toInt()
    val muted = 0xFF5B6B7C.toInt()
    val botColor = parseHexColor(card.botColorHex) ?: 0xFF1565C0.toInt()

    val headerPaint = textPaint(40f, botColor, bold = true)
    val titlePaint = textPaint(56f, ink, bold = true)
    val bodyPaint = textPaint(44f, ink)
    val quotePaint = textPaint(48f, ink, bold = true)
    val footerPaint = textPaint(34f, muted)

    val headerLayout = if (card.botName.isNotBlank()) {
        staticLayout(card.botName, headerPaint, contentWidth - 44, 1.1f)
    } else {
        null
    }
    val titleLayout = if (card.title.isNotBlank()) {
        staticLayout(card.title, titlePaint, contentWidth, 1.2f)
    } else {
        null
    }
    val quoteLayouts = card.quotes.map { quote ->
        val spannable = SpannableString("«$quote»").apply {
            setSpan(
                BackgroundColorSpan(HIGHLIGHT_YELLOW),
                0,
                length,
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE,
            )
        }
        staticLayout(spannable, quotePaint, contentWidth, 1.3f)
    }
    val bodyLayout = if (card.body.isNotBlank()) {
        staticLayout(card.body, bodyPaint, contentWidth, 1.35f)
    } else {
        null
    }
    val footerText = listOf(card.dateLabel, card.footer)
        .filter { it.isNotBlank() }.joinToString(" · ")
    val footerLayout = staticLayout(footerText, footerPaint, contentWidth, 1.1f)

    var height = CARD_PADDING_PX
    if (headerLayout != null) height += headerLayout.height + 28f
    if (titleLayout != null) height += titleLayout.height + 24f
    quoteLayouts.forEach { height += it.height + 28f }
    if (bodyLayout != null) height += bodyLayout.height + 24f
    height += footerLayout.height + CARD_PADDING_PX

    val bitmap = Bitmap.createBitmap(
        CARD_WIDTH_PX,
        height.toInt().coerceAtLeast(320),
        Bitmap.Config.ARGB_8888,
    )
    val canvas = Canvas(bitmap)
    canvas.drawColor(AndroidColor.WHITE)
    // Bot color accent bar on the physical right (RTL start side).
    val accentPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = botColor }
    canvas.drawRect(
        RectF(CARD_WIDTH_PX - 18f, 0f, CARD_WIDTH_PX.toFloat(), bitmap.height.toFloat()),
        accentPaint,
    )

    var y = CARD_PADDING_PX
    if (headerLayout != null) {
        // Bot dot at the physical right, name to its left (RTL row).
        canvas.drawCircle(
            CARD_WIDTH_PX - CARD_PADDING_PX - 14f,
            y + 22f,
            14f,
            accentPaint,
        )
        canvas.save()
        canvas.translate(CARD_PADDING_PX, y)
        headerLayout.draw(canvas)
        canvas.restore()
        y += headerLayout.height + 28f
    }
    if (titleLayout != null) {
        drawRtlLayout(canvas, titleLayout, y)
        y += titleLayout.height + 24f
    }
    quoteLayouts.forEach { layout ->
        drawRtlLayout(canvas, layout, y)
        y += layout.height + 28f
    }
    if (bodyLayout != null) {
        drawRtlLayout(canvas, bodyLayout, y)
        y += bodyLayout.height + 24f
    }
    drawRtlLayout(canvas, footerLayout, y)
    return bitmap
}
