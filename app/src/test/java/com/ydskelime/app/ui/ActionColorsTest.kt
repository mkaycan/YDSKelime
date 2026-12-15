package com.ydskelime.app.ui

import androidx.compose.ui.graphics.luminance
import com.ydskelime.app.ui.theme.ActionColor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ActionColorsTest {
    @Test fun `her iki temada yazi karsitligi en az 4,5`() {
        for (c in ActionColor.entries) for (dark in listOf(false, true)) {
            val a = c.container(dark).luminance()
            val b = c.content(dark).luminance()
            val ratio = (maxOf(a, b) + 0.05f) / (minOf(a, b) + 0.05f)
            assertTrue("$c koyu=$dark oran=$ratio", ratio >= 4.5f)
        }
    }

    @Test fun `her islevin rengi farkli`() {
        assertEquals(ActionColor.entries.size, ActionColor.entries.map { it.container(false) }.toSet().size)
        assertEquals(ActionColor.entries.size, ActionColor.entries.map { it.container(true) }.toSet().size)
    }
}
