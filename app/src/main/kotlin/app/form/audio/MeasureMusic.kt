package app.form.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import app.form.R

/**
 * Loops the waiting song asynchronously while any active channel requests BGM,
 * avoiding main-thread MediaPlayer.create() stalls on RK3566.
 */
class MeasureMusic(context: Context) {
    private val appContext = context.applicationContext
    private var player: MediaPlayer? = null
    private var prepared: Boolean = false
    private val activeChannels = mutableSetOf<String>()
    private var volumeFraction: Float = 0.7f

    @Synchronized
    fun setVolume(fraction: Float) {
        volumeFraction = fraction.coerceIn(0f, 1f)
        if (prepared) {
            player?.let { mp ->
                runCatching { mp.setVolume(volumeFraction, volumeFraction) }
            }
        }
    }

    @Synchronized
    fun setChannelActive(channel: String, active: Boolean) {
        if (active) activeChannels.add(channel) else activeChannels.remove(channel)
        if (activeChannels.isNotEmpty()) startPlayer() else stopPlayer()
    }

    @Synchronized
    fun stop() {
        activeChannels.clear()
        stopPlayer()
    }

    private fun startPlayer() {
        if (player != null) return
        val mp = MediaPlayer()
        val ok = runCatching {
            mp.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build(),
            )
            appContext.resources.openRawResourceFd(R.raw.elevator_song).use { afd ->
                mp.setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
            }
            mp.isLooping = true
            mp.setOnPreparedListener { ready ->
                synchronized(this) {
                    if (player !== ready || activeChannels.isEmpty()) {
                        runCatching { ready.release() }
                        if (player === ready) player = null
                        return@synchronized
                    }
                    prepared = true
                    runCatching {
                        ready.setVolume(volumeFraction, volumeFraction)
                        ready.start()
                    }.onFailure {
                        runCatching { ready.release() }
                        player = null
                        prepared = false
                    }
                }
            }
            mp.setOnErrorListener { failed, _, _ ->
                runCatching { failed.release() }
                synchronized(this) {
                    if (player === failed) {
                        player = null
                        prepared = false
                    }
                }
                true
            }
            player = mp
            prepared = false
            mp.prepareAsync()
            true
        }.getOrDefault(false)

        if (!ok) {
            runCatching { mp.release() }
            if (player === mp) {
                player = null
                prepared = false
            }
        }
    }

    private fun stopPlayer() {
        val current = player ?: return
        player = null
        prepared = false
        runCatching {
            if (current.isPlaying) current.stop()
        }
        runCatching { current.release() }
    }
}
