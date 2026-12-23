package com.pulse.bluetoothdisable.cover.calendar

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration

/** Styles are metadata; the text remains unchanged for search, sharing, and secret entry. */
internal fun calendarStyledBody(text: String, spans: List<CalendarTextSpan>, tagColor: Color): AnnotatedString =
    buildAnnotatedString {
        append(text)
        CalendarTextStyles.valid(spans, text.length).forEach { span ->
            val style = when (span.style) {
                "bold" -> SpanStyle(fontWeight = FontWeight.Bold)
                "italic" -> SpanStyle(fontStyle = FontStyle.Italic)
                "link" -> SpanStyle(color = tagColor, textDecoration = TextDecoration.Underline)
                "underline" -> SpanStyle(textDecoration = TextDecoration.Underline)
                "strike" -> SpanStyle(textDecoration = TextDecoration.LineThrough)
                else -> return@forEach
            }
            addStyle(style, span.start, span.end)
        }
        Regex("#[\\p{L}\\p{N}_]+").findAll(text).forEach { tag ->
            addStyle(SpanStyle(color = tagColor), tag.range.first, tag.range.last + 1)
        }
    }
