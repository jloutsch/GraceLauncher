package com.galaxyrio.gracelauncher

import android.content.ComponentName
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.galaxyrio.gracelauncher.data.LauncherApp
import com.galaxyrio.gracelauncher.data.LauncherShortcut
import com.galaxyrio.gracelauncher.data.SearchSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SearchHistoryTest {
    private val mail = LauncherApp(ComponentName("fixture.mail", "Inbox"), "Mail", null)
    private val workMail = mail.copy(userSerial = 7L)
    private val notes = LauncherApp(ComponentName("fixture.notes", "Main"), "Notes", null)

    @Test fun shortcutLaunchesKeepTheirOwnCountsAndSuggestTheirActualOwner() {
        val catalog = listOf(mail, workMail, notes).associateBy { it.key }
        var history = SearchSettings().recordApp(notes.key).recordApp(mail.key)
        repeat(21) { index ->
            val shortcut = LauncherShortcut("chat$index", mail.packageName, "Chat", null).asApp(workMail)
            history = history.recordApp(shortcut.key, shortcut.activityKey)
        }
        assertEquals(listOf(workMail, mail, notes), history.recentApps(catalog, catalog.keys))
        assertEquals(listOf(workMail.key, mail.key, notes.key), history.recentAppKeys)
        assertEquals(1, history.appUseCounts["profile:7:shortcut:fixture.mail/chat20"])
        assertNull(history.appUseCounts[workMail.key])
    }

    @Test fun legacyShortcutHistoryRespectsProfileActivityAndVisibility() {
        val archive = mail.copy(componentName = ComponentName("fixture.mail", "Archive"))
        val pinned = LauncherShortcut("today", mail.packageName, "Today", null).asApp(archive)
        val catalog = listOf(mail, archive, pinned, workMail, notes).associateBy { it.key }
        val history = SearchSettings(recentAppKeys = listOf(
            "shortcut:fixture.mail/unknown", pinned.key, "profile:7:shortcut:fixture.mail/chat",
            "profile:99:shortcut:fixture.mail/chat", "profile:7:shortcut:fixture.mail/another", notes.key,
        ))
        assertEquals(listOf(archive, workMail, notes), history.recentApps(catalog, catalog.keys))
        assertEquals(listOf(workMail, notes), history.recentApps(catalog, catalog.keys - archive.key))
    }
}
