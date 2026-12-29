package com.example.kidstracer

import com.example.kidstracer.ui.PictureWords
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class PictureWordsTest {
    private val main = listOf("src/main", "app/src/main").map(::File).first { it.isDirectory }
    private val names = File(main, "assets/pictures").list()!!.filter { it.endsWith(".webp") }.map { it.removeSuffix(".webp") }.toSet()

    @Test fun emojiBecomePicturesAndTheWordsStayWhole() {
        assertEquals(listOf("The cat " to null, "🐱" to "1f431", " " to null, "🛏️" to "1f6cf", "!" to null), PictureWords.split("The cat 🐱 🛏️!", names).map { it.text to it.name })
        assertEquals(listOf("3️⃣" to "33-20e3"), PictureWords.split("3️⃣", names).map { it.text to it.name })
        assertEquals("a number stays a number", listOf("36 + 3" to null), PictureWords.split("36 + 3", names).map { it.text to it.name })
        assertEquals("a joined family is left alone", listOf(null), PictureWords.split("👨‍👧", names).map { it.name }.distinct())
        for (t in listOf("", "ಆನೆ 🐘", "🍎🍎 🍎", "⭐ Yes! ✔")) assertEquals(t, PictureWords.split(t, names).joinToString("") { it.text })
    }

    /** Pictures of two kinds beside each other look careless, and an old phone cannot show new emoji at all. */
    @Test fun everyPictureInTheLessonsIsTheAppsOwn() {
        val emoji = Regex("\"(?:emoji|pictures?)\": \"([^\"]+)\"")
        val missing = File(main, "assets").listFiles()!!.filter { it.extension == "json" }.flatMap { f -> emoji.findAll(f.readText()).map { it.groupValues[1] }.toList() }.distinct()
            .filter { e -> PictureWords.split(e, names).any { it.name == null && it.text.isNotBlank() } }
        assertTrue("no picture for $missing", missing.isEmpty())
    }
}
