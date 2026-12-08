package com.example

import com.example.ai.BridgeParseResult
import com.example.ai.BridgeResponseParser
import com.example.config.BridgeConfig
import com.example.config.ClarityMode
import com.example.media.AttachmentValidator
import com.example.model.GroundingSource
import com.example.model.UrgencyLevel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BridgeResponseParserAndValidationTest {

    @Test
    fun `empty text without attachments fails validation`() {
        val error = AttachmentValidator.validateTextInput("   ", hasImage = false, hasAudio = false)
        assertNotNull(error)
    }

    @Test
    fun `text exceeding max length fails validation`() {
        val oversized = "a".repeat(BridgeConfig.MAX_TEXT_LENGTH + 1)
        val error = AttachmentValidator.validateTextInput(oversized, hasImage = false, hasAudio = false)
        assertNotNull(error)
    }

    @Test
    fun `attachment alone passes input validation`() {
        val imageOnly = AttachmentValidator.validateTextInput("", hasImage = true, hasAudio = false)
        val audioOnly = AttachmentValidator.validateTextInput("", hasImage = false, hasAudio = true)
        val docOnly = AttachmentValidator.validateTextInput(
            "",
            hasImage = false,
            hasAudio = false,
            hasDocument = true
        )
        assertNull(imageOnly)
        assertNull(audioOnly)
        assertNull(docOnly)
    }

    @Test
    fun `unsupported or oversized image fails validation`() {
        val badMime = AttachmentValidator.validateImageMetadata("image/gif", 1024L)
        assertNotNull(badMime)

        val oversized = AttachmentValidator.validateImageMetadata(
            "image/jpeg",
            BridgeConfig.MAX_IMAGE_BYTES + 1L
        )
        assertNotNull(oversized)

        val valid = AttachmentValidator.validateImageMetadata("image/png", 512_000L)
        assertNull(valid)
    }

    @Test
    fun `unsupported or oversized audio fails validation`() {
        val badMime = AttachmentValidator.validateAudioMetadata("application/pdf", 1024L)
        assertNotNull(badMime)

        val emptyAudio = AttachmentValidator.validateAudioMetadata("audio/mp4", 0L)
        assertNotNull(emptyAudio)

        val oversized = AttachmentValidator.validateAudioMetadata(
            "audio/mp4",
            BridgeConfig.MAX_AUDIO_BYTES + 1L
        )
        assertNotNull(oversized)

        val valid = AttachmentValidator.validateAudioMetadata("audio/mp4", 64_000L)
        assertNull(valid)
    }

    @Test
    fun `document metadata validation and office xml extraction work reliably`() {
        assertNull(AttachmentValidator.validateDocumentMetadata("application/pdf", "notice.pdf", 25_000L))
        assertNull(
            AttachmentValidator.validateDocumentMetadata(
                null,
                "report.docx",
                40_000L
            )
        )
        assertNotNull(
            AttachmentValidator.validateDocumentMetadata(
                "application/x-msdownload",
                "bad.exe",
                1024L
            )
        )
        assertNotNull(
            AttachmentValidator.validateDocumentMetadata(
                "application/pdf",
                "huge.pdf",
                BridgeConfig.MAX_DOC_BYTES + 1L
            )
        )

        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zos ->
            zos.putNextEntry(ZipEntry("word/document.xml"))
            zos.write(
                "<w:document><w:body><w:p><w:r><w:t>Water bill due May 18.</w:t></w:r></w:p></w:body></w:document>"
                    .toByteArray()
            )
            zos.closeEntry()
        }
        val extracted = AttachmentValidator.extractOfficeOpenXmlText(
            baos.toByteArray(),
            "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
        )
        assertTrue(extracted.contains("Water bill due May 18."))
    }

    @Test
    fun `parser handles valid structured response for general question`() {
        val raw = """
            {
              "title": "Why the sky looks blue",
              "summary": "Sunlight scatters off molecules in Earth's atmosphere, and shorter blue wavelengths scatter more strongly than longer red wavelengths.",
              "urgency": "not_applicable",
              "steps": [],
              "facts": ["Rayleigh scattering affects shorter wavelengths more strongly."],
              "questions": []
            }
        """.trimIndent()

        val parsed = BridgeResponseParser.parse(raw, modelUsed = "gemini-4-hydrogen")
        assertTrue(parsed is BridgeParseResult.Success)
        val result = (parsed as BridgeParseResult.Success).result
        assertEquals("Why the sky looks blue", result.title)
        assertEquals(UrgencyLevel.NOT_APPLICABLE, result.urgency)
        assertFalse(result.isSampleDemo)
        assertEquals(1, result.facts.size)
        assertTrue(result.steps.isEmpty())
    }

    @Test
    fun `parser parses decision mode rubric score verdict and grounding sources`() {
        val raw = """
            ```json
            {
              "title": "Compare Apartment Leases",
              "summary": "Option B has clearer fee terms and lower commute overhead.",
              "urgency": "low",
              "verdict": "Recommended: Option B",
              "score": 84,
              "criteriaBreakdown": ["Monthly cost: 22/25", "Flexibility: 19/25"],
              "steps": ["Request written pet addendum."],
              "facts": ["Option B includes water utility."],
              "questions": []
            }
            ```
        """.trimIndent()
        val sources = listOf(GroundingSource("Local Tenant Guide", "https://example.org/guide"))

        val parsed = BridgeResponseParser.parse(
            rawOutput = raw,
            modelUsed = "gemini-4-hydrogen",
            mode = ClarityMode.DECISION,
            groundingSources = sources
        )
        assertTrue(parsed is BridgeParseResult.Success)
        val result = (parsed as BridgeParseResult.Success).result
        assertEquals("Recommended: Option B", result.verdict)
        assertEquals(84, result.score)
        assertEquals(2, result.criteriaBreakdown.size)
        assertEquals(1, result.groundingSources.size)
    }

    @Test
    fun `parser rejects incomplete JSON missing summary`() {
        val raw = """{"title": "Incomplete"}"""
        val parsed = BridgeResponseParser.parse(raw)
        assertTrue(parsed is BridgeParseResult.Failure)
    }

    @Test
    fun `parser rejects malformed JSON safely`() {
        val raw = """{"title": "Broken", "summary": ["""
        val parsed = BridgeResponseParser.parse(raw)
        assertTrue(parsed is BridgeParseResult.Failure)
        val failure = parsed as BridgeParseResult.Failure
        assertFalse(failure.reason.contains("Unexpected token"))
    }

    @Test
    fun `parser detects HTML error page without exposing raw token error`() {
        val html = "<!DOCTYPE html><html><head><title>502 Bad Gateway</title></head><body>Error</body></html>"
        val parsed = BridgeResponseParser.parse(html)
        assertTrue(parsed is BridgeParseResult.Failure)
        val failure = parsed as BridgeParseResult.Failure
        assertTrue(failure.isHtmlErrorPage)
        assertFalse(failure.reason.contains("Unexpected token"))
    }

    @Test
    fun `parser rejects blank response`() {
        val parsed = BridgeResponseParser.parse("   ")
        assertTrue(parsed is BridgeParseResult.Failure)
    }
}
