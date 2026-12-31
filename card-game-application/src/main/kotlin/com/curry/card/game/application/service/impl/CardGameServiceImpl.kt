package com.curry.card.game.application.service.impl

import com.curry.card.game.application.dto.CardGameAnswer
import com.curry.card.game.application.dto.CardGameQuestion
import com.curry.card.game.application.exception.CardGameNoAnswerException
import com.curry.card.game.application.service.CardGameService
import io.grpc.Status
import io.grpc.StatusRuntimeException
import io.qdrant.client.QdrantClient
import io.qdrant.client.WithPayloadSelectorFactory
import io.qdrant.client.WithVectorsSelectorFactory
import io.qdrant.client.grpc.Common.PointId
import io.qdrant.client.grpc.Points.ScrollPoints
import org.slf4j.LoggerFactory
import org.springframework.ai.chat.client.ChatClient
import org.springframework.ai.chat.client.advisor.vectorstore.QuestionAnswerAdvisor
import org.springframework.ai.vectorstore.SearchRequest
import org.springframework.ai.vectorstore.VectorStore
import org.springframework.beans.factory.annotation.Value
import org.springframework.stereotype.Service
import java.util.concurrent.ExecutionException

private const val GAME_NAME_METADATA_KEY = "gameName"
private const val SCROLL_PAGE_SIZE = 256

@Service
class CardGameServiceImpl(
    chatClientBuilder: ChatClient.Builder,
    vectorStore: VectorStore,
    @Value("\${card-game.rag.top-k:4}") topK: Int,
    private val qdrantClient: QdrantClient,
    @Value("\${spring.ai.vectorstore.qdrant.collection-name}") private val collectionName: String,
) : CardGameService {
    private val logger = LoggerFactory.getLogger(javaClass)

    private val chatClient: ChatClient = chatClientBuilder.build()

    private val questionAnswerAdvisor: QuestionAnswerAdvisor = QuestionAnswerAdvisor.builder(vectorStore)
        .searchRequest(SearchRequest.builder().topK(topK).build())
        .build()

    override fun askQuestion(question: CardGameQuestion): CardGameAnswer {
        logger.info("action=askQuestion - gameName={} question={}", question.cardGameName, question.question)

        return chatClient
            .prompt()
            .system("""
                You are an expert in answering card game related questions. 
                
                A user asked you about the game ${question.cardGameName}.
                
                Use only the provided context from the game's rulebook to answer the question.
                
                If the question isn't related to a card game, then respond with:1
                "I can only answer the questions which are related to the card games."
                If the answer isn't in the provided context, then respond with:
                "I dont' know the answer"
                
            """.trimIndent())
            .user(question.question)
            .advisors(questionAnswerAdvisor)
            .advisors { spec ->
                spec.param(QuestionAnswerAdvisor.FILTER_EXPRESSION, gameNameFilter(question.cardGameName))
            }
            .call()
            .entity(CardGameAnswer::class.java) ?: throw CardGameNoAnswerException("No answer from the LLM")
    }

    override fun getAllCardGames(): List<String> {
        logger.info("action=getAllCardGames collection={}", collectionName)

        val gameNames = mutableSetOf<String>()
        var offset: PointId? = null

        try {
            do {
                val request = ScrollPoints.newBuilder()
                    .setCollectionName(collectionName)
                    .setLimit(SCROLL_PAGE_SIZE)
                    .setWithPayload(WithPayloadSelectorFactory.include(listOf(GAME_NAME_METADATA_KEY)))
                    .setWithVectors(WithVectorsSelectorFactory.enable(false))
                    .apply {
                        offset?.let { setOffset(it) }
                    }
                    .build()

                val response = qdrantClient.scrollAsync(request).get()

                response.resultList.forEach { point ->
                    point.payloadMap[GAME_NAME_METADATA_KEY]
                        ?.takeIf { it.hasStringValue() }
                        ?.stringValue
                        ?.takeIf { it.isNotBlank() }
                        ?.let(gameNames::add)
                }

                offset = response.nextPageOffset.takeIf { response.hasNextPageOffset() }
            } while (offset != null)
        } catch (e: ExecutionException) {
            if (e.cause is StatusRuntimeException && (e.cause as StatusRuntimeException).status.code == Status.Code.NOT_FOUND) {
                logger.info("action=getAllCardGames collection={} not found, returning empty list", collectionName)
                return emptyList()
            }
            throw e
        }

        return gameNames.sorted()
    }
}

internal fun gameNameFilter(gameName: String): String =
    "gameName == '${escapeFilterValue(gameName)}'"

private fun escapeFilterValue(value: String): String =
    value.replace("\\", "\\\\").replace("'", "\\'")
