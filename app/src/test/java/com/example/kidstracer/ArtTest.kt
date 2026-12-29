package com.example.kidstracer

import com.example.kidstracer.features.learning.Content
import com.example.kidstracer.features.worksheet.data.StrokePath
import com.example.kidstracer.ui.DesignTokens
import com.example.kidstracer.ui.art.Light
import com.example.kidstracer.ui.art.Owl
import com.example.kidstracer.ui.art.Scenery
import com.example.kidstracer.ui.art.StoryArt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ArtTest {
    @Test fun theOwlStaysInItsSquareWhateverItDoes() {
        for (mood in Owl.Mood.values()) for (blink in listOf(0f, .5f, 1f)) for (wings in listOf(0f, .3f, .6f, 1f)) {
            val marks = Owl.draw(mood, blink, wings)
            // The wings may reach out a little, since nothing is cut off there.
            for (p in marks.flatMap { StrokePath.flatten(it.path) }) assertTrue("$mood $blink $wings $p", p.x in -25f..125f && p.y in 0f..100f)
        }
        // A spring swings past its goal: that must not break the drawing.
        Owl.draw(Owl.Mood.CHEER, -0.1f, 1.2f)
    }

    @Test fun moodsLookDifferent() {
        assertNotEquals(Owl.draw(Owl.Mood.HAPPY), Owl.draw(Owl.Mood.THINK))
        assertNotEquals(Owl.draw(Owl.Mood.HAPPY), Owl.draw(Owl.Mood.CHEER))
        assertNotEquals(Owl.draw(Owl.Mood.HAPPY), Owl.draw(Owl.Mood.HAPPY, blink = 1f))
    }

    @Test fun everySceneryFillsItsSpaceAndTheTitleCanBeReadOnTheHomeSky() {
        for (place in Scenery.Place.values()) {
            val first = StrokePath.flatten(Scenery.draw(place).first().path)
            assertTrue(first.minOf { it.x } == 0f && first.maxOf { it.x } == 100f && first.maxOf { it.y } == 60f)
        }
        for (light in Light.values()) assertTrue("$light", DesignTokens.contrast(if (light.dark) 0xFFFFFF else DesignTokens.SLATE, Scenery.skyTop(Scenery.Place.HOME, light)) >= 4.5)
        assertEquals(listOf(Light.NIGHT, Light.DAY, Light.DAY, Light.EVENING, Light.NIGHT), listOf(5, 6, 16, 18, 19).map(Light::at))
        // What stands beside a trail stays in its square.
        for (p in Scenery.Prop.values()) for (q in Scenery.prop(p).flatMap { StrokePath.flatten(it.path) }) assertTrue("$p $q", q.x in -1f..41f && q.y in -1f..41f)
        assertTrue(DesignTokens.contrast(DesignTokens.SLATE, 0xFFFFFF) >= 4.5)
    }

    private val content = Content.parse(listOf("src/main/assets/learning_journeys.json", "app/src/main/assets/learning_journeys.json").map(::File).first { it.exists() }.readText())
    private val stories = content.journeys.flatMap { it.items }.mapNotNull { it.story }

    @Test fun everyLineOfEveryStoryHasAPictureInsideTheScene() {
        val sentences = content.journeys.flatMap { it.items }.filter { it.sentence != null }.map { listOf(it.symbol) }
        assertEquals(20, sentences.size)
        for (lines in stories.map { it.lines } + sentences) StoryArt.of(lines).zip(lines).forEach { (p, line) ->
            assertNotNull(line, p)
            assertTrue(line, p!!.who.isNotEmpty())
            for (q in (p.back + p.who + p.front).flatMap { StrokePath.flatten(it.path) }) assertTrue("$line $q", q.x in 0f..100f && q.y in 0f..60f)
            assertEquals(line, " run" in line, p.runs)
        }
    }

    @Test fun differentLinesLookDifferent() {
        fun look(l: String) = StoryArt.of(l)!!.let { it.back + it.who + it.front }
        for ((a, b) in listOf(
            "The hen is on the bus." to "The hen is in the bus.", "The hen is in the bus." to "The hen is not in the bus.",
            "The pig is sad." to "The pig is not sad!", "The man is wet!" to "The man is sad.", "The cat is in the sun." to "The cat is not in the sun.",
            "The man is in the cab." to "The man is in a red cab.",
        )) assertNotEquals(a, look(a), look(b))
    }

    @Test fun aRedCabStaysRedInTheNextLine() {
        val (first, second) = StoryArt.of(listOf("The pig is in a red cab.", "The pig is in the cab."))
        assertEquals(first!!.front, second!!.front)
        assertNotEquals(first.front, StoryArt.of("The pig is in the cab.")!!.front)
    }

    @Test fun aLineItDoesNotUnderstandGetsNoPicture() {
        for (l in listOf("", "The cat is in the zoo.", "The cat is big.", "The bed can run.", "The mug has a cat.", "Pip and Pop run.", "The cat has the dog.")) assertNull(l, StoryArt.of(l))
    }
}
