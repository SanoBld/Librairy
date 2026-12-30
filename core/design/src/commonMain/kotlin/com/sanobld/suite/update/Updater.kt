package com.sanobld.suite.update

import com.sanobld.suite.SuiteContainer
import com.sanobld.suite.core.platformKey
import com.sanobld.suite.core.tx
import com.sanobld.suite.data.Prefs
import com.sanobld.suite.ui.components.M3Overlay
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import okio.FileSystem
import okio.Path.Companion.toPath
import okio.SYSTEM
import kotlin.time.Clock

/** Where the search for a new version of this app stands. */
data class UpdateState(
    val checking: Boolean = false,
    /** True once GitHub answered since the app started. */
    val checked: Boolean = false,
    /** A release newer than this app, or null. */
    val release: Release? = null,
    /** Every release there is, for the older versions. */
    val history: List<Release> = emptyList(),
    /** Nothing was published yet. */
    val nothingPublished: Boolean = false,
    /** Part of the file already downloaded, null when no download runs. */
    val progress: Float? = null,
    /** Key of a text that says what went wrong. */
    val problem: String? = null,
)

/** Keeps this app up to date. The settings page, the start of the app and the background job all go through it. */
object Updater {
    private const val DAY = 24 * 60 * 60_000L

    private val _state = MutableStateFlow(UpdateState())
    val state: StateFlow<UpdateState> = _state

    /** Goes up each time something asks for the updates page (a tap on the notification). */
    internal val openRequests = MutableStateFlow(0)

    fun askForPage() {
        openRequests.value++
    }

    /** False in tests and in a build that does not know its own file name: nothing is shown then. */
    val supported: Boolean get() = UpdatePlatform.fileName() != null

    /** Called once when the app starts. */
    internal fun start(container: SuiteContainer) {
        if (!supported) return
        val settings = container.settings
        val seen = settings.get(Prefs.updateSeen)
        // Installed since the last start: the downloaded file is of no use any more
        if (seen.isEmpty() || Releases.compare(seen, container.app.version) <= 0) {
            runCatching { FileSystem.SYSTEM.deleteRecursively(UpdatePlatform.downloadDir().toPath(), mustExist = false) }
        }
        container.appScope.launch {
            settings.flow(Prefs.updateAuto).map { it && settings.get(Prefs.updateNotify) }.distinctUntilChanged()
                .collect { UpdatePlatform.schedule(it) }
        }
        container.appScope.launch {
            settings.flow(Prefs.updateNotify).distinctUntilChanged()
                .collect { UpdatePlatform.schedule(it && settings.get(Prefs.updateAuto)) }
        }
        if (settings.get(Prefs.updateAuto)) {
            container.appScope.launch {
                // Not more than twice a day, unless a newer version was already seen and not installed
                val recent = now() - settings.get(Prefs.updateLastCheck) < DAY / 2
                if (!recent || (seen.isNotEmpty() && Releases.compare(seen, container.app.version) > 0)) check()
            }
        }
    }

    private fun now() = Clock.System.now().toEpochMilliseconds()

    suspend fun check() {
        val container = SuiteContainer.instance
        if (_state.value.checking || _state.value.progress != null) return
        _state.update { it.copy(checking = true, problem = null) }
        try {
            val all = ReleaseSource.releases()
            val latest = Releases.latestOf(all, UpdatePlatform.fileName().orEmpty(), platformKey(), UpdatePlatform.selfKind(), container.settings.get(Prefs.updateBeta))
            val newer = latest?.takeIf { Releases.compare(it.version, container.app.version) > 0 }
            container.settings.put(Prefs.updateLastCheck, now())
            container.settings.put(Prefs.updateSeen, newer?.version ?: "")
            _state.value = UpdateState(checked = true, release = newer, history = all, nothingPublished = latest == null)
        } catch (e: CancellationException) {
            _state.update { it.copy(checking = false) }
            throw e
        } catch (e: Exception) {
            _state.update { it.copy(checking = false, problem = problemOf(e)) }
        }
    }

    /** The text key for a failed question or download. */
    fun problemOf(e: Throwable): String = if (e is RateLimited) "upd_busy" else "upd_failed"

    /** Downloads the new version and opens its installer, or the release page where nothing can be installed. */
    fun install(release: Release? = _state.value.release) {
        if (release == null || _state.value.progress != null) return
        val kind = UpdatePlatform.selfKind()
        val asset = UpdatePlatform.fileName()?.let { release.file(it, platformKey(), kind) }
        if (asset == null) {
            // A copy that cannot replace itself (portable, iPhone): the same kind of file, else the release page
            val same = UpdatePlatform.fileName()?.let { release.asset(UpdatePlatform.portableName(it)) }
            M3Overlay.openUrl(same?.url ?: release.pageUrl)
            return
        }
        // Android refuses to go back to an older version: the browser saves the file, to install after removing the app
        if (kind == PackageKind.Apk && Releases.compare(release.version, SuiteContainer.instance.app.version) < 0) {
            M3Overlay.openUrl(asset.url)
            return
        }
        _state.update { it.copy(progress = 0f, problem = null) }
        SuiteContainer.instance.appScope.launch {
            val problem = try {
                val path = ReleaseSource.download(asset, UpdatePlatform.downloadDir()) { p -> _state.update { it.copy(progress = p) } }
                when (UpdatePlatform.install(path, kind, update = true, self = true)) {
                    InstallResult.Started -> null
                    InstallResult.NeedsPermission -> "upd_allow"
                    InstallResult.Failed -> "upd_install_failed"
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                problemOf(e)
            }
            _state.update { it.copy(progress = null, problem = problem) }
        }
    }

    /** Forgets what was found: the person changed the channel. */
    fun reset() {
        _state.value = UpdateState()
    }

    /** The background job: looks, and tells the person once about each new version. */
    suspend fun checkInBackground() {
        val settings = SuiteContainer.instance.settings
        if (!settings.get(Prefs.updateAuto) || !settings.get(Prefs.updateNotify)) return
        check()
        val release = _state.value.release ?: return
        if (settings.get(Prefs.updateNotified) == release.version) return
        val name = SuiteContainer.instance.app.name()
        UpdatePlatform.notify(tx("upd_available", mapOf("v" to release.version)), tx("upd_notice", mapOf("app" to name)))
        settings.put(Prefs.updateNotified, release.version)
    }
}
