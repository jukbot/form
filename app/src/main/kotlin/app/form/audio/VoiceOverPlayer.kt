package app.form.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import app.form.admin.AppSettings

/**
 * Single-channel voice-over player. Owns its own MediaPlayer (separate from the SoundPool and
 * the effect player) so narration overlaps alerts, feedback taps, effects, and BGM.
 * Every [play] stops the previous clip first, so rapid navigation only voices the latest screen.
 */
class VoiceOverPlayer(
    context: Context,
    private val settingsProvider: () -> AppSettings,
) {
    private val appContext = context.applicationContext
    private var player: MediaPlayer? = null

    @Synchronized
    fun play(cue: VoiceCue?, preview: Boolean = false) {
        stopInternal()
        if (cue == null) return
        val settings = settingsProvider()
        if (!preview && !settings.voiceOverEnabled) return
        val volume = settings.audioVolumePct.coerceIn(0, 100) / 100f
        if (volume <= 0f) return
        val resId = (if (settings.isEnglish) cue.enRes else cue.thRes)
            ?: (if (preview) cue.thRes else null)
            ?: return

        val mp = MediaPlayer()
        val ok = runCatching {
            mp.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build(),
            )
            appContext.resources.openRawResourceFd(resId).use { afd ->
                mp.setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
            }
            mp.setOnPreparedListener { ready ->
                synchronized(this) {
                    if (player !== ready) {
                        runCatching { ready.release() }
                        return@synchronized
                    }
                    runCatching {
                        ready.setVolume(volume, volume)
                        ready.start()
                    }.onFailure {
                        runCatching { ready.release() }
                        player = null
                    }
                }
            }
            mp.setOnCompletionListener { done ->
                synchronized(this) {
                    if (player === done) player = null
                }
                runCatching { done.release() }
            }
            mp.setOnErrorListener { failed, _, _ ->
                synchronized(this) {
                    if (player === failed) player = null
                }
                runCatching { failed.release() }
                true
            }
            player = mp
            mp.prepareAsync()
            true
        }.getOrDefault(false)

        if (!ok) {
            runCatching { mp.release() }
            if (player === mp) player = null
        }
    }

    @Synchronized
    fun stop() {
        stopInternal()
    }

    private fun stopInternal() {
        val current = player ?: return
        player = null
        runCatching { if (current.isPlaying) current.stop() }
        runCatching { current.release() }
    }
}
