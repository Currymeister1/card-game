package com.curry.card.game.rag.controller

import com.curry.card.game.rag.dto.IngestionResult
import com.curry.card.game.rag.functions.Ingest
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

@RestController
@RequestMapping("/api/card-game/rag")
class RagController(
    private val ingest: Ingest
) {

    @PostMapping("/ingest")
    fun ingestDocuments(): ResponseEntity<IngestionResult> =
        ResponseEntity.ok(ingest())
}
