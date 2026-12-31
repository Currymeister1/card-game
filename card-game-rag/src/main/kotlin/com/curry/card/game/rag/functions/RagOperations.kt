package com.curry.card.game.rag.functions

import com.curry.card.game.rag.dto.IngestionResult

fun interface Ingest {
    operator fun invoke(): IngestionResult
}

