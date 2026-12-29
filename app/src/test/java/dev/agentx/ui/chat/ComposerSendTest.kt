package dev.agentx.ui.chat

import dev.agentx.data.agent.ComposerStart
import dev.agentx.data.agent.queue.QueueKey
import dev.agentx.domain.model.AgentKind
import dev.agentx.domain.model.ChatAttachment
import dev.agentx.domain.model.ChatMessage
import dev.agentx.domain.model.MessageRole
import org.junit.Assert.*
import org.junit.Test

class ComposerSendTest {
    private val prompt = ChatMessage("local_req", "draft", MessageRole.USER, "hello",
        attachments = listOf(ChatAttachment(name = "note", path = "note.txt")))
    private val send = ComposerSend(QueueKey(AgentKind.CODEX, "draft", "host"), ComposerStart("req"), prompt)

    @Test fun interruptedBeforeDispatchCannotStart() {
        assertTrue(send.start.stop())
        assertFalse(send.start.beginWrite())
    }

    @Test fun stopDuringStartIsDeliveredToTheResultingTurn() {
        assertTrue(send.start.beginWrite(awaitStart = true))
        assertTrue(send.start.stop())
        assertTrue(send.start.finishStart())
        assertFalse(send.start.stop())
    }

    @Test fun stopAfterDispatchBelongsToTheBackend() {
        assertTrue(send.start.beginWrite(awaitStart = true))
        assertFalse(send.start.finishStart())
        assertFalse(send.start.stop())
        assertFalse(send.start.beginWrite())
    }

    @Test fun overlayIsImmediateAndIdenticalHistoryDoesNotConsumeIt() {
        val first = send.project(null)
        assertEquals(listOf(prompt), first.messages)
        assertEquals(ChatFeedItem.User(prompt), first.rows.single())
        val old = prompt.copy(id = "old")
        val history = FeedSnapshot("draft", listOf(old), listOf(ChatFeedItem.User(old)), "old")
        val next = send.project(history)
        assertEquals(listOf(old, prompt), next.messages)
        assertEquals("old", next.rowTopId)
        assertEquals(listOf(old), history.messages)
        assertSame(next, send.project(next))
    }

    @Test fun adoptedThreadReconcilesByClientIdAndIgnoresUnrelatedRows() {
        val moved = send.moved("thread")
        assertEquals("thread", moved.prompt.conversationId)
        val echo = prompt.copy(id = "actual", conversationId = "thread", clientMessageId = "req")
        val native = FeedSnapshot("thread", listOf(echo), listOf(ChatFeedItem.User(echo)))
        assertSame(native, moved.project(native))
        assertEquals(moved.project(null).rows.single().key, native.rows.single().key)
        assertFalse(moved.matches(echo.copy(clientMessageId = "other")))
        assertFalse(moved.matches(echo.copy(role = MessageRole.ASSISTANT)))
        assertEquals(listOf(moved.prompt), moved.project(send.project(null)).messages)
    }
}
