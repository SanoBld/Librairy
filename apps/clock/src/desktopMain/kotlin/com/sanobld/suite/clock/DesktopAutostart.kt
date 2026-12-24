package com.sanobld.suite.clock

import java.io.File
import java.util.concurrent.TimeUnit

/** Opens the clock, without its window, when the person signs in. Only for an installed app. */
internal class DesktopAutostart private constructor(private val entry: Entry) : Autostart {
    override var enabled: Boolean
        get() = runCatching { entry.exists() }.getOrDefault(false)
        set(value) {
            runCatching { if (value) entry.add() else entry.remove() }
        }

    internal interface Entry {
        fun exists(): Boolean
        fun add()
        fun remove()
    }

    /** macOS and Linux: one file in a folder the system reads. */
    internal class FileEntry(private val file: File, private val content: String) : Entry {
        override fun exists() = file.isFile
        override fun add() {
            file.parentFile.mkdirs()
            file.writeText(content)
        }
        override fun remove() {
            file.delete()
        }
    }

    /** Windows: the "Run" key of the person. It goes through a .reg file, which needs no quoting on a command line. */
    private class RunKey(private val app: String) : Entry {
        private val key = "HKEY_CURRENT_USER\\Software\\Microsoft\\Windows\\CurrentVersion\\Run"

        private fun reg(vararg args: String): Boolean {
            val p = ProcessBuilder("reg", *args).redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start()
            return p.waitFor(5, TimeUnit.SECONDS) && p.exitValue() == 0
        }

        override fun exists() = reg("query", key, "/v", NAME)
        override fun add() {
            val file = File.createTempFile("clock", ".reg")
            try {
                file.writeText(regFile(key, app), Charsets.UTF_16)
                reg("import", file.path)
            } finally {
                file.delete()
            }
        }
        override fun remove() {
            reg("delete", key, "/v", NAME, "/f")
        }
    }

    companion object {
        private const val NAME = "Librairy.clock"

        fun create(): DesktopAutostart? {
            // Set by the launcher of an installed app; missing when it runs from the sources
            val app = System.getenv("APPIMAGE") ?: System.getProperty("jpackage.app-path") ?: return null
            val os = System.getProperty("os.name").lowercase()
            val home = System.getProperty("user.home")
            return DesktopAutostart(
                when {
                    os.contains("win") -> RunKey(app)
                    os.contains("mac") -> FileEntry(File(home, "Library/LaunchAgents/com.sanobld.suite.clock.plist"), plist(app))
                    else -> FileEntry(File(System.getenv("XDG_CONFIG_HOME") ?: "$home/.config", "autostart/librairy-clock.desktop"), desktopEntry(app))
                },
            )
        }

        internal fun regFile(key: String, app: String): String =
            "Windows Registry Editor Version 5.00\r\n\r\n[$key]\r\n\"$NAME\"=\"\\\"${app.replace("\\", "\\\\")}\\\" --hidden\"\r\n"

        internal fun plist(app: String): String {
            val safe = app.replace("&", "&amp;").replace("<", "&lt;")
            return """
                <?xml version="1.0" encoding="UTF-8"?>
                <!DOCTYPE plist PUBLIC "-//Apple//DTD PLIST 1.0//EN" "http://www.apple.com/DTDs/PropertyList-1.0.dtd">
                <plist version="1.0"><dict>
                <key>Label</key><string>com.sanobld.suite.clock</string>
                <key>ProgramArguments</key><array><string>$safe</string><string>--hidden</string></array>
                <key>RunAtLoad</key><true/>
                </dict></plist>
            """.trimIndent() + "\n"
        }

        internal fun desktopEntry(app: String): String {
            val safe = app.replace("\\", "\\\\\\\\").replace("\"", "\\\\\"").replace("$", "\\\\$").replace("`", "\\\\`").replace("%", "%%")
            return "[Desktop Entry]\nType=Application\nName=Horloge\nExec=\"$safe\" --hidden\nX-GNOME-Autostart-enabled=true\n"
        }
    }
}
