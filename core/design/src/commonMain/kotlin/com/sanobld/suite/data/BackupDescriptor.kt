package com.sanobld.suite.data

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okio.FileSystem
import okio.Path

/**
 * Each app writes what its backup holds in its data folder. On a computer the Librairy app reads it: the folders
 * of the other apps are next to its own, but their code is not.
 */
@Serializable
class BackupDescriptor(val folders: List<String>, val exclude: List<String>) {
    fun spec() = BackupSpec(folders, exclude.toSet())

    companion object {
        private const val NAME = "backup-spec.json"

        fun write(root: Path, spec: BackupSpec, fs: FileSystem = FileSystem.SYSTEM) {
            fs.createDirectories(root)
            fs.write(root / NAME) { writeUtf8(Json.encodeToString(serializer(), BackupDescriptor(spec.folders, spec.exclude.toList()))) }
        }

        fun read(root: Path, fs: FileSystem = FileSystem.SYSTEM): BackupDescriptor? =
            runCatching { Json.decodeFromString(serializer(), fs.read(root / NAME) { readUtf8() }) }.getOrNull()
    }
}
