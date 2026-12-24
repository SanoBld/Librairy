package com.sanobld.suite.desktop

import com.sanobld.suite.SuiteContainer
import com.sanobld.suite.core.appDataDirectory
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.io.File
import java.io.RandomAccessFile
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.nio.channels.FileLock
import java.util.UUID
import kotlin.concurrent.thread

/** The window of an app that goes on without it (SuiteApp.keepsRunning). */
object DesktopPresence {
    private val _showRequests = MutableStateFlow(0)
    internal val showRequests: StateFlow<Int> = _showRequests

    /** Sends a system notification. Set while the app has an icon next to the system clock. */
    @Volatile
    internal var notifier: ((title: String, text: String) -> Unit)? = null

    /** Brings the window back in front, hidden or minimized. From any thread. */
    fun show() {
        _showRequests.value++
    }

    /** False when the system has no place for it: the app then shows the message itself. */
    fun notify(title: String, text: String): Boolean {
        val send = notifier ?: return false
        send(title, text)
        return true
    }

    // Kept for the life of the process: the system frees the lock when it ends, even after a crash
    private var lock: FileLock? = null

    /**
     * True when this is the only copy of the app. Else the running copy shows its window, and this one must stop.
     * The two talk through a local port whose number and password are in the folder of the app.
     */
    internal fun claim(): Boolean {
        val folder = File(appDataDirectory())
        val address = File(folder, "instance.address")
        try {
            val taken = RandomAccessFile(File(folder, "instance.lock"), "rw").channel.tryLock()
            if (taken == null) {
                val (port, word) = address.readText().split(' ')
                Socket(InetAddress.getLoopbackAddress(), port.toInt()).use { it.getOutputStream().write((word + "\n").toByteArray()) }
                return false
            }
            lock = taken
            val server = ServerSocket(0, 4, InetAddress.getLoopbackAddress())
            val word = UUID.randomUUID().toString()
            address.writeText("${server.localPort} $word")
            address.setReadable(false, false)
            address.setReadable(true, true)
            thread(isDaemon = true, name = "${SuiteContainer.appId}-instance") {
                while (true) runCatching {
                    server.accept().use { s ->
                        s.soTimeout = 1000
                        if (s.getInputStream().bufferedReader().readLine() == word) show()
                    }
                }
            }
        } catch (_: Exception) {
            // A folder that cannot be locked, or a copy that does not answer: better two windows than none
        }
        return true
    }
}
