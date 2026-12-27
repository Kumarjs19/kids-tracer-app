package com.example.kidstracer.features.mathteacher

import com.example.kidstracer.features.mathteacher.data.AnswerKind
import com.example.kidstracer.features.mathteacher.data.MathResponseParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MathResponseParserTest {
    @Test fun parsesAnswer() {
        val a = MathResponseParser.parse(
            """{"kind":"answer","language":"en","spoken_text":"The answer is eight.","answer_text":"eight",
               "expression":"5+3","result":8,"remainder":null,"steps":["a","b"],
               "context":{"expression":"5+3"},"source":"rules"}"""
        )
        assertEquals(AnswerKind.ANSWER, a.kind)
        assertEquals(8, a.result); assertNull(a.remainder)
        assertEquals("5+3", a.expression); assertEquals("5+3", a.contextExpression)
        assertEquals(listOf("a", "b"), a.steps)
    }

    @Test fun parsesRedirectWithoutNumbers() {
        val a = MathResponseParser.parse("""{"kind":"redirect","language":"kn","spoken_text":"ಗಣಿತ","steps":[]}""")
        assertEquals(AnswerKind.REDIRECT, a.kind); assertNull(a.expression); assertNull(a.contextExpression)
    }

    @Test fun parsesKannadaText() {
        val a = MathResponseParser.parse("""{"kind":"number","spoken_text":"ಏಳರ ನಂತರ ಎಂಟು ಬರುತ್ತದೆ.","answer_text":"ಎಂಟು"}""")
        assertEquals("ಎಂಟು", a.answerText)
    }

    @Test(expected = IllegalArgumentException::class) fun rejectsUnknownKind() {
        MathResponseParser.parse("""{"kind":"chat","spoken_text":"hi"}""")
    }

    @Test(expected = IllegalArgumentException::class) fun rejectsEmptySpeech() {
        MathResponseParser.parse("""{"kind":"answer","spoken_text":"  "}""")
    }

    @Test(expected = Exception::class) fun rejectsGarbage() { MathResponseParser.parse("<html>") }
}
