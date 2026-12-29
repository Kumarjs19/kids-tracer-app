package com.example.kidstracer.ui

/**
 * Finds how much smaller a page has to be drawn so that all of it is on the screen. A smaller page gets wider lines, so its height
 * changes with the size. That is why a size that was too big once is not tried again until the page itself changes.
 */
class Fitter(private val smallest: Float = SMALLEST) {
    private var tooBig = 2f
    private var last = Triple(0, 0, 0f)

    /** [height] is how high the page is before it is drawn with [scale], and [room] how much there is. Gives the scale to use next. */
    fun next(height: Int, room: Int, scale: Float): Float {
        if (height <= 0 || room <= 0) return scale
        if (last.third == scale && (last.first != height || last.second != room)) tooBig = 2f
        last = Triple(height, room, scale)
        val fits = (room.toFloat() / height).coerceIn(smallest, 1f)
        return when {
            height * scale > room + 1 -> { tooBig = scale; fits }
            fits > scale + 0.02f && fits < tooBig - 0.01f -> fits
            else -> scale
        }
    }

    companion object {
        /** Smaller than this is hard to read and to tap. Then the page scrolls. */
        const val SMALLEST = 0.7f
        /** For people who have chosen large letters on their phone. */
        const val SMALLEST_LARGE_TEXT = 0.9f
    }
}

/** How many answers stand next to each other, so that a question and all its answers fit on one screen. */
object AnswerRows {
    fun columns(options: List<String>, letterSize: Float = 1f): Int {
        val longest = (options.maxOfOrNull { it.length } ?: return 1) * letterSize
        return when {
            options.size == 3 && options.all { onePicture(it) || it.length * letterSize <= 2 } -> 3
            options.size % 2 == 0 && longest <= 8 -> 2
            else -> 1
        }
    }

    private fun onePicture(o: String) = o.isNotEmpty() && o.first().code > 0x2100 && o.none { it.isLetter() } && o.replace("\uFE0F", "").let { it.codePointCount(0, it.length) == 1 }
}
