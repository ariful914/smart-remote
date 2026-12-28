package com.example.smartremote.remote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RemoteCommandTest {
    @Test fun recognizesEnglishCommands() {
        val examples = mapOf(
            "  Volume   UP! " to 24, "quieter" to 25, "Mute" to 164,
            "go home" to 3, "go back" to 4, "okay." to 23,
            "move left" to 21, "right" to 22, "up" to 19, "down" to 20
        )
        examples.forEach { (phrase, key) ->
            assertEquals(phrase, key, RemoteCommand.fromSpeech(phrase)?.androidKey)
        }
    }

    @Test fun playAndPauseUseSeparateKeys() {
        assertEquals(126, RemoteCommand.fromSpeech("play")?.androidKey)
        assertEquals(127, RemoteCommand.fromSpeech("pause")?.androidKey)
    }

    @Test fun powerOffUsesTvPowerKey() {
        assertEquals(177, RemoteCommand.fromSpeech("Turn off the TV.")?.androidKey)
        assertEquals(RemoteCommand.POWER_OFF, RemoteCommand.fromSpeech("power off"))
    }

    @Test fun rejectsPartialAndNegatedPhrases() {
        for (phrase in listOf("", "don't turn off the tv", "power on", "play music", "pause and go home")) {
            assertNull(phrase, RemoteCommand.fromSpeech(phrase))
        }
    }
}
