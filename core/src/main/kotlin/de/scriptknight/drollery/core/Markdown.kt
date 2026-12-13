package de.scriptknight.drollery.core

/** A piece of a text written in the little Markdown that PRIVACY.md uses: headings, lists, bold and addresses. */
data class Block(val kind: Kind, val spans: List<Span>) {
    enum class Kind { TITLE, HEADING, BULLET, PARAGRAPH }
}

data class Span(val text: String, val bold: Boolean = false)

/** Lines that belong together are joined; a blank line, a heading or the next list item ends a block. */
fun markdownBlocks(text: String): List<Block> {
    val blocks = mutableListOf<Block>()
    var kind = Block.Kind.PARAGRAPH
    val words = StringBuilder()
    fun end() {
        if (words.isNotEmpty()) blocks += Block(kind, spans(words.toString()))
        words.clear()
        kind = Block.Kind.PARAGRAPH
    }
    for (line in text.lines().map { it.trim() }) {
        val heading = line.takeWhile { it == '#' }.length
        when {
            line.isEmpty() -> end()
            heading > 0 -> {
                end()
                blocks += Block(if (heading == 1) Block.Kind.TITLE else Block.Kind.HEADING, spans(line.drop(heading).trim()))
            }
            line.startsWith("- ") -> {
                end()
                kind = Block.Kind.BULLET
                words.append(line.drop(2).trim())
            }
            else -> words.append(if (words.isEmpty()) "" else " ").append(line)
        }
    }
    end()
    return blocks
}

private val ADDRESS = Regex("<(https?://[^>]+)>")

private fun spans(text: String): List<Span> =
    text.replace(ADDRESS, "$1").split("**").mapIndexed { n, part -> Span(part, bold = n % 2 == 1) }.filter { it.text.isNotEmpty() }
