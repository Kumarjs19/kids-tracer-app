package com.example.kidstracer.features

import com.example.kidstracer.features.learning.Kannada
import com.example.kidstracer.features.learning.KannadaClipNames
import org.junit.Assert.*
import org.junit.Test
import java.io.File

class KannadaClipsTest {
    private val assets = listOf("src/main/assets", "app/src/main/assets", "/home/user/kids-tracer-app/app/src/main/assets").map(::File).first { it.isDirectory }

    @Test fun everyLetterAndWordOfTheLessonsHasItsClipAndNothingElseIsThere() {
        val items = Kannada.parse(File(assets, "kannada.json").readText()).items
        val texts = items.flatMap { listOf(it.say, it.word, it.clueSaid.second) }.filter { it.isNotBlank() }
        val want = texts.flatMap(KannadaClipNames::parts).map(KannadaClipNames::name).toSet()
        val here = File(assets, "kannada_voice").listFiles()!!.filter { it.extension == "ogg" }
        assertEquals(want, here.map { it.nameWithoutExtension }.toSet())
        assertTrue(here.all { it.length() in 2_000..40_000 && String(it.readBytes().copyOf(4)) == "OggS" })
        assertEquals(listOf("ಕ", "ಕಪ್ಪೆ"), KannadaClipNames.parts("ಕ. ಕಪ್ಪೆ")); assertEquals("05", KannadaClipNames.name("ಅ"))
    }
}
