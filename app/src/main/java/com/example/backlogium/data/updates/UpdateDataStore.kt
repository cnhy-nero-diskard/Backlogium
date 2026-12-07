package com.example.backlogium.data.updates

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

private val Context.updateDataStore by preferencesDataStore(name = "app_updates")
private val updateStateJson = Json { ignoreUnknownKeys = true }

interface UpdateStateStore {
    val state: Flow<AppUpdateState>

    suspend fun recordAttempt(atMillis: Long)

    suspend fun recordCheck(atMillis: Long, seenTag: String?, available: AvailableUpdate?)

    suspend fun updateAvailable(tag: String, transform: (AvailableUpdate) -> AvailableUpdate)

    suspend fun setDeclinedTag(tag: String)

    suspend fun recordAnnouncement(tag: String)

    suspend fun clearAvailableThrough(versionCode: Long)

    suspend fun markInstallStarted(update: AvailableUpdate, sessionId: Int)

    suspend fun markInstallPending(tag: String)

    suspend fun markInstallFailed(tag: String, message: String)

    suspend fun clearInstallStatus(tag: String? = null)
}

/** Small, absence-tolerant persistence for the update surface. */
@Singleton
class UpdateDataStore internal constructor(
    private val preferences: DataStore<Preferences>,
) : UpdateStateStore {
    @Inject constructor(@ApplicationContext context: Context) : this(context.updateDataStore)

    private object Keys {
        val LAST_ATTEMPT_AT = longPreferencesKey("last_check_at")
        val LAST_SUCCESSFUL_CHECK_AT = longPreferencesKey("last_successful_check_at")
        val LAST_CHECK_OUTCOME = stringPreferencesKey("last_check_outcome")
        val LAST_SEEN_TAG = stringPreferencesKey("last_seen_tag")
        val DECLINED_TAG = stringPreferencesKey("declined_tag")
        val DECLINED_TAGS = stringSetPreferencesKey("declined_tags")
        val ANNOUNCED_TAGS = stringSetPreferencesKey("announced_tags")
        val AVAILABLE_TAG = stringPreferencesKey("available_tag")
        val AVAILABLE_VERSION_NAME = stringPreferencesKey("available_version_name")
        val AVAILABLE_VERSION_CODE = longPreferencesKey("available_version_code")
        val AVAILABLE_RELEASE_NAME = stringPreferencesKey("available_release_name")
        val AVAILABLE_RELEASE_NOTES = stringPreferencesKey("available_release_notes")
        val AVAILABLE_STRUCTURED_NOTES = stringPreferencesKey("available_structured_notes")
        val AVAILABLE_STRUCTURED_NOTES_URL = stringPreferencesKey("available_structured_notes_url")
        val AVAILABLE_HISTORY = stringPreferencesKey("available_history")
        val AVAILABLE_HISTORY_COMPLETE = booleanPreferencesKey("available_history_complete")
        val AVAILABLE_APK_NAME = stringPreferencesKey("available_apk_name")
        val AVAILABLE_APK_URL = stringPreferencesKey("available_apk_url")
        val AVAILABLE_CHECKSUM_URL = stringPreferencesKey("available_checksum_url")
        val INSTALL_STATUS = stringPreferencesKey("install_status")
        val INSTALL_TAG = stringPreferencesKey("install_tag")
        val INSTALL_SESSION_ID = intPreferencesKey("install_session_id")
        val INSTALL_MESSAGE = stringPreferencesKey("install_message")
        val INSTALL_TARGET = stringPreferencesKey("install_target")
        val INSTALL_BASELINE = longPreferencesKey("installed_version_baseline")
        val ROLLOUT_OBSERVED = booleanPreferencesKey("installed_release_rollout_observed")
        val PENDING_INSTALLED_TAG = stringPreferencesKey("pending_installed_tag")
        val ACKNOWLEDGED_INSTALLED_TAG = stringPreferencesKey("acknowledged_installed_tag")
        val INSTALLED_NOTES = stringPreferencesKey("installed_release_notes")
    }

    override val state: Flow<AppUpdateState> = preferences.data.map(::decode)

    override suspend fun recordAttempt(atMillis: Long) {
        preferences.edit { it[Keys.LAST_ATTEMPT_AT] = atMillis }
    }

    override suspend fun recordCheck(
        atMillis: Long,
        seenTag: String?,
        available: AvailableUpdate?,
    ) {
        preferences.edit { prefs ->
            prefs[Keys.LAST_SUCCESSFUL_CHECK_AT] = atMillis
            prefs[Keys.LAST_CHECK_OUTCOME] =
                if (available == null) UpdateCheckOutcome.NO_UPDATE.name else UpdateCheckOutcome.AVAILABLE.name
            writeNullable(prefs, Keys.LAST_SEEN_TAG, seenTag)
            if (available == null) {
                clearAvailable(prefs)
            } else {
                writeAvailable(prefs, available)
            }
        }
    }

    override suspend fun updateAvailable(tag: String, transform: (AvailableUpdate) -> AvailableUpdate) {
        preferences.edit { prefs ->
            val current = decodeAvailable(prefs)
            if (current?.tag == tag) writeAvailable(prefs, transform(current))
        }
    }

    private fun writeAvailable(prefs: MutablePreferences, available: AvailableUpdate) {
        prefs[Keys.AVAILABLE_TAG] = available.tag
        prefs[Keys.AVAILABLE_VERSION_NAME] = available.versionName
        prefs[Keys.AVAILABLE_VERSION_CODE] = available.versionCode
        prefs[Keys.AVAILABLE_RELEASE_NAME] = available.releaseName
        prefs[Keys.AVAILABLE_RELEASE_NOTES] = available.releaseNotes
        writeNullable(prefs, Keys.AVAILABLE_STRUCTURED_NOTES, available.structuredNotes?.let {
            updateStateJson.encodeToString(it)
        })
        writeNullable(prefs, Keys.AVAILABLE_STRUCTURED_NOTES_URL, available.structuredNotesUrl)
        prefs[Keys.AVAILABLE_HISTORY] = updateStateJson.encodeToString(available.history)
        prefs[Keys.AVAILABLE_HISTORY_COMPLETE] = available.historyComplete
        prefs[Keys.AVAILABLE_APK_NAME] = available.apkName
        prefs[Keys.AVAILABLE_APK_URL] = available.apkUrl
        prefs[Keys.AVAILABLE_CHECKSUM_URL] = available.checksumUrl
    }

    override suspend fun setDeclinedTag(tag: String) {
        preferences.edit { prefs ->
            val legacy = prefs[Keys.DECLINED_TAG]
            prefs[Keys.DECLINED_TAGS] = prefs[Keys.DECLINED_TAGS].orEmpty() + listOfNotNull(legacy, tag)
            prefs[Keys.DECLINED_TAG] = tag
        }
    }

    override suspend fun recordAnnouncement(tag: String) {
        preferences.edit { prefs ->
            prefs[Keys.ANNOUNCED_TAGS] = prefs[Keys.ANNOUNCED_TAGS].orEmpty() + tag
        }
    }

    override suspend fun clearAvailableThrough(versionCode: Long) {
        preferences.edit { prefs ->
            val pending = prefs[Keys.AVAILABLE_VERSION_CODE]
            val installing = prefs[Keys.INSTALL_TAG]?.let(ReleaseVersion::parse)?.versionCode
            val installedNotes = (decodeInstallTarget(prefs)?.releaseHistory.orEmpty() +
                decodeAvailable(prefs)?.releaseHistory.orEmpty()).firstOrNull {
                ReleaseVersion.parse(it.tag)?.versionCode == versionCode && it.releaseNoteSections().isNotEmpty()
            }
            if (installedNotes != null) prefs[Keys.INSTALLED_NOTES] = updateStateJson.encodeToString(installedNotes)
            if (pending != null && pending <= versionCode) clearAvailable(prefs)
            if (installing != null && installing <= versionCode) clearInstallStatus(prefs)
        }
    }

    suspend fun observeInstalledRelease(
        installed: InstalledPackageInfo,
        hasPriorSetup: Boolean,
        onboardingComplete: Boolean,
    ): String? {
        val tag = installed.releaseTag ?: return null
        val updated = preferences.edit { prefs ->
            val baseline = prefs[Keys.INSTALL_BASELINE]
            if (baseline == null) {
                if (prefs[Keys.ROLLOUT_OBSERVED] != true) {
                    prefs[Keys.ROLLOUT_OBSERVED] = true
                    val replaced = installed.firstInstallTimeMillis > 0 &&
                        installed.lastUpdateTimeMillis > installed.firstInstallTimeMillis
                    if (hasPriorSetup && replaced) prefs[Keys.PENDING_INSTALLED_TAG] = tag
                }
                if (onboardingComplete) prefs[Keys.INSTALL_BASELINE] = installed.versionCode
            } else if (installed.versionCode > baseline) {
                prefs[Keys.INSTALL_BASELINE] = installed.versionCode
                prefs[Keys.PENDING_INSTALLED_TAG] = tag
            }
        }
        return tag.takeIf {
            onboardingComplete && updated[Keys.PENDING_INSTALLED_TAG] == tag && updated[Keys.ACKNOWLEDGED_INSTALLED_TAG] != tag
        }
    }

    suspend fun acknowledgeInstalledRelease(tag: String) {
        preferences.edit { prefs ->
            if (prefs[Keys.PENDING_INSTALLED_TAG] == tag) {
                prefs[Keys.ACKNOWLEDGED_INSTALLED_TAG] = tag
                prefs.remove(Keys.PENDING_INSTALLED_TAG)
            }
        }
    }

    suspend fun retainInstalledNotes(notes: ReleaseHistoryEntry) {
        preferences.edit { it[Keys.INSTALLED_NOTES] = updateStateJson.encodeToString(notes) }
    }

    override suspend fun markInstallStarted(update: AvailableUpdate, sessionId: Int) {
        preferences.edit { prefs ->
            prefs[Keys.INSTALL_STATUS] = INSTALL_STATUS_STARTED
            prefs[Keys.INSTALL_TAG] = update.tag
            prefs[Keys.INSTALL_SESSION_ID] = sessionId
            prefs[Keys.INSTALL_TARGET] = updateStateJson.encodeToString(update)
            prefs.remove(Keys.INSTALL_MESSAGE)
        }
    }

    override suspend fun markInstallPending(tag: String) {
        preferences.edit { prefs ->
            if (decodeInstallStatus(prefs).activeTag != tag) return@edit
            prefs[Keys.INSTALL_STATUS] = INSTALL_STATUS_PENDING
            prefs.remove(Keys.INSTALL_MESSAGE)
        }
    }

    override suspend fun markInstallFailed(tag: String, message: String) {
        preferences.edit { prefs ->
            if (decodeInstallStatus(prefs).activeTag != tag) return@edit
            prefs[Keys.INSTALL_STATUS] = INSTALL_STATUS_FAILED
            prefs[Keys.INSTALL_MESSAGE] = message
            prefs.remove(Keys.INSTALL_SESSION_ID)
        }
    }

    override suspend fun clearInstallStatus(tag: String?) {
        preferences.edit { prefs ->
            if (tag == null || prefs[Keys.INSTALL_TAG] == tag) clearInstallStatus(prefs)
        }
    }

    private fun decode(prefs: Preferences): AppUpdateState =
        AppUpdateState(
            available = decodeAvailable(prefs),
            lastAttemptAtMillis = prefs[Keys.LAST_ATTEMPT_AT],
            lastCheckAtMillis = prefs[Keys.LAST_SUCCESSFUL_CHECK_AT],
            lastCheckOutcome = UpdateCheckOutcome.entries.firstOrNull { it.name == prefs[Keys.LAST_CHECK_OUTCOME] },
            lastSeenTag = prefs[Keys.LAST_SEEN_TAG],
            declinedTag = prefs[Keys.DECLINED_TAG],
            declinedTags = prefs[Keys.DECLINED_TAGS].orEmpty(),
            announcedTags = prefs[Keys.ANNOUNCED_TAGS].orEmpty(),
            installStatus = decodeInstallStatus(prefs),
            installSessionId = prefs[Keys.INSTALL_SESSION_ID],
            installTarget = decodeInstallTarget(prefs),
            retainedInstalledNotes = prefs[Keys.INSTALLED_NOTES]?.let { encoded ->
                runCatching { updateStateJson.decodeFromString<ReleaseHistoryEntry>(encoded) }.getOrNull()
                    ?.validatedNotes()
            },
        )

    private fun decodeInstallTarget(prefs: Preferences): AvailableUpdate? =
        prefs[Keys.INSTALL_TARGET]?.let { encoded ->
            runCatching { updateStateJson.decodeFromString<AvailableUpdate>(encoded) }.getOrNull()
                ?.takeIf { it.tag == prefs[Keys.INSTALL_TAG] }
        }

    private fun decodeAvailable(prefs: Preferences): AvailableUpdate? {
        val tag = prefs[Keys.AVAILABLE_TAG] ?: return null
        val structuredNotes = prefs[Keys.AVAILABLE_STRUCTURED_NOTES]?.let { encoded ->
            runCatching {
                updateStateJson.decodeFromString<ReleaseNotesPresentation>(encoded).validatedFor(tag)
            }.getOrNull()
        }
        val history = prefs[Keys.AVAILABLE_HISTORY]?.let { encoded ->
            runCatching { updateStateJson.decodeFromString<List<ReleaseHistoryEntry>>(encoded) }.getOrNull()
        }.orEmpty().map(ReleaseHistoryEntry::validatedNotes)
        return AvailableUpdate(
            tag = tag,
            versionName = prefs[Keys.AVAILABLE_VERSION_NAME] ?: return null,
            versionCode = prefs[Keys.AVAILABLE_VERSION_CODE] ?: return null,
            releaseName = prefs[Keys.AVAILABLE_RELEASE_NAME] ?: return null,
            releaseNotes = sanitizeLegacyReleaseBody(prefs[Keys.AVAILABLE_RELEASE_NOTES] ?: return null),
            apkName = prefs[Keys.AVAILABLE_APK_NAME] ?: return null,
            apkUrl = prefs[Keys.AVAILABLE_APK_URL] ?: return null,
            checksumUrl = prefs[Keys.AVAILABLE_CHECKSUM_URL] ?: return null,
            structuredNotesUrl = prefs[Keys.AVAILABLE_STRUCTURED_NOTES_URL],
            structuredNotes = structuredNotes,
            history = history,
            historyComplete = prefs[Keys.AVAILABLE_HISTORY_COMPLETE] == true && history.isNotEmpty(),
        )
    }

    private fun decodeInstallStatus(prefs: Preferences): UpdateInstallStatus {
        val tag = prefs[Keys.INSTALL_TAG] ?: return UpdateInstallStatus.Idle
        return when (prefs[Keys.INSTALL_STATUS]) {
            INSTALL_STATUS_STARTED -> UpdateInstallStatus.Started(tag)
            INSTALL_STATUS_PENDING -> UpdateInstallStatus.AwaitingUserAction(tag)
            INSTALL_STATUS_FAILED -> UpdateInstallStatus.Failed(
                tag = tag,
                message = prefs[Keys.INSTALL_MESSAGE].orEmpty().ifBlank {
                    "The update was not installed."
                },
            )
            else -> UpdateInstallStatus.Idle
        }
    }

    private fun clearAvailable(prefs: MutablePreferences) {
        prefs.remove(Keys.AVAILABLE_TAG)
        prefs.remove(Keys.AVAILABLE_VERSION_NAME)
        prefs.remove(Keys.AVAILABLE_VERSION_CODE)
        prefs.remove(Keys.AVAILABLE_RELEASE_NAME)
        prefs.remove(Keys.AVAILABLE_RELEASE_NOTES)
        prefs.remove(Keys.AVAILABLE_STRUCTURED_NOTES)
        prefs.remove(Keys.AVAILABLE_STRUCTURED_NOTES_URL)
        prefs.remove(Keys.AVAILABLE_HISTORY)
        prefs.remove(Keys.AVAILABLE_HISTORY_COMPLETE)
        prefs.remove(Keys.AVAILABLE_APK_NAME)
        prefs.remove(Keys.AVAILABLE_APK_URL)
        prefs.remove(Keys.AVAILABLE_CHECKSUM_URL)
    }

    private fun clearInstallStatus(prefs: MutablePreferences) {
        prefs.remove(Keys.INSTALL_STATUS)
        prefs.remove(Keys.INSTALL_TAG)
        prefs.remove(Keys.INSTALL_SESSION_ID)
        prefs.remove(Keys.INSTALL_MESSAGE)
        prefs.remove(Keys.INSTALL_TARGET)
    }

    private fun <T> writeNullable(
        prefs: MutablePreferences,
        key: Preferences.Key<T>,
        value: T?,
    ) {
        if (value == null) prefs.remove(key) else prefs[key] = value
    }

    private companion object {
        const val INSTALL_STATUS_STARTED = "started"
        const val INSTALL_STATUS_PENDING = "pending"
        const val INSTALL_STATUS_FAILED = "failed"
    }
}

private fun ReleaseHistoryEntry.validatedNotes(): ReleaseHistoryEntry =
    copy(legacyNotes = sanitizeLegacyReleaseBody(legacyNotes), structuredNotes = structuredNotes?.validatedFor(tag))
