package com.sanobld.suite.update

/** What happened when a downloaded file was handed to the system. */
enum class InstallResult {
    /** The installer is open. */
    Started,

    /** The system settings were opened: the person must allow installs, then ask again. */
    NeedsPermission,

    Failed,
}

/** What each system does for the updates. */
expect object UpdatePlatform {
    /** Name of this app in the file names of a release ("Horloge"), or null when unknown (tests). */
    fun fileName(): String?

    /** What this copy of the app can be updated with. [PackageKind.None]: from the release page. */
    fun selfKind(): PackageKind

    /** What this system installs for another app of the suite. */
    fun systemKind(): PackageKind

    /** The release file like this copy, when it cannot replace itself (portable zip, AppImage, iPhone). */
    fun portableName(app: String): String?

    fun downloadDir(): String

    /**
     * Opens the installer of [path]. [update]: the app is already installed. [self]: it is this app, which
     * then stops if the installer needs it to (Windows).
     */
    fun install(path: String, kind: PackageKind, update: Boolean, self: Boolean): InstallResult

    /** Notifications of new versions while the app is closed (Android only). */
    val canNotify: Boolean

    fun requestNotificationPermission()

    /** Looks for a new version once a day in the background, or stops doing it. */
    fun schedule(on: Boolean)

    fun notify(title: String, text: String)
}
