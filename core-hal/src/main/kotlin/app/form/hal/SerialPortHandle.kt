package app.form.hal

import kotlinx.coroutines.delay
import java.io.Closeable
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.locks.ReentrantReadWriteLock
import kotlin.concurrent.withLock

internal object SerialPortNative {
    init {
        System.loadLibrary("form_serial")
    }

    @JvmStatic
    external fun openPort(path: String, baudRate: Int): IntArray?

    @JvmStatic
    external fun readWithTimeout(
        serialFd: Int,
        wakeupFd: Int,
        outBuf: ByteArray,
        maxLen: Int,
        timeoutMs: Int,
    ): Int

    @JvmStatic
    external fun writeBytes(serialFd: Int, data: ByteArray, offset: Int, length: Int): Int

    @JvmStatic
    external fun signalClose(wakeupFd: Int)

    @JvmStatic
    external fun closeFds(serialFd: Int, wakeupFd: Int)
}

/**
 * Deterministic, deadlock-free serial port wrapper backed by poll() + eventfd.
 * [fdLock] prevents native FD use-after-close races between concurrent readers/writers and [close].
 */
class SerialPortHandle private constructor(
    val path: String,
    val baudRate: Int,
    private val serialFd: Int,
    private val wakeupFd: Int,
) : Closeable {
    private val closed = AtomicBoolean(false)
    private val fdLock = ReentrantReadWriteLock()

    val isOpen: Boolean get() = !closed.get()

    fun read(buffer: ByteArray, timeoutMs: Int = 200): Int = fdLock.readLock().withLock {
        if (closed.get()) return READ_CLOSED
        SerialPortNative.readWithTimeout(serialFd, wakeupFd, buffer, buffer.size, timeoutMs)
    }

    fun write(data: ByteArray, offset: Int = 0, length: Int = data.size): Int = fdLock.readLock().withLock {
        if (closed.get()) return -1
        SerialPortNative.writeBytes(serialFd, data, offset, length)
    }

    fun signalWakeup() {
        fdLock.readLock().withLock {
            if (!closed.get()) {
                SerialPortNative.signalClose(wakeupFd)
            }
        }
    }

    override fun close() {
        if (closed.compareAndSet(false, true)) {
            // Wake any blocked poll() before taking writeLock to close both native FDs.
            SerialPortNative.signalClose(wakeupFd)
            fdLock.writeLock().withLock {
                SerialPortNative.closeFds(serialFd, wakeupFd)
            }
        }
    }

    companion object {
        const val READ_CLOSED = -2
        const val READ_ERROR = -1

        private const val TAKE_OVER_RETRIES = 10
        private const val TAKE_OVER_RETRY_DELAY_MS = 100L

        fun open(path: String, baudRate: Int): SerialPortHandle? {
            val fds = SerialPortNative.openPort(path, baudRate) ?: return null
            return SerialPortHandle(path, baudRate, fds[0], fds[1])
        }

        /**
         * Opens [path] after [takeOver] has stopped whoever else holds it. LEKA locks its ports with
         * TIOCEXCL and keeps the fd for a few ms while its process dies (EBUSY), so the open is retried.
         */
        suspend fun openTakingOver(path: String, baudRate: Int, takeOver: () -> Unit): SerialPortHandle? {
            takeOver()
            repeat(TAKE_OVER_RETRIES) {
                open(path, baudRate)?.let { return it }
                delay(TAKE_OVER_RETRY_DELAY_MS)
            }
            return open(path, baudRate)
        }
    }
}
