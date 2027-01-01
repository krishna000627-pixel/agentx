package dev.agentx.data.attention

import dev.agentx.i18n.L

/**
 * The readable part of a chat's finished answer for notifications, the in-app banner and the pet glance.
 *
 * A reply can be mostly AgentX card blocks (```plan, ```agentx-bucket, title/memory/mock blocks). The chat renders
 * those as native cards, but a notification only has text, so the raw fences and JSON must not leak into it. The
 * bridge normally strips them before clipping; this also cleans text from an older bridge that only sent the first
 * line (which can be just the opening fence plus an ellipsis).
 */
object AttentionPreview {
    private val cardLangs = setOf(
        "plan",
        "agentx-title",
        "agentx-bucket",
        "agentx-mock-bucket",
        "agentx-ideas",
        "agentx-mock-ideas",
        "agentx-mock-cmd",
        "agentx-enter-plan",
        "agentx-mock-ci",
        "agentx-mock-diff",
        "agentx-memory",
        "antigem-memory"
    )

    data class Cleaned(
        /** The answer's ordinary text, with card blocks removed. */
        val text: String,
        /** Language of the first card block removed, e.g. "plan" or "agentx-bucket"; null when none was present. */
        val card: String?
    ) {
        val isCardOnly: Boolean get() = text.isBlank() && card != null
    }

    /** Removes AgentX card blocks from a finished answer. Handles full blocks, one-line blocks and clipped openers. */
    fun cleanFinal(raw: String?): Cleaned {
        if (raw.isNullOrBlank()) return Cleaned("", null)
        val lines = raw.replace("\r\n", "\n").replace('\r', '\n').split('\n')
        val kept = ArrayList<String>(lines.size)
        var card: String? = null
        var openFenceLength = 0

        for (line in lines) {
            if (openFenceLength > 0) {
                if (isClosingFence(line, openFenceLength)) openFenceLength = 0
                continue
            }

            val opener = parseFenceOpener(line)
            if (opener != null && opener.lang in cardLangs) {
                card = card ?: opener.lang
                // A one-line block such as ```plan ... ``` is complete on this line. Otherwise the block runs until
                // its closing fence (or the end of a clipped notification line).
                if (!opener.sameLineClose) openFenceLength = opener.length
                continue
            }
            kept.add(line)
        }

        return Cleaned(kept.joinToString("\n").trim(), card)
    }

    /** A short localized line for a reply that contained only a card; null for ordinary text or unknown blocks. */
    fun readyText(card: String?): String? = when (card?.lowercase()) {
        "plan" -> L.attention.notifier.planReady
        "agentx-bucket", "agentx-mock-bucket" -> L.attention.notifier.bucketReady
        "agentx-ideas", "agentx-mock-ideas" -> L.attention.notifier.ideasReady
        else -> null
    }

    private data class FenceOpener(val lang: String, val length: Int, val sameLineClose: Boolean)

    private fun parseFenceOpener(line: String): FenceOpener? {
        var i = 0
        while (i < line.length && (line[i] == ' ' || line[i] == '\t')) i++
        var length = 0
        while (i + length < line.length && line[i + length] == '`') length++
        if (length < 3) return null

        val info = line.substring(i + length)
        val lang = info.trimStart().takeWhile { !it.isWhitespace() }.trim('`').lowercase()
        // Models sometimes put a complete short block on one line. The info string of a backtick fence cannot itself
        // contain backticks, so a later run closes it on the same line.
        val sameLineClose = info.indexOf("```") >= 0
        return FenceOpener(lang, length, sameLineClose)
    }

    private fun isClosingFence(line: String, openerLength: Int): Boolean {
        var i = 0
        while (i < line.length && (line[i] == ' ' || line[i] == '\t')) i++
        var length = 0
        while (i + length < line.length && line[i + length] == '`') length++
        if (length < openerLength) return false
        return line.substring(i + length).all { it == ' ' || it == '\t' || it == '\r' }
    }
}
