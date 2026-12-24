package com.sanobld.suite.files

import com.sanobld.suite.core.tx
import com.sanobld.suite.files.data.Cloud
import com.sanobld.suite.files.data.CloudEntry
import com.sanobld.suite.files.data.cloudName
import com.sanobld.suite.files.data.freeName
import com.sanobld.suite.ui.components.M3Overlay
import okio.ByteString.Companion.encodeUtf8
import okio.Path.Companion.toPath

/** Where the copy of an online file is kept to be looked at. Emptied when the app starts and on signing out. */
fun Explorer.cloudCache(cloud: Cloud? = null): String = "$dataDir/cloud-cache" + if (cloud == null) "" else "/${cloud.kind.id}"

fun Explorer.clearCloudCache(cloud: Cloud? = null) {
    runCatching { engine.fs.deleteRecursively(cloudCache(cloud).toPath(), mustExist = false) }
}

/** Downloads a file for the viewers, then hands its path to [shown]. */
fun Explorer.openOnline(cloud: Cloud, file: CloudEntry, shown: (String) -> Unit) = task(tx("files_cl_downloading")) { progress ->
    val target = "${cloudCache(cloud)}/${file.id.encodeUtf8().sha256().hex().take(16)}/${cloudName(file.name)}"
    cloud.download(file, engine.fs, target) { progress(file.name, it, file.size) }
    shown(target)
}

/** Brings a file or a whole folder to the downloads of the device. Nothing already there is replaced. */
fun Explorer.downloadOnline(cloud: Cloud, file: CloudEntry) = task(tx("files_cl_downloading")) { progress ->
    val into = places().firstOrNull { it.id == "downloads" }?.path ?: volumeList().first().path
    val written = mutableListOf<String>()
    suspend fun take(entry: CloudEntry, folder: String) {
        val name = freeName(cloudName(entry.name), entry.dir) { engine.exists(engine.child(folder, it)) }
        val target = engine.child(folder, name)
        if (entry.dir) {
            engine.fs.createDirectories(target.toPath())
            cloud.list(entry.id).forEach { take(it, target) }
        } else {
            cloud.download(entry, engine.fs, target) { progress(entry.name, it, entry.size) }
            written += target
        }
    }
    take(file, into)
    filesChanged(written)
    M3Overlay.toast(tx("files_cl_downloaded", mapOf("place" to displayPath(into))))
}

/** Sends files and folders of the device into an online folder. They stay on the device. */
fun Explorer.uploadOnline(cloud: Cloud, folder: String, paths: List<String>, done: () -> Unit = {}) = task(tx("files_cl_uploading")) { progress ->
    suspend fun send(path: String, into: String) {
        val entry = engine.entry(path) ?: return
        // A link could lead anywhere: it is not followed
        if (entry.link) return
        if (entry.dir) {
            val made = cloud.createFolder(into, entry.name)
            engine.fs.list(path.toPath()).forEach { send(it.toString(), made) }
        } else {
            cloud.upload(into, entry.name, engine.fs, path) { progress(entry.name, it, entry.size) }
        }
    }
    try {
        paths.forEach { send(it, folder) }
        M3Overlay.toast(tx("files_cl_uploaded"))
    } finally {
        done()
    }
}
