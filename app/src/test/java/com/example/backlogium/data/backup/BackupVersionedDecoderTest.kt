package com.example.backlogium.data.backup

import java.io.File
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class BackupVersionedDecoderTest {
    private val json = Json { ignoreUnknownKeys = true; coerceInputValues = true }
    private val legacy = BackupFile(
        exportedAt = "2026-07-01T00:00:00Z", identity = BackupIdentity("76561198000000000"),
        ruleConfig = BackupRuleConfig(1, 100, 30, "ANY_GAME", 2, 5, 10, 20, 40, 80),
        games = listOf(BackupGame(440, "Game", false, 0)), achievements = emptyList(),
        sessions = listOf(BackupSession(440, "2026-07-01T00:00:00Z", "2026-07-01T01:00:00Z", 60)),
        dailyProgress = emptyList(), hltbData = emptyList(),
        librarySortPrefs = BackupLibrarySortPrefs("NAME", "PLAYTIME"),
        playerProfile = BackupPlayerProfile(0, 1, 0, 0, false),
        computed = BackupComputed(emptyList(), emptyList()),
    )

    private fun decode(text: String): BackupFile? {
        val file = File.createTempFile("versioned-backup", ".json",
            RuntimeEnvironment.getApplication().cacheDir)
        return try {
            file.writeText(text)
            BackupVersionedDecoder.decode(json, file)
        } finally { file.delete() }
    }

    @Test fun pickedAndRetainedLegacySnapshotsAcceptExplicitAndOmittedV1() {
        val explicit = json.encodeToString(BackupFile.serializer(), legacy)
        assertEquals(1, decode(explicit)?.formatVersion)
        assertEquals(emptyList<BackupAchievementCompletion>(), decode(explicit)?.achievementCompletions)
        val omitted = explicit.replace("\"formatVersion\":1,", "")
        assertFalse(omitted.contains("\"formatVersion\""))
        assertEquals(1, decode(omitted)?.formatVersion)
        val context = RuntimeEnvironment.getApplication()
        val dir = File(context.noBackupFilesDir, "backup_snapshots").apply { mkdirs() }
        val snapshot = File(dir, "987654321.json")
        try {
            snapshot.writeText(omitted)
            val retained = SnapshotStore(context).snapshots().single { it.source == snapshot }
            assertEquals(ParsedBackup.Valid(legacy), parseStagedBackup(json, retained.source))
        } finally { snapshot.delete() }
    }

    @Test fun v2RequiresExplicitVersionAndBothNonNullValidFactsOnEverySession() {
        val v2 = json.encodeToString(BackupFile.serializer(), legacy.copy(
            formatVersion = 2,
            sessions = legacy.sessions.map { it.copy(cloudContribution = BackupCloudContribution(
                BackupContributionState.UNKNOWN, BackupContributionState.FULL)) },
        ))
        assertNotNull(decode(v2))
        val absentObject = v2.replace(Regex(",?\"cloudContribution\":\\{[^}]*}"), "")
        assertNull(decode(absentObject))
        assertNull(decode(v2.replace("\"recoveredSharedPlay\":\"UNKNOWN\",", "")))
        assertNull(decode(v2.replace("\"timingInformedSteamPlay\":\"FULL\"", "\"timingInformedSteamPlay\":null")))
        assertNull(decode(v2.replace("\"recoveredSharedPlay\":\"UNKNOWN\"", "\"recoveredSharedPlay\":\"MAYBE\"")))
        assertNull(decode(v2.replace("\"formatVersion\":2,", "")))
        assertNull(decode(v2.replace("\"formatVersion\":2", "\"formatVersion\":1")))
        assertNull(decode(v2.replace("\"formatVersion\":2", "\"formatVersion\":3")))
        assertNull(decode(v2.replace(Regex("\"cloudContribution\":\\{[^}]*}"), "\"cloudContribution\":null")))
        val mixed = json.encodeToString(BackupFile.serializer(), legacy.copy(
            formatVersion = 2,
            sessions = listOf(
                legacy.sessions.single().copy(cloudContribution = BackupCloudContribution(
                    BackupContributionState.NONE, BackupContributionState.PARTIAL)),
                legacy.sessions.single().copy(startAt = "2026-07-02T00:00:00Z"),
            ),
        ))
        assertNull(decode(mixed))
    }

    @Test fun preferencesRequireExactTypesAndUniquePositiveKeysInAllSupportedVersions() {
        for (version in 1..BackupFile.CURRENT_FORMAT_VERSION) {
            val base = if (version >= 3) requireNotNull(decode(v3Text(withRecovery = true))) else legacy
            val file = base.copy(formatVersion = version, sessions = emptyList(),
                deadlineArchives = if (version >= 4) emptyList() else null,
                gamePreferences = listOf(BackupGamePreference(440, false)))
            val encoded = json.encodeToString(BackupFile.serializer(), file)
            assertEquals(file, decode(encoded))
            assertNull(decode(encoded.replace("\"isFavorite\":false", "\"isFavorite\":\"false\"")))
            assertNull(decode(encoded.replace("\"isFavorite\":false", "\"isFavorite\":0")))
            assertNull(decode(encoded.replace("\"appId\":440,\"isFavorite\"", "\"appId\":0,\"isFavorite\"")))
            assertNull(decode(encoded.replace("\"appId\":440,\"isFavorite\"", "\"appId\":\"440\",\"isFavorite\"")))
            assertNull(decode(json.encodeToString(BackupFile.serializer(), file.copy(
                gamePreferences = file.gamePreferences!! + BackupGamePreference(440, true)))))
        }
    }

    @Test fun artworkRequiresABoundedVariantOrExplicitNullAndRejectsMalformedObjects() {
        val file = requireNotNull(decode(v3Text(withRecovery = true))).copy(
            gamePreferences = listOf(BackupGamePreference(440, true, BackupArtwork(null))))
        val encoded = json.encodeToString(BackupFile.serializer(), file)
        assertEquals(file, decode(encoded))
        for (variant in com.example.backlogium.domain.GameArtworkVariant.entries) {
            val selected = file.copy(gamePreferences = listOf(BackupGamePreference(440, true, BackupArtwork(variant.name))))
            assertEquals(selected, decode(json.encodeToString(BackupFile.serializer(), selected)))
        }
        for (replacement in listOf("null", "{}", "{\"variant\":false}", "{\"variant\":123}",
            "{\"variant\":\"BAD\"}", "{\"variant\":null,\"variant\":null}", "{\"variant\":null,\"url\":\"bad\"}")) {
            assertNull(replacement, decode(encoded.replace("{\"variant\":null}", replacement)))
        }
        assertNull(decode(encoded.replace("\"artwork\":{\"variant\":null}",
            "\"artwork\":{\"variant\":null},\"artwork\":{\"variant\":null}")))
    }

    @Test fun v3RequiresExplicitRecoveryObjectAndKeepsSessionContributionFacts() {
        assertNotNull(decode(v3Text(withRecovery = true)))
        // A v3 file with no recovery section is not a valid v3 backup.
        assertNull(decode(v3Text(withRecovery = false)))
        // An explicit null recovery is not an object.
        assertNull(decode(v3Text(withRecovery = true).replace(RecoveryObject, "\"recovery\":null")))
        // An empty object decodes (the preflight, not the stream, rejects its absent sections).
        assertNotNull(decode(v3Text(withRecovery = true).replace(RecoveryObject, "\"recovery\":{}")))
        // The version marker owns the section: a legacy marker must not carry it.
        assertNull(decode(v3Text(withRecovery = true).replace("\"formatVersion\":3", "\"formatVersion\":2")))
        assertNull(decode(v3Text(withRecovery = true).replace("\"formatVersion\":3", "\"formatVersion\":1")))
    }

    private fun v3Text(withRecovery: Boolean): String = json.encodeToString(
        BackupFile.serializer(),
        legacy.copy(
            formatVersion = 3,
            sessions = legacy.sessions.map {
                it.copy(cloudContribution = BackupCloudContribution(
                    BackupContributionState.UNKNOWN, BackupContributionState.NONE))
            },
            recovery = if (withRecovery) {
                BackupRecovery(
                    observations = emptyList(),
                    contributions = emptyList(),
                    timedPlacements = emptyList(),
                    unknownAllocations = emptyList(),
                    recipes = emptyList(),
                    replacements = emptyList(),
                )
            } else {
                null
            },
        ),
    )

    private companion object {
        val RecoveryObject = Regex("\"recovery\"\\s*:\\s*\\{[^}]*}")
    }
}
