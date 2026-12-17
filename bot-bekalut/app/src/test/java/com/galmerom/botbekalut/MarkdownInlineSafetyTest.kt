package com.galmerom.botbekalut

import com.galmerom.botbekalut.domain.Inline
import com.galmerom.botbekalut.domain.inlinesToPlain
import com.galmerom.botbekalut.domain.parseInlines
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Empty styled spans can crash Android's text stack; parsing must not emit zero-width styles. */
class MarkdownInlineSafetyTest {
    @Test
    fun emptyBoldAndItalicMarkersDoNotCreateStyledInlines() {
        val inlines = parseInlines("טקסט **** ועוד __")
        assertTrue(inlines.none { it is Inline.Style && it.children.isEmpty() })
    }

    @Test
    fun emptyColorMarkerDoesNotCreateStyledInline() {
        val inlines = parseInlines("לפני {ירוק}{/ירוק} אחרי")
        assertTrue(inlines.none { it is Inline.Style && it.children.isEmpty() })
        assertTrue(inlinesToPlain(inlines).contains("לפני"))
    }
}