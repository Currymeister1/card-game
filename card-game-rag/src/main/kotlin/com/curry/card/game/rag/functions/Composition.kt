package com.curry.card.game.rag.functions

infix fun <A, B, C> ((A) -> B).andThen(next: (B) -> C): (A) -> C = { value -> next(this(value)) }
