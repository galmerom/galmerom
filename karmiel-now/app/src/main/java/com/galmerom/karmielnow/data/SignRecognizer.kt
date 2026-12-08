package com.galmerom.karmielnow.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import com.galmerom.karmielnow.domain.DealChain
import com.galmerom.karmielnow.domain.chainByListedName
import com.galmerom.karmielnow.domain.noBenefitMessage
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.GenerativeBackend
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.ByteArrayOutputStream
import kotlin.math.max

sealed interface SignRead {
    data class Matched(val chain: DealChain) : SignRead
    data class Unknown(val message: String) : SignRead
    data class Failed(val message: String) : SignRead
}

class SignRecognizer {
    suspend fun recognize(context: Context, uri: Uri, chains: List<DealChain>): SignRead {
        if (chains.isEmpty()) {
            return SignRead.Failed("רשימת הרשתות עוד לא נטענה. אפשר לכתוב את שם הרשת.")
        }
        val jpeg = runCatching { jpegOf(context, uri) }.getOrNull()
            ?: return SignRead.Failed(SIGN_ERROR)
        val raw = try {
            ask(jpeg, chains)
        } catch (error: Exception) {
            return SignRead.Failed(if (error.isAppCheckPending()) APP_CHECK_PENDING else SIGN_ERROR)
        }
        val parsed = parseSignJson(raw) ?: return SignRead.Failed(SIGN_ERROR)
        val chain = chainByListedName(parsed.chain, chains)
        if (chain != null) return SignRead.Matched(chain)
        return SignRead.Unknown(noBenefitMessage(parsed.seenText.orEmpty()))
    }

    private suspend fun ask(jpeg: ByteArray, chains: List<DealChain>): String {
        val model = Firebase.ai(backend = GenerativeBackend.googleAI()).generativeModel(
            modelName = "gemini-3.8-flash",
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig { thinkingLevel = ThinkingLevel.LOW }
                responseMimeType = "application/json"
                responseSchema = Schema.obj(
                    mapOf(
                        "chain" to Schema.string(nullable = true),
                        "seen_text" to Schema.string(),
                    ),
                    optionalProperties = listOf("chain"),
                )
            },
        )
        val response = model.generateContent(
            content {
                inlineData(jpeg, "image/jpeg")
                text(prompt(chains))
            },
        )
        return response.text?.takeIf { it.isNotBlank() } ?: error("empty")
    }
}

private const val SIGN_ERROR = "לא הצלחתי לזהות את השלט. בדוק את החיבור ונסה שוב, או כתוב את שם הרשת."
private const val APP_CHECK_PENDING = "זיהוי שלטים עדיין לא הופעל במכשיר הזה — נסה שוב בעוד כמה דקות"

private fun Throwable.isAppCheckPending(): Boolean {
    var current: Throwable? = this
    repeat(8) {
        val item = current ?: return false
        val text = "${item.javaClass.name} ${item.message.orEmpty()}".lowercase()
        if ("app check" in text || "appcheck" in text || "app_check" in text || "attestation" in text) {
            return true
        }
        current = item.cause
    }
    return false
}

private val signJson = Json { ignoreUnknownKeys = true; isLenient = true }

@Serializable
private data class SignJson(
    val chain: String? = null,
    @SerialName("seen_text") val seenText: String? = null,
)

private fun parseSignJson(raw: String): SignJson? {
    val trimmed = raw.trim()
    val body = Regex("```(?:json)?\\s*([\\s\\S]*?)```").find(trimmed)?.groupValues?.get(1)?.trim() ?: trimmed
    return runCatching { signJson.decodeFromString<SignJson>(body) }.getOrNull()
}

private fun prompt(chains: List<DealChain>): String = buildString {
    append("Return JSON {chain: <exact name_he from the list or null>, seen_text: <the business name as written on the sign>}. ")
    append("Match across Hebrew and English/transliteration — a Latin sign name and a Hebrew list name can be the same business ")
    append("(e.g. «LA GOFFRE Gelateria & Waffle House» = «לה גופרה כרמיאל»). If nothing matches return null.\n")
    chains.forEach { chain ->
        append(chain.nameHe)
        append(" | ")
        append(chain.nameEn)
        append(" | ")
        append(chain.aliases.joinToString(", "))
        append('\n')
    }
}

private fun jpegOf(context: Context, uri: Uri): ByteArray? {
    val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return null
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    var sample = 1
    val longest = max(bounds.outWidth, bounds.outHeight)
    while (longest / sample > 2048) sample *= 2
    val decoded = BitmapFactory.decodeByteArray(
        bytes,
        0,
        bytes.size,
        BitmapFactory.Options().apply { inSampleSize = sample },
    ) ?: return null
    val scale = 1024f / max(decoded.width, decoded.height).coerceAtLeast(1)
    val bitmap = if (scale < 1f) {
        Bitmap.createScaledBitmap(
            decoded,
            (decoded.width * scale).toInt().coerceAtLeast(1),
            (decoded.height * scale).toInt().coerceAtLeast(1),
            true,
        )
    } else {
        decoded
    }
    val out = ByteArrayOutputStream()
    bitmap.compress(Bitmap.CompressFormat.JPEG, 80, out)
    if (bitmap != decoded) bitmap.recycle()
    decoded.recycle()
    return out.toByteArray()
}
