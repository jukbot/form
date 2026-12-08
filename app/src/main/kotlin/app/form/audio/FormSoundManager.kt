package app.form.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.SoundPool
import androidx.annotation.RawRes
import androidx.compose.runtime.staticCompositionLocalOf
import app.form.R
import app.form.admin.AppSettings
import app.form.model.CanonicalScan
import app.form.model.KioskErrorCode
import app.form.model.ScanEvaluator
import app.form.model.ScanMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

enum class BodyTypeEffect {
    ACK,
    AWW,
    SHOCK,
}

object BodyTypeEffectMapper {
    /**
     * Maps [ScanEvaluator.evaluateBodyType]'s canonical 3x3 cell (0..8) to its result sound:
     * - 0: Over-fat low muscle, 3: Under-exercised, 6: Thin -> SHOCK
     * - 1: Over-fat, 2: Over-fat muscular -> ACK
     * - 4: Standard, 5: Standard muscular, 7: Thin muscular, 8: Athletic -> AWW
     */
    fun bodyTypeCellIndex(scan: CanonicalScan): Int? =
        ScanEvaluator.evaluateBodyType(scan)?.cellIndex

    fun effectForCell(cellIndex: Int): BodyTypeEffect = when (cellIndex) {
        1, 2 -> BodyTypeEffect.ACK
        4, 5, 7, 8 -> BodyTypeEffect.AWW
        else -> BodyTypeEffect.SHOCK
    }

    fun effectForScan(scan: CanonicalScan): BodyTypeEffect? =
        bodyTypeCellIndex(scan)?.let(::effectForCell)
}

interface FormSoundPlayer {
    fun playButtonTap()
    fun playHardwareError()
    fun playSystemError()
    fun playUserError()
    fun playMeasureFinished()
    fun playScanCompleted()
    fun playBodyTypeEffect(effect: BodyTypeEffect, delayMs: Long = 0L)
    fun playScanResultSequence(scan: CanonicalScan)
    fun playKioskErrorCode(code: KioskErrorCode)
    fun playVoiceOver(cue: VoiceCue?, preview: Boolean = false) {}
    fun stopVoiceOver() {}
}

object NoOpFormSoundPlayer : FormSoundPlayer {
    override fun playButtonTap() = Unit
    override fun playHardwareError() = Unit
    override fun playSystemError() = Unit
    override fun playUserError() = Unit
    override fun playMeasureFinished() = Unit
    override fun playScanCompleted() = Unit
    override fun playBodyTypeEffect(effect: BodyTypeEffect, delayMs: Long) = Unit
    override fun playScanResultSequence(scan: CanonicalScan) = Unit
    override fun playKioskErrorCode(code: KioskErrorCode) = Unit
}

val LocalFormSound = staticCompositionLocalOf<FormSoundPlayer> { NoOpFormSoundPlayer }

/**
 * Low-latency SoundPool manager for feedback/alert WAVs plus async MediaPlayer for MP3 result effects.
 */
class FormSoundManager(
    context: Context,
    private val settingsProvider: () -> AppSettings,
) : FormSoundPlayer {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val soundPool: SoundPool = SoundPool.Builder()
        .setMaxStreams(4)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build(),
        )
        .build()

    @Volatile
    private var tapId: Int = 0
    @Volatile
    private var hardwareErrId: Int = 0
    @Volatile
    private var systemErrId: Int = 0
    @Volatile
    private var userErrId: Int = 0
    @Volatile
    private var scanDoneId: Int = 0
    @Volatile
    private var measureDoneId: Int = 0

    private val voiceOver = VoiceOverPlayer(appContext, settingsProvider)
    private val loadedIds = HashSet<Int>()
    private var effectPlayer: MediaPlayer? = null
    private var pendingEffectJob: Job? = null

    init {
        soundPool.setOnLoadCompleteListener { _, sampleId, status ->
            if (status == 0) {
                synchronized(loadedIds) { loadedIds.add(sampleId) }
            }
        }
        scope.launch {
            try {
                tapId = soundPool.load(appContext, R.raw.sfx_button_tap, 1)
                hardwareErrId = soundPool.load(appContext, R.raw.sfx_hardware_error, 1)
                systemErrId = soundPool.load(appContext, R.raw.sfx_system_error, 1)
                userErrId = soundPool.load(appContext, R.raw.sfx_user_error, 1)
                scanDoneId = soundPool.load(appContext, R.raw.sfx_scan_completed, 1)
                measureDoneId = soundPool.load(appContext, R.raw.sfx_measure_finished, 1)
            } catch (_: Throwable) {
            }
        }
    }

    override fun playButtonTap() {
        val s = settingsProvider()
        if (!s.feedbackSoundEnabled) return
        playPool(tapId, volumeFrom(s) * 0.85f)
    }

    override fun playHardwareError() {
        val s = settingsProvider()
        if (!s.alertSoundEnabled) return
        playPool(hardwareErrId, volumeFrom(s))
    }

    override fun playSystemError() {
        val s = settingsProvider()
        if (!s.alertSoundEnabled) return
        playPool(systemErrId, volumeFrom(s))
    }

    override fun playUserError() {
        val s = settingsProvider()
        if (!s.alertSoundEnabled) return
        playPool(userErrId, volumeFrom(s))
    }

    override fun playMeasureFinished() {
        val s = settingsProvider()
        if (!s.alertSoundEnabled) return
        playPool(measureDoneId, volumeFrom(s))
    }

    override fun playScanCompleted() {
        val s = settingsProvider()
        if (!s.alertSoundEnabled) return
        playPool(scanDoneId, volumeFrom(s))
    }

    override fun playBodyTypeEffect(effect: BodyTypeEffect, delayMs: Long) {
        val s = settingsProvider()
        if (!s.effectSoundEnabled) return
        val resId = when (effect) {
            BodyTypeEffect.ACK -> R.raw.sfx_effect_ack
            BodyTypeEffect.AWW -> R.raw.sfx_effect_aww
            BodyTypeEffect.SHOCK -> R.raw.sfx_effect_shock
        }
        val vol = volumeFrom(s)
        if (vol <= 0f) return
        synchronized(this) {
            pendingEffectJob?.cancel()
            pendingEffectJob = scope.launch {
                if (delayMs > 0L) delay(delayMs)
                val latest = settingsProvider()
                if (latest.effectSoundEnabled) {
                    playEffectRawAsync(resId, volumeFrom(latest))
                }
            }
        }
    }

    override fun playScanResultSequence(scan: CanonicalScan) {
        if (scan.scanMode == ScanMode.FULL_BIA) {
            val alertOn = settingsProvider().alertSoundEnabled
            playScanCompleted()
            BodyTypeEffectMapper.effectForScan(scan)?.let { effect ->
                playBodyTypeEffect(effect, delayMs = if (alertOn) 780L else 0L)
            }
        } else {
            playMeasureFinished()
        }
    }

    override fun playKioskErrorCode(code: KioskErrorCode) {
        when (code) {
            KioskErrorCode.BIA_FAILED_3X,
            KioskErrorCode.PRINTER_UNAVAILABLE,
            KioskErrorCode.SENSOR_BUSY -> playHardwareError()
            // Phase II: E-U01 (USB/storage) and E-N01 (Cloud R2 network) error codes.
            KioskErrorCode.INVALID_PHONE,
            KioskErrorCode.OFFLINE_MODE -> playSystemError()
            KioskErrorCode.WEIGHING_NO_WEIGHT,
            KioskErrorCode.WEIGHING_UNSTABLE,
            KioskErrorCode.WEIGHING_STEPPED_OFF,
            KioskErrorCode.WEIGHING_OVER_LIMIT,
            KioskErrorCode.BIA_CONTACT_INCOMPLETE,
            KioskErrorCode.BIA_DRY_SKIN,
            KioskErrorCode.BIA_POSTURE_LOST,
            KioskErrorCode.PROFILE_OUT_OF_RANGE,
            KioskErrorCode.LIMB_INCOMPLETE,
            KioskErrorCode.IDLE_TIMEOUT -> playUserError()
        }
    }

    override fun playVoiceOver(cue: VoiceCue?, preview: Boolean) {
        voiceOver.play(cue, preview)
    }

    override fun stopVoiceOver() {
        voiceOver.stop()
    }

    @Synchronized
    fun stopEffect() {
        pendingEffectJob?.cancel()
        pendingEffectJob = null
        val current = effectPlayer ?: return
        effectPlayer = null
        try {
            if (current.isPlaying) current.stop()
        } catch (_: Throwable) {
        }
        try {
            current.release()
        } catch (_: Throwable) {
        }
    }

    private fun volumeFrom(settings: AppSettings): Float =
        (settings.audioVolumePct.coerceIn(0, 100) / 100f)

    private fun playPool(sampleId: Int, volume: Float) {
        if (sampleId <= 0 || volume <= 0f) return
        val isReady = synchronized(loadedIds) { sampleId in loadedIds }
        if (!isReady) return
        try {
            soundPool.play(sampleId, volume, volume, 1, 0, 1.0f)
        } catch (_: Throwable) {
        }
    }

    @Synchronized
    private fun playEffectRawAsync(@RawRes resId: Int, volume: Float) {
        stopEffect()
        val mp = MediaPlayer()
        val ok = runCatching {
            mp.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build(),
            )
            appContext.resources.openRawResourceFd(resId).use { afd ->
                mp.setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
            }
            mp.setOnPreparedListener { ready ->
                synchronized(this) {
                    if (effectPlayer !== ready) {
                        try {
                            ready.release()
                        } catch (_: Throwable) {
                        }
                        return@synchronized
                    }
                    try {
                        ready.setVolume(volume, volume)
                        ready.start()
                    } catch (_: Throwable) {
                        try {
                            ready.release()
                        } catch (_: Throwable) {
                        }
                        effectPlayer = null
                    }
                }
            }
            mp.setOnCompletionListener { done ->
                synchronized(this) {
                    if (effectPlayer === done) effectPlayer = null
                }
                try {
                    done.release()
                } catch (_: Throwable) {
                }
            }
            mp.setOnErrorListener { failed, _, _ ->
                synchronized(this) {
                    if (effectPlayer === failed) effectPlayer = null
                }
                try {
                    failed.release()
                } catch (_: Throwable) {
                }
                true
            }
            effectPlayer = mp
            mp.prepareAsync()
            true
        }.getOrDefault(false)

        if (!ok) {
            try {
                mp.release()
            } catch (_: Throwable) {
            }
            if (effectPlayer === mp) effectPlayer = null
        }
    }
}
