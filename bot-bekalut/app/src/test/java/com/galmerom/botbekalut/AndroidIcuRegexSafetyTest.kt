package com.galmerom.botbekalut

import com.galmerom.botbekalut.domain.Block
import com.galmerom.botbekalut.domain.ChatMessage
import com.galmerom.botbekalut.domain.Inline
import com.galmerom.botbekalut.domain.messagePlainText
import com.galmerom.botbekalut.domain.parseInlines
import com.galmerom.botbekalut.domain.parseMarkdown
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths

class AndroidIcuRegexSafetyTest {
  private fun mainKotlinSources(): Path {
        val candidates = listOf(
            Paths.get("src/main/java"),
            Paths.get("app/src/main/java"),
        )
        return candidates.first { Files.isDirectory(it) }
    }

    @Test
    fun mainSourceRegexLiteralsAreIcuSafe() {
        val root = mainKotlinSources()
        val patterns = IcuRegexPatternRules.patternsFromMainSources(root)
        assertTrue("expected Regex literals under src/main/java", patterns.size >= 10)
        val violations = patterns.flatMap { (file, pattern) ->
            IcuRegexPatternRules.findViolations(pattern, "$file: $pattern")
        }
        assertTrue("ICU-unsafe Regex patterns:\n${violations.joinToString("\n")}", violations.isEmpty())
    }

    @Test
    fun markdownRichInitializerAndSyntaxSmoke() {
        val md = """
            ![תמונה](https://example.com/photo.png)

            {copy:hello}

            {bar:50%}

            {rating:4/5}

            > [!tip] טיפ קטן
        """.trimIndent()
        val blocks = parseMarkdown(md)
        assertTrue(blocks.any { it is Block.Image })
        assertTrue(parseInlines("{copy:x}").any { it is Inline.CopyInline })
        assertTrue(parseInlines("{bar:1/2}").any { it is Inline.ProgressInline })
        assertTrue(parseInlines("{rating:3/5}").any { it is Inline.RatingInline })

        val message = ChatMessage(
            id = "m1",
            botId = "bot",
            botName = "בוט",
            publishedAt = 1L,
            content = md,
        )
        assertTrue(messagePlainText(message).isNotBlank())
    }
}