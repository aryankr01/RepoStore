package com.repostore.app.data.reading

import kotlinx.serialization.json.*
import okhttp3.HttpUrl.Companion.toHttpUrl

internal fun books(term:String) = "https://gutendex.com/books/".toHttpUrl().newBuilder()
    .addQueryParameter("copyright","false").addQueryParameter("mime_type","text/html")
    .apply { if(term.isNotBlank()) addQueryParameter("search",term) }.build()

internal fun parseBooks(data:String):List<Reading> {
    val results = Json.parseToJsonElement(data).jsonObject.getValue("results").jsonArray
    return results.mapNotNull {
        val book = it.jsonObject
        if (book["copyright"]?.jsonPrimitive?.booleanOrNull!=false) return@mapNotNull null
        val id = book["id"]?.jsonPrimitive?.intOrNull?.takeIf { it>0 } ?: return@mapNotNull null
        val title = book["title"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
        val authors = book["authors"]?.jsonArray.orEmpty().mapNotNull { author ->
            author.jsonObject["name"]?.jsonPrimitive?.contentOrNull
        }
        Reading(title,authors.joinToString().ifEmpty { "Project Gutenberg" },
            "https://www.gutenberg.org/ebooks/$id")
    }.distinctBy { it.url }
}

// Gutendex has no published numeric quota. Use a single conservative request stream.
internal val bookSource = ReadingSource(3100,::books,::parseBooks)
