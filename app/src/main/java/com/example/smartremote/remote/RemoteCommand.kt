package com.example.smartremote.remote

enum class RemoteCommand(val androidKey: Int) {
    UP(19), DOWN(20), LEFT(21), RIGHT(22), OK(23),
    BACK(4), HOME(3), VOLUME_UP(24), VOLUME_DOWN(25),
    MUTE(164), PLAY_PAUSE(85), PLAY(126), PAUSE(127), POWER_OFF(177);

    companion object {
        private val spaces = Regex("\\s+")

        fun youtubeSearchQuery(text: String): String? {
            val normalized = text.trim().trimEnd('.', '!', '?').replace(spaces, " ")
            val phrase = normalized.lowercase()
            val prefixes = listOf(
                "search youtube for ",
                "search on youtube for ",
                "find on youtube ",
                "play on youtube ",
                "youtube search for ",
                "youtube "
            )
            return prefixes.firstNotNullOfOrNull { prefix ->
                if (phrase.startsWith(prefix)) normalized.drop(prefix.length).trim() else null
            }?.takeIf { it.isNotBlank() }
        }

        fun fromSpeech(text: String): RemoteCommand? {
            val phrase = text.trim().trimEnd('.', '!', '?').lowercase().replace(spaces, " ")
            return when (phrase) {
                "up", "go up", "move up" -> UP
                "down", "go down", "move down" -> DOWN
                "left", "go left", "move left" -> LEFT
                "right", "go right", "move right" -> RIGHT
                "ok", "okay", "select", "enter" -> OK
                "back", "go back" -> BACK
                "home", "go home", "home screen" -> HOME
                "volume up", "increase volume", "louder", "turn up the volume" -> VOLUME_UP
                "volume down", "decrease volume", "quieter", "turn down the volume" -> VOLUME_DOWN
                "mute", "unmute", "mute tv", "mute the tv" -> MUTE
                "play", "resume" -> PLAY
                "pause" -> PAUSE
                "play pause", "toggle playback" -> PLAY_PAUSE
                "power", "power off", "turn off", "turn off tv", "turn off the tv",
                "turn the tv off", "switch off the tv", "sleep", "turn on tv", "turn on the tv", "wake tv" -> POWER_OFF
                else -> null
            }
        }
    }
}
