package com.example.kidstracer.ui

/** Finds the emoji in a text that the app has its own picture for. A picture is named by its characters in hexadecimal: 1f431, 36-20e3. */
object PictureWords {
    /** [name] is null for ordinary letters. */
    data class Part(val text: String, val name: String?)

    private const val AS_PICTURE = 0xFE0F
    private const val JOINER = 0x200D

    fun split(text: String, names: Set<String>): List<Part> {
        val parts = ArrayList<Part>(); val plain = StringBuilder()
        var i = 0
        while (i < text.length) {
            val c = text.codePointAt(i); var end = i + Character.charCount(c); var name = c.toString(16)
            // Emoji of more than one character: a skin colour, or a number in a box.
            var look = end
            for (n in 0 until 2) {
                if (look < text.length && text.codePointAt(look) == AS_PICTURE) { look++; if (name in names) end = look }
                if (look >= text.length) break
                val next = text.codePointAt(look)
                if ("$name-${next.toString(16)}" !in names) break
                name += "-${next.toString(16)}"; look += Character.charCount(next); end = look
            }
            // Emoji joined into one, such as a family, are left to the phone.
            val joined = end < text.length && text.codePointAt(end) == JOINER || i > 0 && text[i - 1].code == JOINER
            if (name in names && !joined) {
                if (plain.isNotEmpty()) { parts += Part(plain.toString(), null); plain.clear() }
                parts += Part(text.substring(i, end), name)
            } else plain.append(text, i, end)
            i = end
        }
        if (plain.isNotEmpty()) parts += Part(plain.toString(), null)
        return parts
    }
}
