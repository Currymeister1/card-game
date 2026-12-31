package com.curry.card.game.application.controller

import com.curry.card.game.application.dto.CardGameAnswer
import com.curry.card.game.application.dto.CardGameQuestion
import com.curry.card.game.application.service.CardGameService
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

@RestController
@RequestMapping("/api/card-game")
class CardGameController(
    private val cardGameService: CardGameService
) {

    @PostMapping("/ask")
    fun ask(@RequestBody question: CardGameQuestion): ResponseEntity<CardGameAnswer> =
        ResponseEntity.ok(cardGameService.askQuestion(question))

    @GetMapping
    fun getAllCardGames(): ResponseEntity<List<String>> =
        ResponseEntity.ok(cardGameService.getAllCardGames())
}