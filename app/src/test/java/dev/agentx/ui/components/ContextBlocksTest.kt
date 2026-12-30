package dev.agentx.ui.components

import org.junit.Assert.assertEquals
import org.junit.Test

/** The user-message marker counts the context blocks AgentX added to a sent prompt (a plain search, no regex). */
class ContextBlocksTest {

    @Test
    fun countsWholeExpansionTagsOnly() {
        assertEquals(0, countContextBlocks("just a prompt"))
        assertEquals(1, countContextBlocks("<agentx-expansion command=\"\">ctx</agentx-expansion>\nhi"))
        assertEquals(2, countContextBlocks("<agentx-expansion>a</agentx-expansion><agentx-expansion>b</agentx-expansion>"))
        // a longer tag name is another tag (as the old `\b` pattern had it); the closing tag is not counted
        assertEquals(0, countContextBlocks("<agentx-expansions>x</agentx-expansions>"))
        // at the very end, and before a non-word character
        assertEquals(1, countContextBlocks("text <agentx-expansion"))
        assertEquals(1, countContextBlocks("<agentx-expansion-v2>"))
    }
}
