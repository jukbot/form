package app.form.hal.scale

import app.form.hal.DefaultSerialTransportOpener
import app.form.hal.ManagedSerialPort
import app.form.hal.ScaleDevice
import app.form.hal.ScaleEvent
import app.form.hal.SerialPortHandle
import app.form.hal.SerialTransportOpener
import app.form.hal.hexToBytes
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onCompletion
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.flow.takeWhile
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.Calendar
import java.util.TimeZone
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

/**
 * Hardware driver for ZC-356 / LEKA A70 scale board on /dev/ttyS9 (19200 8N1).
 */
class A70ScaleDevice(
    portPath: String = DEFAULT_PORT_PATH,
    private val baudRate: Int = DEFAULT_BAUD_RATE,
    beforeOpen: () -> Unit = {},
    opener: SerialTransportOpener = DefaultSerialTransportOpener,
    private val watchdogHeartbeatIntervalMs: Long = DEFAULT_WATCHDOG_HEARTBEAT_INTERVAL_MS,
    private val autoRecoverySilenceMs: Long = DEFAULT_AUTO_RECOVERY_SILENCE_MS,
    private val autoRecoveryCooldownMs: Long = DEFAULT_AUTO_RECOVERY_COOLDOWN_MS,
    private val maxConsecutiveAutoRecoveries: Int = DEFAULT_MAX_CONSECUTIVE_AUTO_RECOVERIES,
    private val clockMs: () -> Long = System::currentTimeMillis,
) : ScaleDevice {

    private val serial = ManagedSerialPort(portPath, baudRate, beforeOpen, opener)
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val writeMutex = Mutex()

    val currentPortPath: String
        get() = serial.currentPortPath

    suspend fun updatePortPath(newPath: String) {
        serial.updatePortPath(newPath)
    }

    /** Toggle on only in debug scale logs so idle kiosk standby allocates zero hex strings. */
    @Volatile
    var emitRawFrames: Boolean = false

    /**
     * Safety predicate checked before sending automatic `00FF` MCU reset on prolonged silence.
     * Callers should return true ONLY when in standby with an empty platform so auto-tare never
     * zeroes out a standing user.
     */
    @Volatile
    var canAutoRecover: () -> Boolean = { true }

    private sealed interface Signal {
        data class Event(val event: ScaleEvent) : Signal
        data class Failed(val error: Throwable) : Signal
        data object Closed : Signal
    }

    // One reader per port, shared by every collector. A reader per collector on the same fd splits
    // the UART bytes between them, so none sees a whole frame. Completion and errors travel as
    // signals because a SharedFlow itself never completes.
    private val shared: SharedFlow<Signal> = readPort()
        .map<ScaleEvent, Signal> { Signal.Event(it) }
        .onCompletion { cause -> if (cause == null) emit(Signal.Closed) }
        .catch { emit(Signal.Failed(it)) }
        .shareIn(ioScope, SharingStarted.WhileSubscribed())

    override fun events(): Flow<ScaleEvent> = shared
        .takeWhile { it !is Signal.Closed }
        .map {
            when (it) {
                is Signal.Event -> it.event
                is Signal.Failed -> throw it.error
                Signal.Closed -> error("filtered by takeWhile")
            }
        }

    private fun readPort(): Flow<ScaleEvent> = callbackFlow {
        val port = serial.ensureOpen()
        if (port == null) {
            close(IllegalStateException("Unable to open scale port $currentPortPath @ $baudRate"))
            return@callbackFlow
        }
        val parser = A70FrameParser(shouldEmitRawFrames = { emitRawFrames })
        val buf = ByteArray(128)
        val lastRxMs = AtomicLong(clockMs())
        val consecutiveRecoveries = AtomicInteger(0)

        val heartbeatJob = if (watchdogHeartbeatIntervalMs > 0L) {
            launch(Dispatchers.IO) {
                var lastAutoRecoveryMs = 0L
                while (isActive && port.isOpen) {
                    val written = writeMutex.withLock {
                        if (!port.isOpen) return@withLock -1
                        port.write(CMD_WATCHDOG_HEARTBEAT)
                    }
                    if (written != CMD_WATCHDOG_HEARTBEAT.size) {
                        serial.invalidate(port)
                        break
                    }
                    if (autoRecoverySilenceMs > 0L && maxConsecutiveAutoRecoveries > 0) {
                        val now = clockMs()
                        val silentForMs = now - lastRxMs.get()
                        val cooldownElapsed = lastAutoRecoveryMs == 0L || (now - lastAutoRecoveryMs) >= autoRecoveryCooldownMs
                        if (silentForMs >= autoRecoverySilenceMs &&
                            cooldownElapsed &&
                            consecutiveRecoveries.get() < maxConsecutiveAutoRecoveries &&
                            canAutoRecover()
                        ) {
                            val resetWritten = writeMutex.withLock {
                                if (!port.isOpen) return@withLock -1
                                port.write(CMD_RESTART_MCU)
                            }
                            if (resetWritten == CMD_RESTART_MCU.size) {
                                consecutiveRecoveries.incrementAndGet()
                                lastAutoRecoveryMs = now
                            } else {
                                serial.invalidate(port)
                                break
                            }
                        }
                    }
                    delay(watchdogHeartbeatIntervalMs)
                }
            }
        } else {
            null
        }

        val readerJob = launch(Dispatchers.IO) {
            while (isActive && port.isOpen) {
                val n = port.read(buf, timeoutMs = -1)
                if (n > 0) {
                    lastRxMs.set(clockMs())
                    consecutiveRecoveries.set(0)
                    val decoded = parser.feed(buf, n)
                    for (ev in decoded) {
                        trySend(ev)
                    }
                } else if (n < 0) {
                    if (n == SerialPortHandle.READ_ERROR) {
                        serial.invalidate(port)
                    }
                    break
                }
            }
            // Port closed under us (handoff to LEKA): end the flow so collectors stop showing it as live.
            this@callbackFlow.close()
        }

        awaitClose {
            heartbeatJob?.cancel()
            port.signalWakeup()
            readerJob.cancel()
            // Close & invalidate the handle so a fresh eventfd is created for the next collector,
            // preventing a stale non-zero wakeupFd from immediately returning READ_CLOSED (-2).
            ioScope.launch { serial.invalidate(port) }
        }
    }

    override suspend fun startWeighing(): Boolean = writeCommand(CMD_START_WEIGHING)

    override suspend fun startWeighingWithRecovery(isAwaitingFirstWeight: () -> Boolean): Boolean {
        // Send 00A3 directly without a preceding 0016: real ZC-356 traces show 0016 puts the
        // A70 MCU into a ~650ms exit cooldown that drops 00A3 when a user is already standing,
        // while direct 00A3 streams live weight within ~480ms even after 15s of pre-standing.
        if (!startWeighing()) return false

        // Retry 00A3 once if no non-zero weight arrives within 1.2s.
        delay(RETRY_START_DELAY_MS)
        if (!isAwaitingFirstWeight()) return true
        runCatching { startWeighing() }

        // Escalated recovery for a cold-booted/wedged MCU: exit (0016), wait past the ~658ms
        // MCU cooldown (850ms), then re-issue 00A3.
        delay(ESCALATED_RECOVERY_DELAY_MS)
        if (!isAwaitingFirstWeight()) return true
        runCatching { stopWeighing() }
        delay(MCU_COOLDOWN_MS)
        if (isAwaitingFirstWeight()) {
            runCatching { startWeighing() }
        }
        return true
    }

    override suspend fun stopWeighing(): Boolean = writeCommand(CMD_STOP_WEIGHING)

    override suspend fun resetStandby(): Boolean = writeCommand(CMD_RESET_STANDBY)

    override suspend fun restartMcu(): Boolean = writeCommand(CMD_RESTART_MCU)

    override suspend fun syncRtc(epochMs: Long, timeZone: TimeZone): Boolean =
        writeCommand(buildRtcSyncFrame(epochMs, timeZone))

    override suspend fun closeForHandoff() {
        serial.close()
    }

    // Phase II: Call during full app teardown / dynamic hardware module hot-swap if added.
    suspend fun destroy() {
        serial.close()
        ioScope.cancel()
    }

    private suspend fun writeCommand(bytes: ByteArray): Boolean = withContext(Dispatchers.IO) {
        val port = serial.ensureOpen() ?: return@withContext false
        val written = writeMutex.withLock {
            if (!port.isOpen) return@withLock -1
            port.write(bytes)
        }
        if (written != bytes.size) {
            serial.invalidate(port)
            return@withContext false
        }
        true
    }

    companion object {
        const val DEFAULT_PORT_PATH = "/dev/ttyS9"
        const val DEFAULT_BAUD_RATE = 19200
        /** Matches LEKA AlarmService 6s keepalive feeding the A70 MCU ~25s watchdog timer. */
        const val DEFAULT_WATCHDOG_HEARTBEAT_INTERVAL_MS = 6_000L
        /** Trigger automatic 00FF MCU reset if no RX bytes arrive for 60s (~3 missed 20s 1001 ticks). */
        const val DEFAULT_AUTO_RECOVERY_SILENCE_MS = 60_000L
        /** Minimum gap between automatic 00FF MCU resets to prevent repeated beep loops. */
        const val DEFAULT_AUTO_RECOVERY_COOLDOWN_MS = 120_000L
        /** Cap consecutive blind auto-recoveries when cable/MCU is dead; resets on any RX byte. */
        const val DEFAULT_MAX_CONSECUTIVE_AUTO_RECOVERIES = 2
        private const val RETRY_START_DELAY_MS = 1_200L
        private const val ESCALATED_RECOVERY_DELAY_MS = 2_000L
        private const val MCU_COOLDOWN_MS = 850L

        val CMD_START_WEIGHING: ByteArray = "5AA5068310000100A3".hexToBytes()
        val CMD_STOP_WEIGHING: ByteArray = "5AA506831000010016".hexToBytes()
        val CMD_RESET_STANDBY: ByteArray = "5AA5068310000100DD".hexToBytes()
        /** Sub-board watchdog keepalive (`cmd_watch_dog`); prevents A70 MCU 33.5s reboot & beep loop. */
        val CMD_WATCHDOG_HEARTBEAT: ByteArray = "5AA5068310000100EE".hexToBytes()
        /** Sub-board software reset (`cmd_restart`); reboots A70 MCU (~8.3s boot + RTC request). */
        val CMD_RESTART_MCU: ByteArray = "5AA5068310000100FF".hexToBytes()

        /**
         * Builds DWIN RTC write frame observed on ZC-356 `/dev/ttyS9`:
         * `5A A5 0C 83 00 10 04 <YY> <MM> <DD> <DOW> <hh> <mm> <ss> 00`
         * (binary bytes, year offset from 2000, Sunday = 0 .. Saturday = 6).
         */
        fun buildRtcSyncFrame(
            epochMs: Long,
            timeZone: TimeZone = TimeZone.getDefault(),
        ): ByteArray {
            val cal = Calendar.getInstance(timeZone).apply { timeInMillis = epochMs }
            val yy = (cal.get(Calendar.YEAR) - 2000).coerceIn(0, 99)
            val mm = cal.get(Calendar.MONTH) + 1
            val dd = cal.get(Calendar.DAY_OF_MONTH)
            val dow = (cal.get(Calendar.DAY_OF_WEEK) - Calendar.SUNDAY).coerceIn(0, 6)
            val hh = cal.get(Calendar.HOUR_OF_DAY)
            val min = cal.get(Calendar.MINUTE)
            val sec = cal.get(Calendar.SECOND)
            return byteArrayOf(
                0x5A,
                0xA5.toByte(),
                0x0C,
                0x83.toByte(),
                0x00,
                0x10,
                0x04,
                yy.toByte(),
                mm.toByte(),
                dd.toByte(),
                dow.toByte(),
                hh.toByte(),
                min.toByte(),
                sec.toByte(),
                0x00,
            )
        }
    }
}
