package com.galaxyrio.gracelauncher

import android.content.ComponentName
import android.content.Intent
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import com.galaxyrio.gracelauncher.data.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.util.UUID

class ShortcutRemovalTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val activity = ComponentName(context, SettingsActivity::class.java)
    private val owner = LauncherApp(activity, "Browser", null)

    @Test fun unpinsOnlyOneWebsiteAndKeepsItsRemovalAfterReopening() = runBlocking {
        val system = ShortcutRepository(context)
        val publisher = context.getSystemService(ShortcutManager::class.java)
        val prefix = UUID.randomUUID().toString()
        val a = LauncherShortcut("$prefix/a", owner.packageName, "Website A", null, activity)
        val b = a.copy(id = "$prefix/b", label = "Website B")
        val both = listOf(a, b)
        val ids = both.map { it.id }
        val elsewhere = a.asApp(owner.copy(userSerial = 27))
        val keys = listOf(a.key, b.key, elsewhere.key)
        val dbName = "shortcut-removal-$prefix.db"
        fun open() = Room.databaseBuilder(context, LauncherDatabase::class.java, dbName).build()
        fun publish(sites: List<LauncherShortcut>) = publisher.addDynamicShortcuts(sites.map {
            ShortcutInfo.Builder(context, it.id).setShortLabel(it.label).setActivity(activity)
                .setIntent(Intent(Intent.ACTION_VIEW).setComponent(activity)).build()
        })
        var db = open()
        try {
            assumeTrue("The test launcher needs shortcut host access", system.hasAccess())
            assertTrue(publish(both))
            system.pin(both)
            publisher.removeDynamicShortcuts(ids) // Both sites now exist only as launcher pins.
            assertTrue(publisher.pinnedShortcuts.map { it.id }.containsAll(ids))
            val items = LauncherItemsRepository(db)
            val settings = LauncherSettingsRepository(db)
            for (item in listOf(a.asApp(owner), b.asApp(owner), elsewhere)) items.rememberShortcut(item, true)
            settings.updateSettings(LauncherSettings(appCategories = AppCategory.defaults(keys)))
            settings.saveFolder(LauncherFolder("sites", "Sites", keys, FolderPlacement.AppList))
            items.updatePopup(WidgetScreenKey, emptyList()) { keys.map(::PopupItem) }
            settings.hideApp(a.key)
            settings.removeShortcut(a, emptyList(), system::unpin)
            db.close()
            db = open()

            val kept = listOf(b.key, elsewhere.key)
            val stored = LauncherItemsRepository(db).snapshots.first()
            val reopened = LauncherSettingsRepository(db).snapshots.first()
            assertEquals(kept.toSet(), stored.shortcuts.filter { it.showInAppList }.map { it.itemKey }.toSet())
            assertEquals(kept, reopened.settings.appCategories!!.first { it.id == FavoritesCategoryId }.itemKeys)
            assertEquals(kept, reopened.folders.single().appKeys)
            assertEquals(kept, stored.popups.getValue(WidgetScreenKey).map { it.key })
            assertFalse(a.key in reopened.hiddenAppKeys)
            assertEquals(listOf(b.id), publisher.pinnedShortcuts.map { it.id }.filter { it in ids })
            assertEquals(listOf(b.id), system.shortcutsFor(owner).shortcuts.map { it.id }.filter { it in ids })
            assertTrue(system.launch(b))

            assertTrue(publish(listOf(a)))
            system.pin(listOf(a))
            LauncherItemsRepository(db).rememberShortcut(a.asApp(owner), true)
            assertTrue(db.itemsDao().shortcut(a.key)!!.showInAppList)
            assertTrue(publisher.pinnedShortcuts.map { it.id }.containsAll(ids))
        } finally {
            if (system.hasAccess()) {
                publisher.removeDynamicShortcuts(ids)
                both.forEach { system.unpin(it) }
            }
            system.close()
            db.close()
            context.deleteDatabase(dbName)
        }
    }

    @Test fun rejectedUnpinPreservesLocalPlacementsAndRetryReleasesOnlyUnsharedWidgets() = runBlocking {
        val a = LauncherShortcut("a", owner.packageName, "Website A", null, activity)
        val db = Room.inMemoryDatabaseBuilder(context, LauncherDatabase::class.java).build()
        try {
            val items = LauncherItemsRepository(db)
            val settings = LauncherSettingsRepository(db)
            items.rememberShortcut(a.asApp(owner), true)
            val shared = PopupItem("widget:42", HomeLayout(widgetId = 42, widgetProvider = "example/Widget"))
            val own = PopupItem("widget:43", shared.widget!!.copy(widgetId = 43))
            items.updatePopup(a.key, emptyList()) { listOf(shared, own) }
            items.updatePopup(WidgetScreenKey, emptyList()) { listOf(shared, PopupItem(a.key)) }
            items.saveIcon(a.key, ItemIcon.System)
            val action = GraceButtonTarget(GraceButtonAction.Shortcut, a.key)
            settings.updateSettings(LauncherSettings(graceButton = GraceButtonSettings(tap = action)))
            try {
                settings.removeShortcut(a, listOf(a.key)) { throw SecurityException("Host permission revoked") }
                fail("Permission failure must reach the caller")
            } catch (_: SecurityException) { }
            assertNotNull(db.itemsDao().shortcut(a.key))
            assertEquals(listOf(shared, own), items.snapshots.first().popups[a.key])
            assertEquals(action, settings.snapshots.first().settings.graceButton.tap)

            assertEquals(listOf(43), settings.removeShortcut(a, listOf(a.key)) {})
            val stored = items.snapshots.first()
            assertFalse(a.key in stored.popups || a.key in stored.icons)
            assertEquals(listOf(shared), stored.popups[WidgetScreenKey])
            assertTrue(stored.shortcuts.isEmpty())
            val current = settings.snapshots.first().settings
            assertFalse(current.graceButton.tap.active)
            assertFalse(current.appCategories!!.any { a.key in it.itemKeys })
        } finally { db.close() }
    }
}
