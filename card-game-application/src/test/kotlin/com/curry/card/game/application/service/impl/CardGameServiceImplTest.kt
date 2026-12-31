package com.curry.card.game.application.service.impl

import com.curry.card.game.application.dto.CardGameQuestion
import com.google.common.util.concurrent.Futures
import io.grpc.Status
import io.qdrant.client.QdrantClient
import io.qdrant.client.ValueFactory
import io.qdrant.client.grpc.Common
import io.qdrant.client.grpc.Points
import org.junit.jupiter.api.Test
import org.mockito.Mockito
import org.springframework.ai.chat.client.ChatClient
import org.springframework.ai.chat.messages.AssistantMessage
import org.springframework.ai.chat.model.ChatModel
import org.springframework.ai.chat.model.ChatResponse
import org.springframework.ai.chat.model.Generation
import org.springframework.ai.chat.prompt.Prompt
import org.springframework.ai.document.Document
import org.springframework.ai.vectorstore.SearchRequest
import org.springframework.ai.vectorstore.VectorStore
import org.springframework.ai.vectorstore.filter.Filter
import org.springframework.ai.vectorstore.filter.FilterExpressionTextParser
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

class CardGameServiceImplTest {

    @Test
    fun `filters retrieved documents by game name`() {
        val vectorStore = CapturingVectorStore()
        val chatModel = StaticChatModel("""{"cardGameName":"Catan","answer":"Trade wood for sheep."}""")
        val service = CardGameServiceImpl(
            ChatClient.builder(chatModel),
            vectorStore,
            4,
            Mockito.mock(QdrantClient::class.java),
            "card-game",
        )

        val answer = service.askQuestion(CardGameQuestion("How do I trade?", "Catan's \"Game\""))

        assertEquals("Trade wood for sheep.", answer.answer)
        val request = assertNotNull(vectorStore.lastRequest)
        assertEquals(4, request.topK)
        val filter = assertNotNull(request.filterExpression)
        val filterValue = (filter.right() as Filter.Value).value()
        assertEquals("Catan's \"Game\"", filterValue)
    }

    @Test
    fun `builds a filter expression that round-trips values containing quotes and backslashes`() {
        val gameName = "Catan's \"Game\" \\ rules"

        val parsed = FilterExpressionTextParser().parse(gameNameFilter(gameName))

        val filterValue = (parsed.right() as Filter.Value).value()
        assertEquals(gameName, filterValue)
    }

    @Test
    fun `returns unique sorted game names across scroll pages`() {
        val qdrantClient = Mockito.mock(QdrantClient::class.java)
        val firstOffset = pointId("first-page")
        val firstPage = Points.ScrollResponse.newBuilder()
            .addResult(point("Catan"))
            .addResult(point("Uno"))
            .addResult(point("Catan"))
            .setNextPageOffset(firstOffset)
            .build()
        val secondPage = Points.ScrollResponse.newBuilder()
            .addResult(point("Ark Nova"))
            .addResult(point("Uno"))
            .addResult(Points.RetrievedPoint.newBuilder()
                .setId(pointId("blank"))
                .putPayload("gameName", ValueFactory.value(" "))
                .build())
            .addResult(Points.RetrievedPoint.newBuilder().setId(pointId("missing")).build())
            .build()

        Mockito.`when`(qdrantClient.scrollAsync(Mockito.any(Points.ScrollPoints::class.java)))
            .thenReturn(Futures.immediateFuture(firstPage))
            .thenReturn(Futures.immediateFuture(secondPage))

        val service = CardGameServiceImpl(
            ChatClient.builder(StaticChatModel("{}")),
            CapturingVectorStore(),
            4,
            qdrantClient,
            "card-game",
        )

        val gameNames = service.getAllCardGames()

        assertEquals(listOf("Ark Nova", "Catan", "Uno"), gameNames)
        val requests = Mockito.mockingDetails(qdrantClient).invocations
            .filter { it.method.name == "scrollAsync" }
            .map { it.getArgument<Points.ScrollPoints>(0) }
        assertEquals(2, requests.size)
        assertEquals("card-game", requests[0].collectionName)
        assertEquals(false, requests[0].hasOffset())
        assertEquals(firstOffset, requests[1].offset)
        assertEquals(listOf("gameName"), requests[0].withPayload.include.fieldsList)
    }

    @Test
    fun `returns an empty list when the collection does not exist`() {
        val qdrantClient = Mockito.mock(QdrantClient::class.java)
        val notFound = Status.NOT_FOUND.withDescription("Collection not found").asRuntimeException()
        Mockito.`when`(qdrantClient.scrollAsync(Mockito.any(Points.ScrollPoints::class.java)))
            .thenReturn(Futures.immediateFailedFuture(notFound))

        val service = CardGameServiceImpl(
            ChatClient.builder(StaticChatModel("{}")),
            CapturingVectorStore(),
            4,
            qdrantClient,
            "card-game",
        )

        assertEquals(emptyList(), service.getAllCardGames())
    }
}

private fun pointId(uuid: String): Common.PointId =
    Common.PointId.newBuilder().setUuid(uuid).build()

private fun point(gameName: String): Points.RetrievedPoint =
    Points.RetrievedPoint.newBuilder()
        .setId(pointId(gameName))
        .putPayload("gameName", ValueFactory.value(gameName))
        .build()

private class StaticChatModel(private val content: String) : ChatModel {
    override fun call(prompt: Prompt): ChatResponse =
        ChatResponse(listOf(Generation(AssistantMessage(content))))
}

private class CapturingVectorStore : VectorStore {
    var lastRequest: SearchRequest? = null
        private set

    override fun add(documents: List<Document>) = Unit

    override fun delete(idList: List<String>) = Unit

    override fun delete(filterExpression: Filter.Expression) = Unit

    override fun similaritySearch(request: SearchRequest): List<Document> {
        lastRequest = request
        return listOf(Document("Shuffle the deck and deal seven cards to each player."))
    }
}
