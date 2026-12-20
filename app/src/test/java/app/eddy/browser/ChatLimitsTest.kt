package app.eddy.browser

import app.eddy.browser.biotech.ChatLimits
import org.junit.Assert.*
import org.junit.Test

class ChatLimitsTest {
    @Test fun reducedChatBudget() {
        val low = ChatLimits.forMode(true)
        val full = ChatLimits.forMode(false)
        assertEquals(2, low.planning + 1)
        assertEquals(4, full.planning + 1)
        assertEquals(2400, low.tools * low.planning * low.chars)
        assertEquals(40500, full.tools * full.planning * full.chars)
        assertTrue(low.history < full.history)
    }

    @Test fun excerptsAreLabelled() {
        val budget = ChatLimits.forMode(true)
        assertEquals("short", budget.excerpt("short"))
        assertTrue(budget.excerpt("a".repeat(1201)).endsWith("[excerpt ends]"))
    }
}
