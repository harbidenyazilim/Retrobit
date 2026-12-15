package com.retrobit.app.data

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ArcadunePhase5GuardTest {
    @Test
    fun sg1000UsesTheBundledSegaCoreAndSystemSpecificMetadata() {
        for (extension in listOf("sg", "SG")) {
            val name = "Girl's Garden.$extension"
            assertEquals("genesis", ConsoleCatalog.consoleForExtension(extension)?.id)
            assertEquals("gearsystem", CoreManager.coreFor("genesis", name)?.coreName)
            assertEquals("Sega_-_SG-1000", ConsoleCatalog.thumbnailSystem("genesis", name))
            assertEquals("Sega - SG-1000", CheatRepository.candidateSystems("genesis", name).first())
        }
        for (folder in listOf("sg1000", "SG 1000", "Sega - SG-1000", "SG-1000 Games")) {
            assertEquals(folder, "genesis", ConsoleCatalog.consoleHint("ROMS/$folder/game.sg"))
        }
    }

    @Test
    fun noUnboundedLazyColumnInsideAlertDialog() {
        val path = "src/main/java/com/retrobit/app/ui"
        val ui = listOf(File(path), File("app", path)).first { it.isDirectory }
        val files = ui.walkTopDown().filter { it.isFile && it.extension == "kt" }.toList()
        assertTrue("No Kotlin sources found in $ui", files.isNotEmpty())
        val violations = files.flatMap { file ->
            unboundedLines(file.readText()).map { line -> file.relativeTo(ui).path + ":" + line }
        }
        assertTrue("Dialog LazyColumn needs a height bound at " + violations.joinToString(), violations.isEmpty())
    }

    @Test
    fun guardChecksEachListModifierInDialogArgumentsAndTrailingContent() {
        val source = """
            AlertDialog(text = { LazyColumn { item { Box(Modifier.height(20.dp)) } } })
            PlayerModal(title()) {
                LazyColumn(state = listState, modifier = Modifier.heightIn(max = 200.dp)) {}
                LazyColumn(Modifier.fillMaxWidth()) { /* .weight(1f) */ }
            }
            LazyColumn {}
        """.trimIndent()
        assertEquals(listOf(1, 4), unboundedLines(source))
    }

    // Mask literals and comments before matching delimiters. Preserve offsets for diagnostics.
    private val nonCode = Regex(
        "//[^\\n]*|/\\*[\\s\\S]*?\\*/|\"\"\"[\\s\\S]*?\"\"\"|\"(?:\\\\.|[^\"\\\\])*\"|'(?:\\\\.|[^'\\\\])*'"
    )
    private val dialog = Regex("""\b(?:AlertDialog|PlayerModal)\s*(?=[({])""")
    private val listCall = Regex("""\bLazyColumn\s*(?=[({])""")
    private val bound = Regex("""\.\s*(?:heightIn|height|weight)\s*\(""")
    private val namedArgument = Regex("""^\s*(\w+)\s*=""")

    private fun unboundedLines(source: String): List<Int> {
        val code = nonCode.replace(source) { " ".repeat(it.value.length) }
        val offsets = sortedSetOf<Int>()
        for (call in dialog.findAll(code)) {
            val start = call.range.last + 1
            var end = groupEnd(code, start)
            if (code[start] == '(') {
                var next = end
                while (next < code.length && code[next].isWhitespace()) next++
                if (code.getOrNull(next) == '{') end = groupEnd(code, next)
            }
            for (list in listCall.findAll(code, start).takeWhile { it.range.first < end }) {
                val open = list.range.last + 1
                if (code[open] != '(' || !hasBoundedModifier(code, open)) offsets += list.range.first
            }
        }
        return offsets.map { source.substring(0, it).count { char -> char == '\n' } + 1 }
    }

    private fun hasBoundedModifier(code: String, open: Int): Boolean {
        var start = open + 1
        var index = start
        while (index < code.length) {
            when (code[index]) {
                '(', '{', '[' -> index = groupEnd(code, index)
                ',', ')' -> {
                    val argument = code.substring(start, index)
                    val name = namedArgument.find(argument)?.groupValues?.get(1)
                    if (name == "modifier" || (name == null && start == open + 1)) {
                        return bound.containsMatchIn(argument)
                    }
                    if (code[index] == ')') return false
                    index++
                    start = index
                }
                else -> index++
            }
        }
        return false
    }

    /** Exclusive end of a balanced argument list, index expression or lambda. */
    private fun groupEnd(code: String, open: Int): Int {
        var depth = 0
        for (index in open until code.length) {
            when (code[index]) {
                '(', '{', '[' -> depth++
                ')', '}', ']' -> if (--depth == 0) return index + 1
            }
        }
        error("Unclosed group at source offset $open")
    }
}
