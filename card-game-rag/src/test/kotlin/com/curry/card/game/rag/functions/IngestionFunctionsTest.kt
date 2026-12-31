package com.curry.card.game.rag.functions

import com.curry.card.game.rag.model.MetadataKeys
import org.apache.pdfbox.pdmodel.PDDocument
import org.apache.pdfbox.pdmodel.PDPage
import org.apache.pdfbox.pdmodel.PDPageContentStream
import org.apache.pdfbox.pdmodel.font.PDType1Font
import org.apache.pdfbox.pdmodel.font.Standard14Fonts
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import org.springframework.ai.transformer.splitter.TokenTextSplitter
import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class IngestionFunctionsTest {

    @Test
    fun `reads every PDF page with its page number`(@TempDir tempDir: Path) {
        val pdf = createTwoPagePdf(tempDir.resolve("rules.pdf"))

        val documents = readDocuments(listOf(pdf))

        assertEquals(2, documents.size)
        assertEquals(listOf(1, 2), documents.map { it.metadata[MetadataKeys.PAGE_NUMBER] })
        assertTrue(documents.all { it.metadata[MetadataKeys.SOURCE] == "rules.pdf" })
        assertTrue(documents.all { it.metadata[MetadataKeys.FILE_HASH] != null })
    }

    @Test
    fun `preserves page numbers when chunking and assigns unique deterministic ids across pages`(@TempDir tempDir: Path) {
        val pdf = createTwoPagePdf(tempDir.resolve("rules.pdf"))

        val chunks = chunkDocuments(TokenTextSplitter.builder().build())(readDocuments(listOf(pdf)))
        val withIds = assignDeterministicIds(chunks)

        assertEquals(listOf(1, 2), withIds.map { it.metadata[MetadataKeys.PAGE_NUMBER] })
        assertEquals(withIds.size, withIds.map { it.id }.toSet().size)
        assertEquals(withIds.map { it.id }, assignDeterministicIds(chunks).map { it.id })
    }

    @Test
    fun `lists only PDF files`(@TempDir tempDir: Path) {
        val pdf = createTwoPagePdf(tempDir.resolve("rules.pdf"))
        Files.writeString(tempDir.resolve("notes.txt"), "not a PDF")

        assertEquals(listOf(pdf), listDocumentFiles(tempDir))
        assertFailsWith<IllegalArgumentException> { listDocumentFiles(tempDir.resolve("notes.txt")) }
    }

    @Test
    fun `deterministic ids differ by page for the same file and chunk index`() {
        val metadata = mapOf(
            MetadataKeys.FILE_HASH to "abc",
            MetadataKeys.CHUNK_INDEX to 0,
        )
        fun chunk(page: Int) = org.springframework.ai.document.Document(
            "text",
            metadata + (MetadataKeys.PAGE_NUMBER to page),
        )

        val ids = assignDeterministicIds(listOf(chunk(1), chunk(2))).map { it.id }

        assertNotEquals(ids[0], ids[1])
    }

    private fun createTwoPagePdf(path: Path): Path {
        PDDocument().use { document ->
            listOf("Page one card game rules", "Page two card game rules").forEach { text ->
                val page = PDPage()
                document.addPage(page)
                PDPageContentStream(document, page).use { content ->
                    content.beginText()
                    content.setFont(PDType1Font(Standard14Fonts.FontName.HELVETICA), 12f)
                    content.newLineAtOffset(50f, 700f)
                    content.showText(text)
                    content.endText()
                }
            }
            document.save(path.toFile())
        }
        return path
    }
}
