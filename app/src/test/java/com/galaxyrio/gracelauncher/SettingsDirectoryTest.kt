package com.galaxyrio.gracelauncher

import com.galaxyrio.gracelauncher.ui.settings.SettingsPage
import com.galaxyrio.gracelauncher.ui.settings.settingsDirectory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsDirectoryTest {
    private val sections = settingsDirectory(showLanguage = true)
    private val entries = sections.flatMap { it.entries }

    @Test fun eachDestinationHasOnePlaceInTheDirectory() {
        val pages = entries.map { it.page }
        assertEquals(pages.distinct(), pages)
        assertEquals(sections.size, sections.distinctBy { it.title }.size)
        assertTrue(sections.all { it.entries.isNotEmpty() })
    }

    @Test fun glanceAgendaAndPlayerArePeersWithoutIndividualSourceOrEditorEntries() {
        val components = sections.single { it.title == R.string.settings_desktop_components }
        assertEquals(
            listOf(SettingsPage.Glance, SettingsPage.AgendaAppearance, SettingsPage.MediaPlayer,
                SettingsPage.Search, SettingsPage.GraceButton, SettingsPage.ShortcutsFolders),
            components.entries.map { it.page },
        )
        val nested = setOf(SettingsPage.Clock, SettingsPage.Calendar, SettingsPage.Weather,
            SettingsPage.TasksOrg, SettingsPage.ClockStyle, SettingsPage.MediaPlayerAppearance)
        assertTrue(entries.none { it.page in nested })
    }

    @Test fun layoutsKeepTabletAndUnfinishedScreensDiscoverable() {
        val layouts = sections.single { it.title == R.string.settings_pages_layout }
        assertTrue(layouts.entries.any { it.page == SettingsPage.TabletsFoldables })
        assertEquals(setOf(SettingsPage.FeedScreen, SettingsPage.StatusScreen),
            layouts.entries.filter { it.summary == R.string.settings_coming_soon }.map { it.page }.toSet())
    }

    @Test fun olderAndroidVersionsOnlyOmitAppLanguage() {
        assertEquals(1, entries.count { it.page == SettingsPage.Language })
        assertEquals(entries.filterNot { it.page == SettingsPage.Language },
            settingsDirectory(showLanguage = false).flatMap { it.entries })
    }
}
