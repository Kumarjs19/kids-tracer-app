package com.example.kidstracer.features.learning

/** How a Kannada text is cut into clips and what each clip's file is called. */
object KannadaClipNames {
    /** One clip for each letter or word: "ಕ. ಕಪ್ಪೆ" is two. */
    fun parts(text: String): List<String> = text.split('.', ' ', '?', '!', ',').filter { it.isNotBlank() }

    /** The places of the letters in the Kannada block of Unicode, so that a file name is plain on every system. */
    fun name(part: String): String = part.map { "%02x".format(it.code - 0x0C80) }.joinToString("")
}
