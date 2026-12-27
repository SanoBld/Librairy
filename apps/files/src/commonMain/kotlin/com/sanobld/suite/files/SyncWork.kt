package com.sanobld.suite.files

import com.sanobld.suite.core.tx
import com.sanobld.suite.files.data.CloudKind
import com.sanobld.suite.files.data.FolderSync
import com.sanobld.suite.files.data.SyncPair
import com.sanobld.suite.files.data.syncStateName
import com.sanobld.suite.ui.components.M3Overlay
import okio.Path.Companion.toPath

fun Explorer.syncPairs(): List<SyncPair> = paths(FilesPrefs.sync).mapNotNull(SyncPair::decode)

private fun Explorer.syncState(pair: SyncPair) = "$dataDir/sync/${syncStateName(pair)}"

fun Explorer.syncNow(pair: SyncPair) = task(tx("files_sync_running")) { progress ->
    // "report.pdf" changed on both sides: the online version is kept as "report (cloud).pdf"
    val copy = { name: String ->
        val dot = name.lastIndexOf('.').takeIf { it > 0 } ?: name.length
        name.substring(0, dot) + " (${pair.kind.title})" + name.substring(dot)
    }
    val done = FolderSync(cloud(pair.kind), engine, syncState(pair), copy, progress, tx("files_sync_gone")).run(pair.local, pair.remoteId)
    if (done.received > 0) filesChanged(listOf(pair.local))
    M3Overlay.toast(tx("files_sync_done", mapOf("sent" to "${done.sent}", "received" to "${done.received}")))
}

/** Opens (or makes) the online folder of the same name, then keeps the two in step. */
fun Explorer.startSync(kind: CloudKind, local: String, name: String) {
    task(tx("files_sync_running")) { _ ->
        val cloud = cloud(kind)
        val remote = cloud.list(cloud.rootId).firstOrNull { it.dir && it.name == name }?.id ?: cloud.createFolder(cloud.rootId, name)
        val pair = SyncPair(kind, remote, local)
        engine.fs.delete(syncState(pair).toPath(), mustExist = false)
        setSync(syncPairs().filter { it.local != local } + pair)
        syncAfter = pair
    }
}

/** No file is removed on either side. */
fun Explorer.stopSync(pair: SyncPair) {
    setSync(syncPairs().filter { it != pair })
    runCatching { engine.fs.delete(syncState(pair).toPath(), mustExist = false) }
}

private fun Explorer.setSync(pairs: List<SyncPair>) {
    save(FilesPrefs.sync, pairs.map { it.encode() })
    refresh()
}
