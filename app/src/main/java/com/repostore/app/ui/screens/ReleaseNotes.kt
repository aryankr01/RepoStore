package com.repostore.app.ui.screens

import androidx.compose.ui.text.*
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.sp

private val heading = Regex("""^(#{1,6})\s+(.+)""")
private val bullet = Regex("""^(\s*)[-+*]\s+""")
private val inline = Regex("""\x60[^\x60]+\x60|\*\*[^*]+\*\*|__[^_]+__|\*[^*]+\*|~~[^~]+~~|\[([^\]]+)]\((https?://[^\s)]+)\)""")

// Parse release-note blocks separately so code examples keep their literal Markdown.
fun releaseNotes(markdown: String): AnnotatedString = buildAnnotatedString {
    var fenced = false
    var first = true
    for (line in markdown.lineSequence()) {
        if (line.trimStart().startsWith("```")) {
            fenced = !fenced
            continue
        }
        if (!first) append('\n')
        first = false
        if (fenced) {
            withStyle(SpanStyle(fontWeight=FontWeight.SemiBold)) { append(line) }
            continue
        }
        val title = heading.matchEntire(line.trimStart())
        val start = length
        val body = title?.groupValues?.get(2) ?: line.replaceFirst(bullet, "$1• ")
        var cursor = 0
        for (match in inline.findAll(body)) {
            append(body.substring(cursor, match.range.first))
            val token = match.value
            when {
                token.startsWith("[") -> withLink(LinkAnnotation.Url(match.groupValues[2])) {
                    withStyle(SpanStyle(textDecoration=TextDecoration.Underline)) { append(match.groupValues[1]) }
                }
                token.startsWith("`") -> withStyle(SpanStyle(fontWeight=FontWeight.SemiBold)) { append(token.drop(1).dropLast(1)) }
                token.startsWith("~~") -> withStyle(SpanStyle(textDecoration=TextDecoration.LineThrough)) { append(token.drop(2).dropLast(2)) }
                token.startsWith("**") || token.startsWith("__") ->
                    withStyle(SpanStyle(fontWeight=FontWeight.Bold)) { append(token.drop(2).dropLast(2)) }
                else -> withStyle(SpanStyle(fontStyle=FontStyle.Italic)) { append(token.drop(1).dropLast(1)) }
            }
            cursor = match.range.last + 1
        }
        append(body.substring(cursor))
        if (title != null) addStyle(SpanStyle(fontWeight=FontWeight.Bold,
            fontSize=if (title.groupValues[1].length <= 2) 20.sp else 16.sp), start, length)
    }
}
