package com.curry.card.game.application.service

import com.curry.card.game.application.dto.CardGameAnswer
import com.curry.card.game.application.dto.CardGameQuestion

interface CardGameService {
    fun askQuestion(question: CardGameQuestion): CardGameAnswer
    fun getAllCardGames(): List<String>
}