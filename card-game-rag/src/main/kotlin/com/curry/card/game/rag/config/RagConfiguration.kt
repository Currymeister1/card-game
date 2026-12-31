package com.curry.card.game.rag.config

import com.curry.card.game.rag.dto.IngestionResult
import com.curry.card.game.rag.functions.*
import org.springframework.ai.chat.client.ChatClient
import org.springframework.ai.transformer.splitter.TokenTextSplitter
import org.springframework.ai.vectorstore.VectorStore
import org.springframework.beans.factory.annotation.Value
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import java.nio.file.Path

@Configuration
class RagConfiguration {

    @Bean
    fun tokenTextSplitter(): TokenTextSplitter = TokenTextSplitter.builder().build()

    @Bean
    fun chatClient(chatClientBuilder: ChatClient.Builder): ChatClient = chatClientBuilder.build()

    @Bean
    fun ingest(
        vectorStore: VectorStore,
        textSplitter: TokenTextSplitter,
        chatClient: ChatClient,
        @Value("\${card-game.rag.documents-path}") documentsPath: String,
    ): Ingest {
        val gameNameExtractor = extractGameName(chatClient)

        val pipeline: (List<Path>) -> Int =
            ::readDocuments andThen
                chunkDocuments(textSplitter) andThen
                attachGameNames(gameNameExtractor) andThen
                ::assignDeterministicIds andThen
                storeDocuments(vectorStore)

        return Ingest {
            val files = listDocumentFiles(Path.of(documentsPath))
            val chunkCount = pipeline(files)
            IngestionResult(
                fileCount = files.size,
                chunkCount = chunkCount,
            )
        }
    }
}
