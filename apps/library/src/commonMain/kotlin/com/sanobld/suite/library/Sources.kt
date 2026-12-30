package com.sanobld.suite.library

import com.sanobld.suite.core.asArray
import com.sanobld.suite.core.asItems
import com.sanobld.suite.core.asObject
import com.sanobld.suite.core.bool
import com.sanobld.suite.core.get
import com.sanobld.suite.core.long
import com.sanobld.suite.core.parseJson
import com.sanobld.suite.core.path
import com.sanobld.suite.core.text
import com.sanobld.suite.update.Release
import com.sanobld.suite.update.ReleaseAsset
import com.sanobld.suite.update.ReleaseSource
import com.sanobld.suite.update.Releases

/** One project found by the search. */
data class Found(val source: Source, val name: String, val description: String, val stars: Long)

object Sources {
    private val fileEndings = listOf(".apk", ".exe", ".msi", ".dmg", ".deb", ".rpm")

    /** Reads what a person types or pastes. Null when it is not a project or a file Librairy knows. */
    fun read(input: String): Source? {
        val text = input.trim().removeSuffix("/")
        if (text.isEmpty() || ' ' in text) return null
        if (text.startsWith("https://") && fileEndings.any { text.substringBefore('?').lowercase().endsWith(it) }) return Source(SourceKind.Link, text)
        val bare = text.removePrefix("https://").removePrefix("http://").removePrefix("www.")
        val host = bare.substringBefore('/')
        val parts = bare.substringAfter('/', "").substringBefore('?').substringBefore('#').split('/').filter { it.isNotEmpty() }
        fun project(kind: SourceKind, p: List<String>) =
            if (p.size < 2) null else Source(kind, p[0] + "/" + p[1].removeSuffix(".git")).takeIf { safe(it.ref) }
        return when (host.lowercase()) {
            "github.com" -> project(SourceKind.GitHub, parts)
            "codeberg.org" -> project(SourceKind.Codeberg, parts)
            // Groups can be nested: everything before "/-/" is the project
            "gitlab.com" -> parts.takeWhile { it != "-" }.takeIf { it.size >= 2 }?.joinToString("/")?.takeIf(::safe)?.let { Source(SourceKind.GitLab, it) }
            "f-droid.org" -> parts.lastOrNull()?.takeIf { '.' in it && safe(it) }?.let { Source(SourceKind.FDroid, it) }
            // "owner/name" alone means GitHub
            else -> if (text == bare && '.' !in host && parts.size == 1) project(SourceKind.GitHub, listOf(host) + parts) else null
        }
    }

    private fun safe(ref: String) = Regex("[A-Za-z0-9_./-]+").matches(ref) && ".." !in ref

    /** Percent-encodes what goes into an address. */
    private fun encode(text: String): String = text.encodeToByteArray().joinToString("") { byte ->
        val c = (byte.toInt() and 0xff)
        if (c.toChar() in 'a'..'z' || c.toChar() in 'A'..'Z' || c.toChar() in '0'..'9' || c.toChar() in "-_.~") c.toChar().toString()
        else "%" + c.toString(16).uppercase().padStart(2, '0')
    }

    suspend fun releases(source: Source): List<Release> = when (source.kind) {
        SourceKind.Suite -> ReleaseSource.releases()
        SourceKind.GitHub -> Releases.parse(ReleaseSource.text("https://api.github.com/repos/${source.ref}/releases?per_page=30"))
        SourceKind.Codeberg -> Releases.parse(ReleaseSource.text("https://codeberg.org/api/v1/repos/${source.ref}/releases?limit=30"))
        SourceKind.GitLab -> gitlab(ReleaseSource.text("https://gitlab.com/api/v4/projects/${encode(source.ref)}/releases?per_page=30"))
        SourceKind.FDroid -> fdroid(source.ref, ReleaseSource.text("https://f-droid.org/api/v1/packages/${source.ref}"))
        // A lone file has no version: it can be installed, not watched
        SourceKind.Link -> listOf(Release("", source.ref, "", false, listOf(ReleaseAsset(fileOf(source.ref), source.ref, 0, null))))
    }

    fun fileOf(url: String): String = url.substringBefore('?').substringAfterLast('/')

    fun gitlab(json: String): List<Release> = requireNotNull(parseJson(json).asArray()).mapNotNull { it.asObject() }.map { r ->
        Release(
            version = Releases.versionOf(r["tag_name"].text()),
            pageUrl = r.path("_links", "self").text(),
            notes = r["description"].text(),
            beta = r["upcoming_release"].bool(),
            date = r["released_at"].text().take(10),
            assets = r.path("assets", "links").asItems().map { a ->
                val url = a["direct_asset_url"].text().ifEmpty { a["url"].text() }
                // The name of a link is free text: the address says what kind of file it is
                val fromUrl = fileOf(url)
                val name = if (fileEndings.any { fromUrl.lowercase().endsWith(it) }) fromUrl else a["name"].text().replace('/', '-')
                ReleaseAsset(name, url, 0, null)
            },
        )
    }

    fun fdroid(packageName: String, json: String): List<Release> {
        val data = parseJson(json)
        val suggested = data["suggestedVersionCode"].long()
        return data["packages"].asItems().map { p ->
            val code = p["versionCode"].long()
            val file = "${packageName}_$code.apk"
            Release(
                version = p["versionName"].text(),
                pageUrl = "https://f-droid.org/packages/$packageName/",
                notes = "",
                // Newer than what F-Droid advises: a test version
                beta = suggested > 0 && code > suggested,
                assets = listOf(ReleaseAsset(file, "https://f-droid.org/repo/$file", 0, null)),
            )
        }
    }

    fun searchUrl(kind: SourceKind, query: String): String? {
        val q = encode(query)
        return when (kind) {
            SourceKind.GitHub -> "https://api.github.com/search/repositories?q=$q&per_page=10"
            SourceKind.GitLab -> "https://gitlab.com/api/v4/projects?search=$q&order_by=star_count&per_page=10"
            SourceKind.Codeberg -> "https://codeberg.org/api/v1/repos/search?q=$q&sort=stars&order=desc&limit=10"
            SourceKind.FDroid -> "https://search.f-droid.org/api/search_apps?q=$q"
            else -> null
        }
    }

    fun results(kind: SourceKind, json: String): List<Found> {
        val data = parseJson(json)
        return when (kind) {
            SourceKind.GitHub -> data["items"].asItems().map {
                Found(Source(kind, it["full_name"].text()), it["name"].text(), it["description"].text(), it["stargazers_count"].long())
            }
            SourceKind.Codeberg -> data["data"].asItems().map {
                Found(Source(kind, it["full_name"].text()), it["name"].text(), it["description"].text(), it["stars_count"].long())
            }
            SourceKind.GitLab -> data.asItems().map {
                Found(Source(kind, it["path_with_namespace"].text()), it["name"].text(), it["description"].text(), it["star_count"].long())
            }
            SourceKind.FDroid -> data["apps"].asItems().take(10).map {
                Found(Source(kind, it["url"].text().trimEnd('/').substringAfterLast('/')), it["name"].text(), it["summary"].text(), 0)
            }
            else -> emptyList()
        }.filter { it.source.ref.isNotEmpty() && safe(it.source.ref) }
    }
}
