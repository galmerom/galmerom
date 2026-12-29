package com.galmerom.botbekalut.domain

import java.net.URI

private data class SnippetPiece(val plain: String, val url: String?)

fun isXLink(url: String): Boolean {
    val host = runCatching { URI(url).host }.getOrNull()?.lowercase() ?: return false
    val bare = host.removePrefix("www.")
    return bare == "x.com" || bare == "twitter.com" || bare.endsWith(".x.com") || bare.endsWith(".twitter.com")
}

fun isInvestingLink(url: String): Boolean {
    val host = runCatching { URI(url).host }.getOrNull()?.lowercase() ?: return false
    return host == "investing.com" || host.endsWith(".investing.com")
}

fun isHttpUrl(url: String): Boolean {
    val scheme = runCatching { URI(url).scheme }.getOrNull()?.lowercase() ?: return false
    return scheme == "https" || scheme == "http"
}

/**
 * Turns the plain text the user selected into a snippet that keeps each link as `[text](url)`.
 * [selectedPlain] is the rendered label text (no URL). A snippet that already contains a
 * markdown link is returned unchanged.
 */
fun snippetWithLinks(markdown: String, selectedPlain: String): String {
    val selected = selectedPlain.replace("\r\n", "\n").trim()
    if (selected.isEmpty()) return ""
    if ("](http" in selected) return selected
    val pieces = snippetPieces(markdown)
    val plain = buildString(pieces.sumOf { it.plain.length }) {
        pieces.forEach { append(it.plain) }
    }
    val start = plain.indexOf(selected)
    if (start < 0) return expandSnippetLabels(pieces, selected)
    return sliceSnippet(pieces, start, start + selected.length).trim().ifBlank { selected }
}

private fun snippetPieces(markdown: String): List<SnippetPiece> {
    val pieces = mutableListOf<SnippetPiece>()
    parseMarkdown(markdown).forEach { block ->
        val blockPieces = mutableListOf<SnippetPiece>()
        when (block) {
            is Block.Paragraph -> collectSnippetInlines(block.inlines, blockPieces)
            is Block.Heading -> collectSnippetInlines(block.inlines, blockPieces)
            is Block.Quote -> collectSnippetInlines(block.inlines, blockPieces)
            is Block.BulletList -> block.items.forEachIndexed { index, item ->
                if (index > 0) snippetNewline(blockPieces)
                collectSnippetInlines(item.inlines, blockPieces)
            }
            is Block.Callout -> collectSnippetInlines(block.inlines, blockPieces)
            is Block.MutedCaption -> collectSnippetInlines(block.inlines, blockPieces)
            is Block.Details -> {
                collectSnippetInlines(block.title, blockPieces)
                if (block.bodyMarkdown.isNotBlank()) {
                    snippetNewline(blockPieces)
                    blockPieces += SnippetPiece(stripGlossarySyntax(block.bodyMarkdown), null)
                }
            }
            is Block.Metrics -> block.cells.forEach { cell ->
                blockPieces += SnippetPiece("${cell.label} ${cell.value}", null)
            }
            is Block.KeyValue -> block.pairs.forEach { (key, value) ->
                blockPieces += SnippetPiece("$key: $value", null)
            }
            is Block.ImageCarousel -> block.images.forEach { (alt, url) ->
                blockPieces += SnippetPiece(alt.ifBlank { url }, url)
            }
            is Block.Code -> if (block.text.isNotEmpty()) blockPieces += SnippetPiece(block.text, null)
            is Block.Table -> block.rows.forEachIndexed { rowIndex, row ->
                row.forEachIndexed { column, cell ->
                    if (rowIndex > 0 || column > 0) snippetNewline(blockPieces)
                    collectSnippetInlines(parseInlines(cell), blockPieces)
                }
            }
            is Block.Image, Block.Rule -> Unit
        }
        if (blockPieces.isEmpty()) return@forEach
        if (pieces.isNotEmpty()) snippetNewline(pieces)
        pieces += blockPieces
    }
    return pieces
}

private fun snippetNewline(into: MutableList<SnippetPiece>) {
    if (into.isNotEmpty() && !into.last().plain.endsWith("\n")) into += SnippetPiece("\n", null)
}

private fun collectSnippetInlines(inlines: List<Inline>, into: MutableList<SnippetPiece>) {
    inlines.forEach { inline ->
        when (inline) {
            is Inline.Text -> if (inline.value.isNotEmpty()) into += SnippetPiece(inline.value, null)
            is Inline.Code -> if (inline.value.isNotEmpty()) into += SnippetPiece(inline.value, null)
            Inline.LineBreak -> into += SnippetPiece("\n", null)
            is Inline.Style -> collectSnippetInlines(inline.children, into)
            is Inline.Link -> {
                val label = inlineDirectionSource(inline.children)
                if (label.isEmpty()) return@forEach
                val url = inline.url.takeIf { it.isNotBlank() && it != label }
                into += SnippetPiece(label, url)
            }
            is Inline.Badge -> collectSnippetInlines(inline.children, into)
            is Inline.ProgressInline -> into += SnippetPiece(inline.label, null)
            is Inline.RatingInline -> into += SnippetPiece("${inline.score}/${inline.outOf}", null)
            is Inline.CopyInline -> into += SnippetPiece(inline.text, null)
            is Inline.Glossary -> collectSnippetInlines(inline.term, into)
            is Inline.EnglishTerm -> collectSnippetInlines(inline.term, into)
        }
    }
}

private fun sliceSnippet(pieces: List<SnippetPiece>, start: Int, end: Int): String = buildString {
    var cursor = 0
    for (piece in pieces) {
        val pieceEnd = cursor + piece.plain.length
        val from = maxOf(start, cursor)
        val to = minOf(end, pieceEnd)
        if (from < to) {
            val slice = piece.plain.substring(from - cursor, to - cursor)
            val url = piece.url
            if (url != null) append('[').append(slice).append("](").append(url).append(')')
            else append(slice)
        }
        cursor = pieceEnd
        if (cursor >= end) break
    }
}

private fun expandSnippetLabels(pieces: List<SnippetPiece>, selected: String): String {
    val links = pieces.mapNotNull { piece ->
        val url = piece.url ?: return@mapNotNull null
        if (piece.plain.length < 2) null else piece.plain to url
    }.distinct().sortedByDescending { it.first.length }
    var result = selected
    for ((label, url) in links) {
        val linked = "[$label]($url)"
        if (linked !in result && label in result) result = result.replace(label, linked)
    }
    return result
}
