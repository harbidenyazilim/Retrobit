package com.retrobit.app.ui.player

object LightGunGames {
    private val separators = Regex("[^a-z0-9]+")
    private val zapper = listOf(
        "duck hunt", "hogan s alley", "wild gunman", "gumshoe", "freedom force",
        "mechanized attack", "shooting range", "laser invasion", "barker bill s trick shooting",
        "to the earth", "chiller", "baby boomer"
    )
    private val superScope = listOf(
        "super scope 6", "battle clash", "metal combat", "yoshi s safari", "x zone", "bazooka blitzkrieg"
    )
    private val lightPhaser = listOf(
        "safari hunt", "gangster town", "marksman shooting", "shooting gallery",
        "rescue mission", "missile defense 3 d", "rambo iii", "operation wolf"
    )

    fun isLightGunGame(consoleId: String, title: String, fileName: String): Boolean {
        val games = when (consoleId) {
            "nes" -> zapper
            "snes" -> superScope
            "genesis" -> if (fileName.endsWith(".sms", ignoreCase = true)) lightPhaser else return false
            else -> return false
        }
        return listOf(title, fileName.substringBeforeLast('.')).any { candidate ->
            val name = normalize(candidate)
            games.any { game ->
                // The Light Phaser uses the pad port. Keep the pad for compilations led by a pad game.
                if (consoleId == "genesis") name == game || name.startsWith("$game ")
                else name.containsWords(game)
            }
        }
    }

    private fun normalize(text: String): String = text.lowercase().replace(separators, " ").trim()

    private fun String.containsWords(words: String): Boolean = " $this ".contains(" $words ")
}
