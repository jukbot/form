package app.form.hal

interface SerialTransport {
    val isOpen: Boolean
    fun read(buffer: ByteArray, timeoutMs: Int): Int
    fun write(data: ByteArray, offset: Int = 0, length: Int = data.size): Int
    fun signalWakeup()
    fun close()
}

typealias SerialTransportOpener = suspend (portPath: String, baudRate: Int, beforeOpen: () -> Unit) -> SerialTransport?

class SerialPortHandleTransport(
    private val handle: SerialPortHandle,
) : SerialTransport {
    override val isOpen: Boolean
        get() = handle.isOpen

    override fun read(buffer: ByteArray, timeoutMs: Int): Int = handle.read(buffer, timeoutMs)

    override fun write(data: ByteArray, offset: Int, length: Int): Int = handle.write(data, offset, length)

    override fun signalWakeup() = handle.signalWakeup()

    override fun close() = handle.close()
}

val DefaultSerialTransportOpener: SerialTransportOpener = { portPath, baudRate, beforeOpen ->
    SerialPortHandle.openTakingOver(portPath, baudRate, beforeOpen)?.let(::SerialPortHandleTransport)
}
