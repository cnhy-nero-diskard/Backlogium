package com.example.backlogium.data.local

import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.example.backlogium.domain.TagSource
import com.example.backlogium.test.SettingsDataStoreRule
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test

class TagSourceSettingTest {
    @get:Rule val settingsFile = SettingsDataStoreRule()

    @Test fun gameTagsAreOffOnAFreshInstall() = runBlocking {
        assertEquals(TagSource.OFF, settingsFile.create().tagSourceFlow.first())
    }

    @Test fun gameTagsAreOffAfterAnUpgrade_andReadingThemWritesNothing() = runBlocking {
        val settings = settingsFile.create()
        settings.setProfileIdentityVisible(false)
        settings.setLiveMonitorEnabled(true)

        assertEquals(TagSource.OFF, settings.tagSourceFlow.first())
        assertFalse(settingsFile.backingStore().data.first().asMap().keys.any { "tag" in it.name })
        assertFalse(settings.profileIdentityVisibleFlow.first())
    }

    @Test fun theChoiceIsKept_andAnUnknownOneReadsAsOff() = runBlocking {
        val settings = settingsFile.create()
        for (source in TagSource.entries) {
            settings.setTagSource(source)
            assertEquals(source, settings.tagSourceFlow.first())
        }

        settingsFile.backingStore().edit { it[stringPreferencesKey("tag_source")] = "a later source" }
        assertEquals(TagSource.OFF, settings.tagSourceFlow.first())
    }
}
