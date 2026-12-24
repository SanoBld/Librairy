package com.sanobld.suite.library

import com.sanobld.suite.SuiteContainer
import com.sanobld.suite.core.IoDispatcher
import com.sanobld.suite.core.platformKey
import com.sanobld.suite.data.Prefs
import com.sanobld.suite.ui.components.M3Overlay
import com.sanobld.suite.update.InstallResult
import com.sanobld.suite.update.PackageKind
import com.sanobld.suite.update.Release
import com.sanobld.suite.update.ReleaseSource
import com.sanobld.suite.update.Releases
import com.sanobld.suite.update.UpdatePlatform
import com.sanobld.suite.update.Updater
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class LibraryData(
    val loading: Boolean = false,
    /** True once GitHub answered. */
    val answered: Boolean = false,
    /** The newest release, null when nothing was published. */
    val latest: Release? = null,
    /** Every release, for the older versions. */
    val history: List<Release> = emptyList(),
    /** Installed version of each app, by id. */
    val installed: Map<String, String> = emptyMap(),
    /** Part of the download done, by app id. */
    val progress: Map<String, Float> = emptyMap(),
    /** Text key of what went wrong, for the whole page and for one app. */
    val problem: String? = null,
    val appProblems: Map<String, String> = emptyMap(),
) {
    fun hasUpdate(app: CatalogApp): Boolean {
        val mine = installed[app.id] ?: return false
        val there = latest ?: return false
        return Releases.compare(there.version, mine) > 0
    }
}

/** What the library knows. [releases] and [versionOf] are replaced in tests. */
class Library(
    private val releases: suspend () -> List<Release> = ReleaseSource::releases,
    private val versionOf: (CatalogApp) -> String? = Installed::version,
) {
    private val _data = MutableStateFlow(LibraryData())
    val data: StateFlow<LibraryData> = _data

    /** Reads again what is installed. */
    suspend fun readInstalled() {
        val found = withContext(IoDispatcher) { Catalog.mapNotNull { a -> versionOf(a)?.let { a.id to it } }.toMap() }
        _data.update { it.copy(installed = found) }
    }

    /** Asks GitHub for the newest release. */
    suspend fun refresh() {
        if (_data.value.loading) return
        _data.update { it.copy(loading = true, problem = null) }
        try {
            val beta = SuiteContainer.instance.settings.get(Prefs.updateBeta)
            val all = releases()
            val latest = Releases.latest(all, beta)
            _data.update { it.copy(loading = false, answered = true, latest = latest, history = all) }
        } catch (e: CancellationException) {
            _data.update { it.copy(loading = false) }
            throw e
        } catch (e: Exception) {
            _data.update { it.copy(loading = false, problem = Updater.problemOf(e)) }
        }
    }

    /** Downloads [app] and opens its installer, or the release page where nothing can be installed. */
    fun install(app: CatalogApp, release: Release? = _data.value.latest) {
        if (release == null) return
        if (app.id in _data.value.progress) return
        val kind = UpdatePlatform.systemKind()
        val asset = release.asset(Releases.assetName(app.fileName, platformKey(), kind))
        if (asset == null || kind == PackageKind.None) {
            M3Overlay.openUrl(release.pageUrl)
            return
        }
        val mine = _data.value.installed[app.id]
        // Android refuses to go back to an older version: the browser saves the file, to install after removing the app
        if (kind == PackageKind.Apk && mine != null && Releases.compare(release.version, mine) < 0) {
            M3Overlay.openUrl(asset.url)
            return
        }
        val update = mine != null
        _data.update { it.copy(progress = it.progress + (app.id to 0f), appProblems = it.appProblems - app.id) }
        SuiteContainer.instance.appScope.launch {
            val problem = try {
                val path = ReleaseSource.download(asset, UpdatePlatform.downloadDir()) { p ->
                    _data.update { it.copy(progress = it.progress + (app.id to p)) }
                }
                when (UpdatePlatform.install(path, kind, update = update, self = false)) {
                    InstallResult.Started -> null
                    InstallResult.NeedsPermission -> "upd_allow"
                    InstallResult.Failed -> "upd_install_failed"
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                Updater.problemOf(e)
            }
            _data.update {
                it.copy(progress = it.progress - app.id, appProblems = if (problem == null) it.appProblems else it.appProblems + (app.id to problem))
            }
        }
    }
}
