package com.curry.card.game.application.service.impl

import com.curry.card.game.application.dto.CardGameAnswer
import com.curry.card.game.application.dto.CardGameQuestion
import com.curry.card.game.application.exception.CardGameNoAnswerException
import com.curry.card.game.application.service.CardGameService
import org.slf4j.LoggerFactory
import org.springframework.ai.chat.client.ChatClient
import org.springframework.stereotype.Service

@Service
class CardGameServiceImpl(
    chatClientBuilder: ChatClient.Builder
) : CardGameService {
    private val logger = LoggerFactory.getLogger(javaClass)

    private val chatClient: ChatClient = chatClientBuilder.build()

    override fun askQuestion(question: CardGameQuestion): CardGameAnswer {
        logger.info("action=askQuestion - gameName={} question={}", question.cardGameName, question.question)

        return chatClient
            .prompt()
            .system("""
                You are an expert in answering card game related questions. 
                
                A user asked you about the game ${question.cardGameName}
                
                If the question isn't related to a card game, then respond with:
                "I can only answer the questions which are related to the card games."
                If you don't know the answer regarding a card game, then respond with:
                "I dont' know the answer"
                
            """.trimIndent())
            .user(question.question)
            .call()
            .entity(CardGameAnswer::class.java) ?: throw CardGameNoAnswerException("No answer from the LLM")
    }
}