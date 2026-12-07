package com.example.backlogium.data.updates

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

const val UPDATE_ARTIFACT_PARTIAL_SUFFIX = ".part"

interface UpdateArtifactStore {
    fun artifactFile(update: AvailableUpdate): File

    fun protect(update: AvailableUpdate)

    fun sweep(keep: AvailableUpdate?, installingTag: String? = null)

    fun delete(tag: String)
}

/** Owns the re-obtainable APK outside Android's backup lifecycle. */
@Singleton
class FileUpdateArtifactStore internal constructor(
    private val directory: File,
) : UpdateArtifactStore {
    @Inject constructor(@ApplicationContext context: Context) : this(File(context.noBackupFilesDir, "updates"))

    private val protectedNames = mutableSetOf<String>()

    override fun artifactFile(update: AvailableUpdate): File = File(directory, update.artifactFileName)

    @Synchronized
    override fun protect(update: AvailableUpdate) {
        protectedNames += update.artifactFileName
    }

    @Synchronized
    override fun sweep(keep: AvailableUpdate?, installingTag: String?) {
        val ownedNames = protectedNames + listOfNotNull(installingTag?.let(::updateArtifactFileName))
        val keepNames = ownedNames + ownedNames.map { it + UPDATE_ARTIFACT_PARTIAL_SUFFIX } +
            listOfNotNull(keep?.artifactFileName)
        directory.listFiles()
            ?.filter { it.isFile && it.name.startsWith("backlogium-update-") && it.name !in keepNames }
            ?.forEach { it.delete() }
    }

    @Synchronized
    override fun delete(tag: String) {
        if (ReleaseVersion.parse(tag) == null) return
        val name = updateArtifactFileName(tag)
        File(directory, name).delete()
        File(directory, name + UPDATE_ARTIFACT_PARTIAL_SUFFIX).delete()
        protectedNames.remove(name)
    }
}

internal fun updateArtifactFileName(tag: String): String = "backlogium-update-${tag.removePrefix("v")}.apk"
