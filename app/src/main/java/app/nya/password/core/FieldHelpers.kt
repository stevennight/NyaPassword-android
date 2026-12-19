package app.nya.password.core

import java.nio.ByteBuffer
import java.nio.charset.CodingErrorAction

/** Virtual UI kind representing `kind = "concealed"` with `multiline = true`. */
const val CONCEALED_MULTILINE = "concealed_multiline"

/** Maximum text file size (256 KB) imported directly into an inline field; larger files belong in attachments. */
const val MAX_INLINE_TEXT_FILE_BYTES = 256 * 1024

val FIELD_KINDS = listOf(
    "text" to "文本",
    "multiline" to "多行文本",
    "concealed" to "密文",
    CONCEALED_MULTILINE to "多行密文",
    "pin" to "数字密码（PIN）",
    "totp" to "一次性密码（TOTP）",
    "email" to "邮箱",
    "phone" to "电话",
    "url" to "网址",
    "date" to "日期",
    "month_year" to "年月",
    "number" to "数字",
    "boolean" to "是 / 否",
)

private val DEFAULT_FIELD_LABELS = setOf("", "文本", "多行文本", "密文", "多行密文")
private val LEADING_TRAILING_NEWLINES = Regex("^(?:\\r?\\n)+|(?:\\r?\\n)+$")
private val LINE_BREAKS = Regex("\\r?\\n")
private val TRAILING_SINGLE_NEWLINE = Regex("\\r?\\n$")
private val UNSAFE_FILE_CHARS = Regex("[\\\\/:*?\"<>|\\u0000-\\u001f]+")
private val ONLY_DOTS = Regex("^\\.+$")
private val TRAILING_DOTS_SPACES = Regex("[.\\s]+$")
private val FILE_EXTENSION = Regex("\\.[a-zA-Z0-9]{1,8}$")
private val DOTFILE_NAME = Regex("^\\.[a-zA-Z0-9._-]+$")

fun uiKindOf(kind: String, multiline: Boolean): String =
    if (kind == "concealed" && multiline) CONCEALED_MULTILINE else kind

fun isMultilineField(kind: String, multiline: Boolean, text: String = ""): Boolean =
    multiline || kind == "multiline" || text.contains('\n') || text.contains('\r')

/** True when [text] has at least two lines (ignoring leading/trailing line breaks). */
fun hasMultipleLines(text: String): Boolean {
    val trimmed = text.replace(LEADING_TRAILING_NEWLINES, "")
    return trimmed.contains('\n') || trimmed.contains('\r')
}

/** Line count for display; ignores a single trailing newline as editors do. */
fun countLines(text: String): Int {
    if (text.isEmpty()) return 0
    return text.replace(TRAILING_SINGLE_NEWLINE, "").split(LINE_BREAKS).size
}

fun utf8ByteLength(text: String): Long = text.toByteArray(Charsets.UTF_8).size.toLong()

sealed class TextFileDecode {
    data class Ok(val text: String) : TextFileDecode()
    data object TooLarge : TextFileDecode()
    data object Binary : TextFileDecode()
}

/** Validates and decodes a local file intended for an inline multiline field. */
fun decodeTextFile(data: ByteArray, maxBytes: Int = MAX_INLINE_TEXT_FILE_BYTES): TextFileDecode {
    if (data.size > maxBytes) return TextFileDecode.TooLarge
    for (b in data) {
        if (b == 0.toByte()) return TextFileDecode.Binary
    }
    return try {
        val decoder = Charsets.UTF_8.newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)
        val text = decoder.decode(ByteBuffer.wrap(data)).toString()
        TextFileDecode.Ok(text)
    } catch (_: Exception) {
        TextFileDecode.Binary
    }
}

fun shouldAdoptFileNameAsLabel(currentLabel: String): Boolean =
    currentLabel.trim() in DEFAULT_FIELD_LABELS

/** Builds a clean save filename for exporting a multiline field. */
fun suggestedFileName(label: String, fallbackId: String, content: String): String {
    fun clean(s: String): String = s.trim()
        .replace(UNSAFE_FILE_CHARS, "_")
        .replace(ONLY_DOTS, "")
        .replace(TRAILING_DOTS_SPACES, "")

    var base = clean(label).ifEmpty { clean(fallbackId) }.ifEmpty { "secret" }
    val hasExt = FILE_EXTENSION.containsMatchIn(base) || DOTFILE_NAME.matches(base)
    if (!hasExt) {
        val trimmed = content.trim()
        base += when {
            (trimmed.startsWith("{") || trimmed.startsWith("[")) && isValidJson(trimmed) -> ".json"
            trimmed.contains("-----BEGIN ") && trimmed.contains("-----END ") -> ".pem"
            else -> ".txt"
        }
    }
    return base
}

private fun isValidJson(text: String): Boolean =
    runCatching { PlainJson.parseToJsonElement(text) }.isSuccess
