package com.example.kidstracer.ui

import android.content.Context
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.material3.LocalTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.em
import androidx.compose.material3.Text as PlainText

/** The app's pictures for emoji, in assets/pictures: Fluent Emoji by Microsoft, MIT licence. They look the same on every phone. */
object Pictures {
    private const val FOLDER = "pictures"
    private var found: Set<String>? = null
    private val cache = LruCache<String, ImageBitmap>(80)

    fun names(context: Context): Set<String> = found ?: context.assets.list(FOLDER).orEmpty().filter { it.endsWith(".webp") }.map { it.removeSuffix(".webp") }.toSet().also { found = it }

    fun of(context: Context, name: String): ImageBitmap? = cache.get(name)
        ?: runCatching { context.assets.open("$FOLDER/$name.webp").use { BitmapFactory.decodeStream(it) }.asImageBitmap() }.getOrNull()?.also { cache.put(name, it) }
}

/**
 * Text as everywhere, but emoji are drawn with the app's own [Pictures]. The words themselves do not change,
 * so a screen reader and the tests still find the emoji in them. Files use it by importing this Text by name.
 */
@Composable
fun Text(
    text: String, modifier: Modifier = Modifier, color: Color = Color.Unspecified, fontSize: TextUnit = TextUnit.Unspecified, fontWeight: FontWeight? = null,
    textAlign: TextAlign? = null, lineHeight: TextUnit = TextUnit.Unspecified, overflow: TextOverflow = TextOverflow.Clip, softWrap: Boolean = true,
    maxLines: Int = Int.MAX_VALUE, minLines: Int = 1, onTextLayout: (TextLayoutResult) -> Unit = {}, style: TextStyle = LocalTextStyle.current,
) {
    val context = LocalContext.current
    val parts = remember(text) { PictureWords.split(sumsWhole(text), Pictures.names(context)) }
    if (parts.none { it.name != null }) PlainText(sumsWhole(text), modifier, color, fontSize, fontWeight = fontWeight, textAlign = textAlign, lineHeight = lineHeight, overflow = overflow, softWrap = softWrap, maxLines = maxLines, minLines = minLines, onTextLayout = onTextLayout, style = style)
    else {
        val drawn = remember(parts) { buildAnnotatedString { parts.forEach { if (it.name == null) append(it.text) else appendInlineContent(it.name, it.text) } } }
        val pictures = remember(parts) {
            parts.mapNotNull { it.name }.distinct().associateWith { name ->
                InlineTextContent(Placeholder(SIZE.em, SIZE.em, PlaceholderVerticalAlign.TextCenter)) {
                    Pictures.of(context, name)?.let { Image(it, null, Modifier.fillMaxSize().clearAndSetSemantics { }) }
                }
            }
        }
        PlainText(drawn, modifier, color, fontSize, fontWeight = fontWeight, textAlign = textAlign, lineHeight = lineHeight, overflow = overflow, softWrap = softWrap, maxLines = maxLines, minLines = minLines, inlineContent = pictures, onTextLayout = onTextLayout, style = style)
    }
}

/** As wide as an emoji of the phone. */
private const val SIZE = 1.17f
