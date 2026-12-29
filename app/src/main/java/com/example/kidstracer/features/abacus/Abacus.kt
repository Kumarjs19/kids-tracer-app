package com.example.kidstracer.features.abacus

import kotlin.random.Random

enum class AbacusKind(val label: String) {
    /** Rods of 10 beads; beads slid to the right are counted. Teaches ones, tens, hundreds. */
    COUNTING_FRAME("Counting frame"),

    /** Japanese soroban: per rod 1 "heaven" bead worth 5 and 4 "earth" beads worth 1. */
    SOROBAN("Soroban"),
}

/**
 * Pure model of an abacus. Rod 0 is the highest place (e.g. tens), the last rod is ones.
 *
 * Counting frame, bead positions 0..9 are numbered from the left; counted beads are the
 * right-most ones. Soroban earth beads are numbered 0..3 from the beam outwards; counted
 * earth beads are the ones touching the beam. Heaven bead is counted when pushed to the beam.
 */
class Abacus(val kind: AbacusKind, val rods: Int) {
    private val frame = IntArray(rods)           // counted beads per rod, 0..10
    private val heaven = BooleanArray(rods)       // soroban heaven bead counted?
    private val earth = IntArray(rods)           // soroban counted earth beads, 0..4

    init { require(rods in 1..4) }

    fun frameCount(rod: Int) = frame[rod]
    fun heavenDown(rod: Int) = heaven[rod]
    fun earthUp(rod: Int) = earth[rod]

    /** Digit value of one rod (counting frame: 0..10, soroban: 0..9). */
    fun rodValue(rod: Int): Int = when (kind) {
        AbacusKind.COUNTING_FRAME -> frame[rod]
        AbacusKind.SOROBAN -> (if (heaven[rod]) 5 else 0) + earth[rod]
    }

    fun placeValue(rod: Int): Int {
        var p = 1
        repeat(rods - 1 - rod) { p *= 10 }
        return p
    }

    val value: Int get() = (0 until rods).sumOf { rodValue(it) * placeValue(it) }

    val maxValue: Int get() = placeValue(0) * 10 - 1

    /** Counting frame: tap bead at [position] (0..9 from the left) on [rod]. */
    fun tapFrameBead(rod: Int, position: Int) {
        check(kind == AbacusKind.COUNTING_FRAME)
        val c = frame[rod]
        frame[rod] = if (position < 10 - c) 10 - position else 9 - position
    }

    /** Counting frame: slides one more bead over on [rod]. A full rod stays full. */
    fun addBead(rod: Int) {
        check(kind == AbacusKind.COUNTING_FRAME)
        if (frame[rod] < 10) frame[rod]++
    }

    fun tapHeaven(rod: Int) {
        check(kind == AbacusKind.SOROBAN)
        heaven[rod] = !heaven[rod]
    }

    /** Soroban: tap earth bead [position] (0 = nearest the beam). */
    fun tapEarthBead(rod: Int, position: Int) {
        check(kind == AbacusKind.SOROBAN)
        val e = earth[rod]
        earth[rod] = if (position < e) position else position + 1
    }

    fun clear() {
        frame.fill(0); heaven.fill(false); earth.fill(0)
    }

    /** Shows [n] using the fewest beads (no rod above 9). */
    fun setValue(n: Int) {
        require(n in 0..maxValue) { "value $n does not fit on $rods rods" }
        clear()
        var rest = n
        for (rod in 0 until rods) {
            val d = rest / placeValue(rod)
            rest %= placeValue(rod)
            when (kind) {
                AbacusKind.COUNTING_FRAME -> frame[rod] = d
                AbacusKind.SOROBAN -> { heaven[rod] = d >= 5; earth[rod] = d % 5 }
            }
        }
    }
}

enum class ChallengeKind { MAKE, READ }

/** "Make 47 on the abacus" or "What number is shown?". */
class AbacusChallenge(val kind: ChallengeKind, val target: Int) {
    fun isMade(abacus: Abacus) = kind == ChallengeKind.MAKE && abacus.value == target
    fun isReadCorrect(answer: Int?) = kind == ChallengeKind.READ && answer == target

    companion object {
        /** [max] is the largest number to ask for; never asks for 0. */
        fun random(kind: ChallengeKind, max: Int, rng: Random = Random.Default) =
            AbacusChallenge(kind, rng.nextInt(1, max + 1))
    }
}
