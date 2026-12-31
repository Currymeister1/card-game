package com.curry.card.game.application.controller

import com.curry.card.game.application.service.CardGameService
import org.junit.jupiter.api.Test
import org.mockito.Mockito
import org.springframework.http.HttpStatus
import kotlin.test.assertEquals

class CardGameControllerTest {

    @Test
    fun `returns all card games`() {
        val cardGameService = Mockito.mock(CardGameService::class.java)
        Mockito.`when`(cardGameService.getAllCardGames()).thenReturn(listOf("Ark Nova", "Catan"))
        val controller = CardGameController(cardGameService)

        val response = controller.getAllCardGames()

        assertEquals(HttpStatus.OK, response.statusCode)
        assertEquals(listOf("Ark Nova", "Catan"), response.body)
    }
}
