package com.example.backlogium.ui.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsNavigationContractTest {
    @Test
    fun overviewAndDetailRoutesHaveUniqueStablePaths() {
        assertEquals("settings", SettingsRoutes.OVERVIEW)
        assertEquals(SettingsGroup.entries.size, SettingsGroup.entries.map { it.route }.distinct().size)
        assertEquals(listOf(3, 4, 3), SettingsGroup.entries.mapNotNull { it.category }.groupingBy { it }.eachCount().values.toList())
        for (section in SettingsSection.entries) {
            assertEquals("${section.group.route}?setting=${section.name}", section.group.target(section))
        }
        assertEquals("settings/library", SettingsGroup.LIBRARY.target(null))
    }
}
