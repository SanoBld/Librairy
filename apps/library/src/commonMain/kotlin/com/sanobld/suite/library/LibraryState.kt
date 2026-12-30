package com.sanobld.suite.library

import com.sanobld.suite.SuiteContainer
import com.sanobld.suite.core.AppJson
import com.sanobld.suite.core.IoDispatcher
import com.sanobld.suite.core.asItems
import com.sanobld.suite.core.get
import com.sanobld.suite.core.parseJson
import com.sanobld.suite.core.platformKey
import com.sanobld.suite.core.text
import com.sanobld.suite.data.Prefs
import com.sanobld.suite.data.StringPref
import com.sanobld.suite.ui.components.M3Overlay
import com.sanobld.suite.update.InstallResult
import com.sanobld.suite.update.PackageKind
import com.sanobld.suite.update.RateLimited
import com.sanobld.suite.update.Release
import com.sanobld.suite.update.ReleaseSource
import com.sanobld.suite.update.Releases
import com.sanobld.suite.update.UpdatePlatform
import com.sanobld.suite.update.Updater
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** The apps the person added, and the package names found in downloaded files. */
internal val addedApps = StringPref("library_added_apps")

data class SearchData(
    val query: String = "",
    val running: Boolean = false,
    val results: List<Found> = emptyList(),
    /** Sources that did not answer. */
    val failed: List<SourceKind> = emptyList(),
    /** Text key of what went wrong. */
    val problem: String? = null,
    val done: Boolean = false,
)

data class LibraryData(
    val loading: Boolean = false,
    /** True once the sources answered. */
    val answered: Boolean = false,
    /** Every app: the suite, LastStats, then what the person added. */
    val apps: List<CatalogApp> = Catalog + LastStats,
    /** Releases of each source, by [Source.key]. */
    val releases: Map<String, List<Release>> = emptyMap(),
    val beta: Boolean = false,
    /** Installed version of each app, by id. */
    val installed: Map<String, String> = emptyMap(),
    val sizes: Map<String, Long> = emptyMap(),
    val downloads: Long = 0,
    val free: Long? = null,
    /** Part of the download done, by app id. */
    val progress: Map<String, Float> = emptyMap(),
    /** Text key of what went wrong, for the whole page and for one app. */
    val problem: String? = null,
    val appProblems: Map<String, String> = emptyMap(),
) {
    /** Versions of [app] this device can get, newest first. */
    fun history(app: CatalogApp): List<Release> {
        val all = releases[app.source.key].orEmpty()
        val kind = UpdatePlatform.systemKind()
        if (app.inSuite) return Releases.history(all, app.fileName, platformKey(), kind)
        return all.filter { kind == PackageKind.None || Picker.file(app, it, platformKey(), kind) != null }
            .sortedWith { a, b -> Releases.compare(b.version, a.version) }
    }

    fun latest(app: CatalogApp): Release? = Releases.latest(history(app), beta)

    fun hasUpdate(app: CatalogApp): Boolean {
        val mine = installed[app.id] ?: return false
        val there = latest(app)?.version?.ifEmpty { null } ?: return false
        return Releases.compare(there, mine) > 0
    }
}

/** What the library knows. [releases] and [versionOf] are replaced in tests. */
class Library(
    private val releases: suspend (Source) -> List<Release> = Sources::releases,
    private val versionOf: (CatalogApp) -> String? = Installed::version,
    private val web: suspend (String) -> String = ReleaseSource::text,
) {
    private val _data = MutableStateFlow(LibraryData())
    val data: StateFlow<LibraryData> = _data
    private val _search = MutableStateFlow(SearchData())
    val search: StateFlow<SearchData> = _search

    private val settings get() = SuiteContainer.instance.settings

    /** Reads again the list, what is installed and the room it takes. */
    suspend fun readInstalled() {
        val apps = Catalog + LastStats + readAdded(settings.get(addedApps))
        val (found, sizes, room) = withContext(IoDispatcher) {
            val found = apps.mapNotNull { a -> (versionOf(a) ?: a.downloaded.ifEmpty { null })?.let { a.id to it } }.toMap()
            val sizes = apps.filter { it.id in found }.mapNotNull { a -> Installed.size(a)?.let { a.id to it } }.toMap()
            Triple(found, sizes, Downloads.size() to Downloads.free())
        }
        _data.update { it.copy(apps = apps, installed = found, sizes = sizes, downloads = room.first, free = room.second) }
    }

    /** Asks every source for its releases. One that fails keeps what it said before. */
    suspend fun refresh() {
        if (_data.value.loading) return
        _data.update { it.copy(loading = true, problem = null, beta = settings.get(Prefs.updateBeta)) }
        val sources = _data.value.apps.map { it.source }.distinctBy { it.key }
        var problem: String? = null
        try {
            val answers = coroutineScope {
                sources.map { source ->
                    async {
                        try {
                            source.key to releases(source)
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            problem = Updater.problemOf(e)
                            null
                        }
                    }
                }.awaitAll()
            }.filterNotNull().toMap()
            _data.update { it.copy(loading = false, answered = true, releases = it.releases + answers, problem = problem) }
        } catch (e: CancellationException) {
            _data.update { it.copy(loading = false) }
            throw e
        }
    }

    suspend fun search(query: String, kinds: List<SourceKind>) {
        if (query.isBlank()) return
        _search.value = SearchData(query = query, running = true)
        // A pasted address or "owner/name" is its own answer
        val direct = Sources.read(query)
        if (direct != null) {
            val name = if (direct.kind == SourceKind.Link) Sources.fileOf(direct.ref) else direct.ref.substringAfterLast('/')
            _search.value = SearchData(query = query, results = listOf(Found(direct, name, direct.pageUrl, 0)), done = true)
            return
        }
        val failed = mutableListOf<SourceKind>()
        var problem: String? = null
        val results = coroutineScope {
            kinds.map { kind ->
                async {
                    val url = Sources.searchUrl(kind, query.trim()) ?: return@async emptyList()
                    try {
                        Sources.results(kind, web(url))
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        failed += kind
                        problem = if (e is RateLimited) "upd_limit" else Updater.problemOf(e)
                        emptyList()
                    }
                }
            }.awaitAll()
        }
        // One of each source in turn, so none hides the others
        val mixed = (0 until (results.maxOfOrNull { it.size } ?: 0)).flatMap { i -> results.mapNotNull { it.getOrNull(i) } }
        _search.value = SearchData(query = query, results = mixed, failed = failed, problem = problem.takeIf { mixed.isEmpty() }, done = true)
    }

    fun isListed(source: Source): Boolean = _data.value.apps.any { it.source.key == source.key }

    /** Adds a project to the list. */
    suspend fun add(found: Found) {
        if (isListed(found.source)) return
        val file = if (found.source.kind == SourceKind.Link) Sources.fileOf(found.source.ref) else found.name
        val app = added(found.source, file, found.description)
        save(readAdded(settings.get(addedApps)) + app)
        readInstalled()
        _data.update { it.copy(answered = false) }
        refresh()
    }

    /** Takes [app] out of the list; it stays on the device. */
    suspend fun forget(app: CatalogApp) {
        save(readAdded(settings.get(addedApps)).filter { it.id != app.id })
        readInstalled()
    }

    private fun save(apps: List<CatalogApp>) = settings.put(addedApps, writeAdded(apps))

    private fun change(app: CatalogApp, with: (CatalogApp) -> CatalogApp) {
        if (!app.added) return
        save(readAdded(settings.get(addedApps)).map { if (it.id == app.id) with(it) else it })
    }

    fun clearDownloads() {
        if (_data.value.progress.isNotEmpty()) return
        Downloads.clear()
        _data.update { it.copy(downloads = Downloads.size(), free = Downloads.free()) }
    }

    /** Downloads [app] and opens its installer, or the release page where nothing can be installed. */
    fun install(app: CatalogApp, release: Release? = _data.value.latest(app)) {
        if (release == null) return
        if (app.id in _data.value.progress) return
        val kind = UpdatePlatform.systemKind()
        val asset = Picker.file(app, release, platformKey(), kind)
        if (asset == null) {
            M3Overlay.openUrl(release.pageUrl)
            return
        }
        val mine = _data.value.installed[app.id]
        // Android refuses to go back to an older version: the browser saves the file, to install after removing the app
        if (kind == PackageKind.Apk && mine != null && release.version.isNotEmpty() && Releases.compare(release.version, mine) < 0) {
            M3Overlay.openUrl(asset.url)
            return
        }
        val update = mine != null
        _data.update { it.copy(progress = it.progress + (app.id to 0f), appProblems = it.appProblems - app.id) }
        SuiteContainer.instance.appScope.launch {
            val problem = try {
                // A folder for each app: two projects can give their files the same name
                val path = ReleaseSource.download(asset, UpdatePlatform.downloadDir() + "/" + app.id) { p ->
                    _data.update { it.copy(progress = it.progress + (app.id to p)) }
                }
                val packageName = Installed.packageOf(path)
                when (UpdatePlatform.install(path, kind, update = update, self = false)) {
                    InstallResult.Started -> {
                        change(app) {
                            // Where the system can tell the version, it is asked instead
                            if (packageName != null) it.copy(packageName = packageName) else it.copy(downloaded = release.version)
                        }
                        null
                    }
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
            readInstalled()
        }
    }
}

/** An app added by the person. On computers Librairy cannot know where an unknown program goes. */
internal fun added(source: Source, name: String, description: String, packageName: String = "", downloaded: String = "") = CatalogApp(
    id = "added_" + source.key.map { if (it.isLetterOrDigit()) it else '_' }.joinToString(""),
    fileName = name,
    description = description,
    packageName = packageName,
    linuxPackage = "",
    source = source,
    added = true,
    downloaded = downloaded,
)

internal fun writeAdded(apps: List<CatalogApp>): String = AppJson.encodeToString(
    kotlinx.serialization.json.JsonArray.serializer(),
    buildJsonArray {
        apps.forEach { a ->
            add(
                buildJsonObject {
                    put("kind", a.source.kind.name)
                    put("ref", a.source.ref)
                    put("name", a.fileName)
                    put("description", a.description)
                    put("package", a.packageName)
                    put("downloaded", a.downloaded)
                },
            )
        }
    },
)

internal fun readAdded(json: String): List<CatalogApp> = parseJson(json).asItems().mapNotNull { a ->
    val kind = SourceKind.entries.firstOrNull { it.name == a["kind"].text() && it != SourceKind.Suite } ?: return@mapNotNull null
    val ref = a["ref"].text().ifEmpty { return@mapNotNull null }
    added(Source(kind, ref), a["name"].text(), a["description"].text(), a["package"].text(), a["downloaded"].text())
}.distinctBy { it.id }
