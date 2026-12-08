package com.galaxyrio.gracelauncher.data

import android.content.Context
import androidx.room.Dao
import androidx.room.ColumnInfo
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.sync.Mutex
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow
import org.json.JSONArray
import org.json.JSONObject

@Entity(tableName = "launcher_settings")
data class LauncherSettingsEntity(
    @PrimaryKey val id: Int = 0,
    @ColumnInfo(defaultValue = "1") val clockEnabled: Boolean = true,
    @ColumnInfo(defaultValue = "0") val calendarAboveClock: Boolean = false,
    val calendarAgenda: Boolean,
    val showBatteryPercentage: Boolean,
    val allowHapticFeedback: Boolean,
    @ColumnInfo(defaultValue = "1") val allowScreenRotation: Boolean = true,
    @ColumnInfo(defaultValue = "0") val rememberScreenPosition: Boolean = false,
    val useDynamicColors: Boolean,
    val themeColor: Int,
    @ColumnInfo(defaultValue = "'TonalSpot'") val paletteStyle: String = "TonalSpot",
    val darkMode: String,
    @ColumnInfo(defaultValue = "0") val amoledMode: Boolean = false,
    val iconPackPackage: String? = null,
    val iconPackPackagesJson: String? = null,
    val iconDesignJson: String? = null,
    @ColumnInfo(defaultValue = "1") val mediaPlayer: Boolean = true,
    @ColumnInfo(defaultValue = "0") val mediaAlwaysVisible: Boolean = false,
    @ColumnInfo(defaultValue = "1") val mediaKeepWhilePlaying: Boolean = true,
    @ColumnInfo(defaultValue = "55") val dismissResistance: Int = 75,
    @ColumnInfo(defaultValue = "72") val dismissThresholdDp: Int = 72,
    val mediaAppKey: String? = null,
    @ColumnInfo(defaultValue = "NULL") val mediaStyleJson: String? = null,
    val graceButtonJson: String? = null,
    @ColumnInfo(defaultValue = "0") val weatherEnabled: Boolean = false,
    @ColumnInfo(defaultValue = "7") val weatherForecastDays: Int = 7,
    val weatherLocationId: String? = null,
    val clockAppKey: String? = null,
    val clockStyleJson: String? = null,
    @ColumnInfo(defaultValue = "NULL") val agendaAppearanceJson: String? = null,
    val homeLayoutJson: String? = null,
    @ColumnInfo(defaultValue = "1") val hideStatusBar: Boolean = true,
    @ColumnInfo(defaultValue = "0") val hideAlphabet: Boolean = false,
    @ColumnInfo(defaultValue = "0") val hideFavoriteNames: Boolean = false,
    @ColumnInfo(defaultValue = "0") val dimWallpaper: Boolean = false,
    @ColumnInfo(defaultValue = "20") val wallpaperDimAmount: Int = 20,
    @ColumnInfo(defaultValue = "1") val blurWallpaper: Boolean = true,
    @ColumnInfo(defaultValue = "16") val wallpaperBlurRadius: Int = 16,
    val appFontId: String? = null,
    val fontLibraryJson: String? = null,
    val fontColorsJson: String? = null,
    @ColumnInfo(defaultValue = "NULL") val fontShadowJson: String? = null,
    val listAppearanceJson: String? = null,
    @ColumnInfo(defaultValue = "1") val applyFontToSettings: Boolean = true,
    val privateSpaceJson: String? = null,
    val workProfileJson: String? = null,
    val homeGesturesJson: String? = null,
    val searchJson: String? = null,
    val shortcutsFoldersJson: String? = null,
    val digitalWellbeingJson: String? = null,
    val widgetScreenJson: String? = null,
    val appCategoriesJson: String? = null,
    @ColumnInfo(defaultValue = "0") val preferNonAccessibility: Boolean = false,
    @ColumnInfo(defaultValue = "NULL") val calendarPreferencesJson: String? = null,
    @ColumnInfo(defaultValue = "NULL") val weatherConnectionJson: String? = null,
)

@Entity(tableName = "hidden_apps")
data class HiddenAppEntity(@PrimaryKey val appKey: String)

@Entity(tableName = "folders")
data class LauncherFolderEntity(
    @PrimaryKey val id: String,
    val name: String,
    val placement: String,
    @ColumnInfo(defaultValue = "1") val appListAtBottom: Boolean = true,
    @ColumnInfo(defaultValue = "0") val autoHideApps: Boolean = false,
    @ColumnInfo(defaultValue = "0") val isAppStack: Boolean = false,
    @ColumnInfo(defaultValue = "NULL") val widgetStackJson: String? = null,
)

@Dao
abstract class LauncherSettingsDao {
    @Query("SELECT * FROM launcher_settings WHERE id = 0")
    abstract fun observeSettings(): Flow<LauncherSettingsEntity?>

    @Query("SELECT * FROM launcher_settings WHERE id = 0")
    abstract suspend fun readSettings(): LauncherSettingsEntity?

    @Query("SELECT appKey FROM hidden_apps ORDER BY appKey")
    abstract fun observeHiddenApps(): Flow<List<String>>

    @Query("SELECT appKey FROM hidden_apps ORDER BY appKey")
    abstract suspend fun readHiddenApps(): List<String>

    @Query("SELECT * FROM folders ORDER BY name COLLATE NOCASE, id")
    abstract fun observeFolders(): Flow<List<LauncherFolderEntity>>

    @Query("SELECT * FROM folders ORDER BY name COLLATE NOCASE, id")
    abstract suspend fun readFolders(): List<LauncherFolderEntity>

    @Query("SELECT * FROM folders WHERE id = :id")
    abstract suspend fun folder(id: String): LauncherFolderEntity?

    @Upsert
    abstract suspend fun saveSettings(settings: LauncherSettingsEntity)

    @Query("DELETE FROM hidden_apps")
    protected abstract suspend fun clearHiddenApps()

    @Insert
    protected abstract suspend fun insertHiddenApps(apps: List<HiddenAppEntity>)

    @Upsert
    abstract suspend fun hideApp(app: HiddenAppEntity)

    @Query("DELETE FROM hidden_apps WHERE appKey = :key")
    abstract suspend fun unhideApp(key: String)

    @Transaction
    open suspend fun replaceHiddenApps(apps: List<HiddenAppEntity>) {
        clearHiddenApps()
        insertHiddenApps(apps)
    }

    @Upsert
    abstract suspend fun upsertFolder(folder: LauncherFolderEntity)

    @Query("DELETE FROM folders WHERE id = :folderId")
    abstract suspend fun deleteFolder(folderId: String)
}

@Database(
    entities = [LauncherSettingsEntity::class, HiddenAppEntity::class,
        LauncherFolderEntity::class, ItemIconEntity::class,
        SavedShortcutEntity::class, AppPopupEntity::class],
    version = 37,
    exportSchema = true,
)
abstract class LauncherDatabase : RoomDatabase() {
    /** HOME, Settings and Android's pin confirmation share a writer for system pins and their placements. */
    internal val settingsWriteMutex = Mutex()
    abstract fun settingsDao(): LauncherSettingsDao
    abstract fun itemsDao(): LauncherItemsDao

    companion object {
        val Migration1To2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE launcher_settings ADD COLUMN iconPackPackage TEXT DEFAULT NULL")
            }
        }

        val Migration2To3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE launcher_settings ADD COLUMN mediaPlayer INTEGER NOT NULL DEFAULT 1")
            }
        }

        val Migration3To4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE launcher_settings ADD COLUMN weatherEnabled INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE launcher_settings ADD COLUMN weatherForecastDays INTEGER NOT NULL DEFAULT 7")
                db.execSQL("ALTER TABLE launcher_settings ADD COLUMN weatherLocationId TEXT DEFAULT NULL")
            }
        }

        val Migration4To5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE launcher_settings ADD COLUMN clockAppKey TEXT DEFAULT NULL")
            }
        }

        @Volatile private var instance: LauncherDatabase? = null

        val Migration5To6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE launcher_settings ADD COLUMN clockStyleJson TEXT DEFAULT NULL")
            }
        }

        val Migration6To7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE launcher_settings ADD COLUMN homeLayoutJson TEXT DEFAULT NULL")
            }
        }

        val Migration7To8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE launcher_settings ADD COLUMN hideStatusBar INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE launcher_settings ADD COLUMN hideAlphabet INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE launcher_settings ADD COLUMN hideFavoriteNames INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE launcher_settings ADD COLUMN dimWallpaper INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE launcher_settings ADD COLUMN wallpaperDimAmount INTEGER NOT NULL DEFAULT 20")
                db.execSQL("ALTER TABLE launcher_settings ADD COLUMN blurWallpaper INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE launcher_settings ADD COLUMN wallpaperBlurRadius INTEGER NOT NULL DEFAULT 16")
            }
        }

        val Migration8To9 = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS item_icons (itemKey TEXT NOT NULL PRIMARY KEY, iconJson TEXT NOT NULL)")
                db.execSQL("CREATE TABLE IF NOT EXISTS saved_shortcuts (itemKey TEXT NOT NULL PRIMARY KEY, packageName TEXT NOT NULL, shortcutId TEXT NOT NULL, activity TEXT NOT NULL, label TEXT NOT NULL, showInAppList INTEGER NOT NULL)")
                db.execSQL("CREATE TABLE IF NOT EXISTS app_popups (ownerKey TEXT NOT NULL PRIMARY KEY, itemsJson TEXT NOT NULL)")
            }
        }

        val Migration9To10 = object : Migration(9, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE launcher_settings ADD COLUMN appFontId TEXT DEFAULT NULL")
                db.execSQL("ALTER TABLE launcher_settings ADD COLUMN applyFontToSettings INTEGER NOT NULL DEFAULT 1")
            }
        }

        val Migration10To11 = object : Migration(10, 11) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // A null order reads the existing single selection, without rewriting it.
                db.execSQL("ALTER TABLE launcher_settings ADD COLUMN iconPackPackagesJson TEXT DEFAULT NULL")
            }
        }

        val Migration11To12 = object : Migration(11, 12) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE launcher_settings ADD COLUMN iconDesignJson TEXT DEFAULT NULL")
            }
        }

        val Migration12To13 = object : Migration(12, 13) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Keep unavailable members and their order when adopting shared pop-up storage.
                db.query("SELECT id FROM folders").use { folders ->
                    while (folders.moveToNext()) {
                        val id = folders.getString(0)
                        val items = JSONArray()
                        db.query("SELECT appKey FROM folder_apps WHERE folderId = ? ORDER BY position", arrayOf(id)).use { apps ->
                            while (apps.moveToNext()) items.put(JSONObject().put("key", apps.getString(0)))
                        }
                        db.execSQL("INSERT OR IGNORE INTO app_popups (ownerKey, itemsJson) VALUES (?, ?)", arrayOf("folder:$id", items.toString()))
                    }
                }
                db.execSQL("DROP TABLE folder_apps")
            }
        }

        val Migration13To14 = object : Migration(13, 14) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE launcher_settings ADD COLUMN privateSpaceJson TEXT DEFAULT NULL")
            }
        }

        val Migration14To15 = object : Migration(14, 15) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE launcher_settings ADD COLUMN searchJson TEXT DEFAULT NULL")
            }
        }

        val Migration15To16 = object : Migration(15, 16) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE launcher_settings ADD COLUMN amoledMode INTEGER NOT NULL DEFAULT 0")
            }
        }

        val Migration16To17 = object : Migration(16, 17) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE launcher_settings ADD COLUMN clockEnabled INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE launcher_settings ADD COLUMN calendarAboveClock INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE launcher_settings ADD COLUMN mediaAlwaysVisible INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE launcher_settings ADD COLUMN mediaAppKey TEXT DEFAULT NULL")
                db.execSQL("ALTER TABLE launcher_settings ADD COLUMN graceButtonJson TEXT DEFAULT NULL")
            }
        }

        val Migration17To18 = object : Migration(17, 18) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE folders ADD COLUMN appListAtBottom INTEGER NOT NULL DEFAULT 1")
            }
        }

        val Migration18To19 = object : Migration(18, 19) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE launcher_settings ADD COLUMN workProfileJson TEXT DEFAULT NULL")
                db.execSQL("ALTER TABLE launcher_settings ADD COLUMN homeGesturesJson TEXT DEFAULT NULL")
            }
        }

        val Migration19To20 = object : Migration(19, 20) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE launcher_settings ADD COLUMN fontLibraryJson TEXT DEFAULT NULL")
                db.execSQL("ALTER TABLE launcher_settings ADD COLUMN listAppearanceJson TEXT DEFAULT NULL")
            }
        }

        val Migration20To21 = object : Migration(20, 21) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE launcher_settings ADD COLUMN shortcutsFoldersJson TEXT DEFAULT NULL")
            }
        }

        val Migration21To22 = object : Migration(21, 22) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE launcher_settings ADD COLUMN paletteStyle TEXT NOT NULL DEFAULT 'TonalSpot'")
                db.execSQL("ALTER TABLE folders ADD COLUMN autoHideApps INTEGER NOT NULL DEFAULT 0")
            }
        }

        val Migration22To23 = object : Migration(22, 23) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE launcher_settings ADD COLUMN widgetScreenJson TEXT DEFAULT NULL")
            }
        }

        val Migration23To24 = object : Migration(23, 24) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE folders ADD COLUMN isAppStack INTEGER NOT NULL DEFAULT 0")
            }
        }

        val Migration24To25 = object : Migration(24, 25) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE launcher_settings ADD COLUMN preferNonAccessibility INTEGER NOT NULL DEFAULT 0")
            }
        }

        val Migration25To26 = object : Migration(25, 26) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE launcher_settings ADD COLUMN digitalWellbeingJson TEXT DEFAULT NULL")
            }
        }

        val Migration26To27 = object : Migration(26, 27) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE launcher_settings ADD COLUMN mediaKeepWhilePlaying INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE launcher_settings ADD COLUMN dismissResistance INTEGER NOT NULL DEFAULT 55")
                db.execSQL("ALTER TABLE launcher_settings ADD COLUMN dismissThresholdDp INTEGER NOT NULL DEFAULT 72")
                // Keep the SQL default compatible with existing v27 databases. Only initialize
                // this newly added preference; never overwrite an existing user's chosen value.
                db.execSQL("UPDATE launcher_settings SET dismissResistance = 75")
            }
        }

        val Migration27To28 = object : Migration(27, 28) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE launcher_settings ADD COLUMN appCategoriesJson TEXT DEFAULT NULL")
            }
        }

        val Migration28To29 = object : Migration(28, 29) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE launcher_settings ADD COLUMN fontColorsJson TEXT DEFAULT NULL")
            }
        }

        val Migration29To30 = object : Migration(29, 30) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE launcher_settings ADD COLUMN calendarPreferencesJson TEXT DEFAULT NULL")
            }
        }

        val Migration30To31 = object : Migration(30, 31) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE launcher_settings ADD COLUMN weatherConnectionJson TEXT DEFAULT NULL")
            }
        }

        val Migration31To32 = object : Migration(31, 32) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE launcher_settings ADD COLUMN mediaStyleJson TEXT DEFAULT NULL")
            }
        }

        val Migration32To33 = object : Migration(32, 33) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE launcher_settings ADD COLUMN allowScreenRotation INTEGER NOT NULL DEFAULT 1")
            }
        }

        val Migration33To34 = object : Migration(33, 34) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE launcher_settings ADD COLUMN agendaAppearanceJson TEXT DEFAULT NULL")
            }
        }

        val Migration34To35 = object : Migration(34, 35) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE folders ADD COLUMN widgetStackJson TEXT DEFAULT NULL")
            }
        }

        val Migration35To36 = object : Migration(35, 36) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE launcher_settings ADD COLUMN fontShadowJson TEXT DEFAULT NULL")
            }
        }

        val Migration36To37 = object : Migration(36, 37) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE launcher_settings ADD COLUMN rememberScreenPosition INTEGER NOT NULL DEFAULT 0")
            }
        }

        fun getInstance(context: Context): LauncherDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(
                context.applicationContext,
                LauncherDatabase::class.java,
                "grace_launcher.db",
            ).addMigrations(Migration1To2, Migration2To3, Migration3To4, Migration4To5, Migration5To6, Migration6To7, Migration7To8, Migration8To9, Migration9To10, Migration10To11, Migration11To12, Migration12To13, Migration13To14, Migration14To15, Migration15To16, Migration16To17, Migration17To18, Migration18To19, Migration19To20, Migration20To21, Migration21To22, Migration22To23, Migration23To24, Migration24To25, Migration25To26, Migration26To27, Migration27To28, Migration28To29, Migration29To30, Migration30To31, Migration31To32, Migration32To33, Migration33To34, Migration34To35, Migration35To36, Migration36To37).build().also { instance = it }
        }
    }
}
