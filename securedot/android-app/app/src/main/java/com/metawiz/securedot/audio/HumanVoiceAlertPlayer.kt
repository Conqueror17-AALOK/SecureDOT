package com.metawiz.securedot.audio

import android.content.Context
import android.media.MediaPlayer
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

data class Playback(val playing: Boolean = false, val progress: Float = 0f, val message: String = "")

class HumanVoiceAlertPlayer(private val context: Context, private val scope: CoroutineScope) {
    private val updates = MutableStateFlow(Playback())
    val state = updates.asStateFlow()
    private var player: MediaPlayer? = null
    private var ticker: Job? = null

    fun toggle(type: String, lang: String) {
        if (player != null) return stop()
        // Android maps both .ogg and .mp3 to the same extensionless raw resource.
        val id = context.resources.getIdentifier(type + "_" + lang, "raw", context.packageName)
        if (id == 0) {
            updates.value = Playback(message = "Human recording not bundled for this alert yet.")
            return
        }
        try {
            val audio = checkNotNull(MediaPlayer.create(context, id))
            player = audio
            audio.setOnCompletionListener { stop() }
            audio.setOnErrorListener { _, _, _ -> stop("Unable to play this recording."); true }
            audio.start()
            ticker = scope.launch {
                while (isActive && player === audio) {
                    updates.value = Playback(true, audio.currentPosition.toFloat() / audio.duration.coerceAtLeast(1))
                    delay(70)
                }
            }
        } catch (_: Exception) {
            stop("Unable to play this recording.")
        }
    }

    fun stop(message: String = "") {
        ticker?.cancel()
        player?.release()
        player = null
        updates.value = Playback(message = message)
    }
}
