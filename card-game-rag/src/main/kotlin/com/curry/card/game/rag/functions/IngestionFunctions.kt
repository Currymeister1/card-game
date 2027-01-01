package com.curry.card.game.rag.functions

import com.curry.card.game.rag.model.MetadataKeys
import org.slf4j.LoggerFactory
import org.springframework.ai.chat.client.ChatClient
import org.springframework.ai.document.Document
import org.springframework.ai.reader.tika.TikaDocumentReader
import org.springframework.ai.transformer.splitter.TokenTextSplitter
import org.springframework.ai.vectorstore.VectorStore
import org.springframework.core.io.FileSystemResource
import java.nio.file.Files
import java.nio.file.Path
import java.security.MessageDigest
import java.util.*

private val logger = LoggerFactory.getLogger("IngestionFunctions.kt")

fun listDocumentFiles(documentsPath: Path): List<Path> {
    logger.info("Reading documents from path {}", documentsPath)
    require(Files.exists(documentsPath)) { "Documents path does not exist: $documentsPath" }
    if (Files.isRegularFile(documentsPath)) {
        require(isPdf(documentsPath)) { "Only PDF documents are supported: $documentsPath" }
        val documents = listOf(documentsPath)
        logger.info("Found documents {}", documents)
        return documents
    }
    require(Files.isDirectory(documentsPath)) { "Documents path is not a directory: $documentsPath" }

    val documents = Files.list(documentsPath).use { entries ->
        entries.filter { Files.isRegularFile(it) && isPdf(it) }.sorted().toList()
    }

    logger.info("Found documents {}", documents)
    return documents
}

fun readDocuments(files: List<Path>): List<Document> = files.flatMap { file ->
    logger.info("action=readDocuments file={}", file)
    val fileHash = sha256(file)
    val source = file.fileName.toString()

    TikaDocumentReader(FileSystemResource(file.toFile())).get().map { document ->
        document.mutate()
            .metadata(MetadataKeys.SOURCE, source)
            .metadata(MetadataKeys.FILE_HASH, fileHash)
            .build()
    }
}

fun chunkDocuments(splitter: TokenTextSplitter): (List<Document>) -> List<Document> =
    { documents ->
        logger.info("action=chunkDocuments")
        splitter.apply(documents) }

fun extractGameName(chatClient: ChatClient): (Document) -> String = { firstChunk ->
    logger.info("action=extractGameName")
    val llmGameName = chatClient.prompt()
        .system(
            """
            You are given an excerpt from the first few chunks of a card game rulebook or manual.
            Identify the name of the card game.
            Respond with only the name of the card game and nothing else.
            If you can't identify, then just return "Unknown game"
            """.trimIndent()
        )
        .user(firstChunk.text.orEmpty())
        .call()
        .content()

    sanitizeGameName(llmGameName).ifBlank {
        val source = firstChunk.metadata[MetadataKeys.SOURCE]?.toString().orEmpty()
        source.substringBeforeLast('.').ifBlank { "Unknown game" }
    }
}

fun attachGameNames(extractGameName: (Document) -> String): (List<Document>) -> List<Document> = { chunks ->
    chunks.groupBy { chunk -> chunk.metadata[MetadataKeys.SOURCE]?.toString() ?: chunk.id }
        .flatMap { (_, fileChunks) ->
            val firstChunk = fileChunks.minWithOrNull(
                compareBy<Document>({ chunk -> chunk.pageNumber() }, { chunk -> chunk.chunkIndex() })
            )
            if (firstChunk == null) {
                emptyList()
            } else {
                val gameName = extractGameName(firstChunk)
                fileChunks.map { chunk ->
                    chunk.mutate()
                        .metadata(MetadataKeys.GAME_NAME, gameName)
                        .build()
                }
            }
        }
}

fun assignDeterministicIds(chunks: List<Document>): List<Document> = chunks.map { chunk ->
    val fileHash = chunk.metadata[MetadataKeys.FILE_HASH]?.toString()
        ?: error("Missing ${MetadataKeys.FILE_HASH} metadata for document ${chunk.id}")
    val pageNumber = chunk.metadata[MetadataKeys.PAGE_NUMBER] as? Number
        ?: error("Missing ${MetadataKeys.PAGE_NUMBER} metadata for document ${chunk.id}")
    val chunkIndex = chunk.metadata[MetadataKeys.CHUNK_INDEX] as? Number
        ?: error("Missing ${MetadataKeys.CHUNK_INDEX} metadata for document ${chunk.id}")

    val deterministicId = UUID.nameUUIDFromBytes(
        "$fileHash:${pageNumber.toInt()}:${chunkIndex.toInt()}".toByteArray(Charsets.UTF_8)
    ).toString()

    chunk.mutate()
        .id(deterministicId)
        .build()
}

fun storeDocuments(vectorStore: VectorStore): (List<Document>) -> Int = { documents ->
    if (documents.isNotEmpty()) {
        vectorStore.add(documents)
    }
    documents.size
}

private fun Document.chunkIndex(): Int =
    (metadata[MetadataKeys.CHUNK_INDEX] as? Number)?.toInt() ?: Int.MAX_VALUE

private fun Document.pageNumber(): Int =
    (metadata[MetadataKeys.PAGE_NUMBER] as? Number)?.toInt() ?: Int.MAX_VALUE

private fun isPdf(file: Path): Boolean =
    file.fileName?.toString()?.endsWith(".pdf", ignoreCase = true) == true

private fun sanitizeGameName(raw: String?): String =
    raw.orEmpty()
        .trim()
        .trim('"', '\'', '.', '`')
        .replace(Regex("\\s+"), " ")

private fun sha256(file: Path): String {
    val digest = MessageDigest.getInstance("SHA-256")
    Files.newInputStream(file).use { input ->
        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
        while (true) {
            val read = input.read(buffer)
            if (read == -1) break
            digest.update(buffer, 0, read)
        }
    }
    return digest.digest().joinToString("") { byte -> "%02x".format(byte) }
}
