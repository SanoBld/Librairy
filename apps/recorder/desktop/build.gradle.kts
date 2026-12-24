plugins {
    id("suite.desktop")
}

compose.desktop.application.nativeDistributions {
    // Needed by the server of the speech models
    modules("jdk.crypto.ec")
    macOS.infoPlist {
        // Without this text macOS closes the app when it opens the microphone
        extraKeysRawXml = """
            <key>NSMicrophoneUsageDescription</key>
            <string>Used to make your recordings. They stay on this computer.</string>
        """.trimIndent()
    }
}
