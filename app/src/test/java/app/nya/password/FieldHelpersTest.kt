package app.nya.password

import app.nya.password.core.CONCEALED_MULTILINE
import app.nya.password.core.MAX_INLINE_TEXT_FILE_BYTES
import app.nya.password.core.TextFileDecode
import app.nya.password.core.countLines
import app.nya.password.core.decodeTextFile
import app.nya.password.core.hasMultipleLines
import app.nya.password.core.isMultilineField
import app.nya.password.core.shouldAdoptFileNameAsLabel
import app.nya.password.core.suggestedFileName
import app.nya.password.core.uiKindOf
import app.nya.password.core.utf8ByteLength
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class FieldHelpersTest {
    @Test
    fun mapsUiKindAndDetectsMultiline() {
        assertEquals("concealed", uiKindOf("concealed", false))
        assertEquals(CONCEALED_MULTILINE, uiKindOf("concealed", true))
        assertEquals("multiline", uiKindOf("multiline", false))

        assertFalse(isMultilineField("concealed", false))
        assertTrue(isMultilineField("concealed", true))
        assertTrue(isMultilineField("multiline", false))
        assertTrue(isMultilineField("concealed", false, "a\nb"))
    }

    @Test
    fun detectsMultipleLinesIgnoringEdgeNewlines() {
        assertFalse(hasMultipleLines("single-line-password"))
        assertFalse(hasMultipleLines("single-line-password\n"))
        assertFalse(hasMultipleLines("\n single-line-password\r\n"))
        assertTrue(hasMultipleLines("a\nb"))
        assertTrue(hasMultipleLines("{\n  \"type\": \"service_account\"\n}\n"))
    }

    @Test
    fun countsLinesAndBytes() {
        assertEquals(0, countLines(""))
        assertEquals(1, countLines("hello"))
        assertEquals(2, countLines("a\nb\n"))
        assertEquals(3, countLines("a\r\nb\r\nc"))
        assertEquals(6L, utf8ByteLength("你好"))
    }

    @Test
    fun decodesTextFilesAndRejectsBinaryOrOversized() {
        val json = "{\n  \"type\": \"service_account\"\n}\n"
        assertEquals(TextFileDecode.Ok(json), decodeTextFile(json.toByteArray(Charsets.UTF_8)))
        assertEquals(TextFileDecode.Binary, decodeTextFile(byteArrayOf(0x50, 0x4b, 0x00, 0x04)))
        assertEquals(TextFileDecode.Binary, decodeTextFile(byteArrayOf(0xff.toByte(), 0xfe.toByte(), 0x80.toByte())))
        assertEquals(TextFileDecode.TooLarge, decodeTextFile(ByteArray(MAX_INLINE_TEXT_FILE_BYTES + 1) { 'a'.code.toByte() }))
    }

    @Test
    fun adoptsFileNameOnlyForDefaultLabels() {
        assertTrue(shouldAdoptFileNameAsLabel(""))
        assertTrue(shouldAdoptFileNameAsLabel("多行密文"))
        assertTrue(shouldAdoptFileNameAsLabel("密文"))
        assertFalse(shouldAdoptFileNameAsLabel("Google Prod Key"))
    }

    @Test
    fun infersCleanExportFileNames() {
        assertEquals("gcp-prod.json", suggestedFileName("gcp-prod.json", "f_1", "{\"a\":1}"))
        assertEquals("Google API 密钥.json", suggestedFileName("Google API 密钥", "f_1", "{\n  \"type\": \"service_account\"\n}"))
        assertEquals("私钥.pem", suggestedFileName("私钥", "f_1", "-----BEGIN PRIVATE KEY-----\nabc\n-----END PRIVATE KEY-----"))
        assertEquals("恢复码.txt", suggestedFileName("恢复码", "f_1", "aaaa-bbbb\ncccc-dddd"))
        assertEquals(".env", suggestedFileName(".env", "f_1", "KEY=1"))
        assertEquals("prod_api_key.json", suggestedFileName("prod/api:key", "f_1", "{\"ok\":true}"))
    }
}
