package com.galaxyrio.gracelauncher.data

import com.materialkolor.PaletteStyle
import com.galaxyrio.gracelauncher.data.weather.WeatherConnectionPreferences

enum class ThemeMode { System, Light, Dark }

enum class AppFont(val id: String?) {
    Default(null), System("system"), NotoSans("noto_sans"), Sacramento("sacramento"),
    Bokor("bokor"), Plaster("plaster"), Monoton("monoton"), LuckiestGuy("luckiest_guy"),
}

data class LauncherSettings(
    val clockEnabled: Boolean = true,
    val calendarAgenda: Boolean = true,
    val calendarAboveClock: Boolean = false,
    val showBatteryPercentage: Boolean = true,
    val allowHapticFeedback: Boolean = true,
    val allowScreenRotation: Boolean = true,
    val rememberScreenPosition: Boolean = false,
    val useDynamicColors: Boolean = true,
    val themeColor: Int = 0xFF6750A4.toInt(),
    val paletteStyle: PaletteStyle = PaletteStyle.TonalSpot,
    val darkMode: ThemeMode = ThemeMode.System,
    val amoledMode: Boolean = false,
    /** Retained for installations that used the original single-pack setting. */
    val iconPackPackage: String? = null,
    val iconPackPackages: List<String> = emptyList(),
    val iconDesign: ItemIcon? = null,
    val mediaPlayer: Boolean = true,
    val mediaAlwaysVisible: Boolean = false,
    val mediaKeepWhilePlaying: Boolean = true,
    val dismissResistance: Int = 75,
    val dismissThresholdDp: Int = 72,
    val mediaAppKey: String? = null,
    val mediaStyle: MediaPlayerStyle = MediaPlayerStyle(),
    val weatherEnabled: Boolean = false,
    val weatherForecastDays: Int = 7,
    val weatherLocationId: String? = null,
    val weatherConnection: WeatherConnectionPreferences = WeatherConnectionPreferences(),
    /** null delegates to Android's standard SHOW_ALARMS action. */
    val clockAppKey: String? = null,
    val clockStyle: ClockStyle = ClockStyle(),
    val agendaAppearance: AgendaAppearance = AgendaAppearance(),
    val homeLayout: HomeLayout = HomeLayout(),
    val hideStatusBar: Boolean = true,
    val hideAlphabet: Boolean = false,
    /** Legacy column; ListAppearance migrates this into names on first read. */
    val hideFavoriteNames: Boolean = false,
    val dimWallpaper: Boolean = false,
    val wallpaperDimAmount: Int = 20,
    val blurWallpaper: Boolean = true,
    val wallpaperBlurRadius: Int = 16,
    /** Legacy selection, used only when migrating to the ordered font library. */
    val appFontId: String? = null,
    val fontLibrary: FontLibrary = FontLibrary(),
    val fontColors: FontColors = FontColors(),
    val fontShadow: FontShadow = FontShadow(),
    val listAppearance: ListAppearance = ListAppearance(),
    val applyFontToSettings: Boolean = true,
    val privateSpace: ProfileSettings = ProfileSettings(),
    val workProfile: ProfileSettings = ProfileSettings.workDefaults(),
    val search: SearchSettings = SearchSettings(),
    val shortcutsFolders: ShortcutsFoldersSettings = ShortcutsFoldersSettings(),
    val digitalWellbeing: DigitalWellbeingSettings = DigitalWellbeingSettings(),
    val graceButton: GraceButtonSettings = GraceButtonSettings(),
    val homeGestures: GraceButtonSettings = GraceButtonSettings.homeDefaults(),
    val widgetScreen: WidgetScreenSettings = WidgetScreenSettings(),
    /** Null until the legacy favorite order has been migrated. */
    val appCategories: List<AppCategory>? = null,
    val preferNonAccessibility: Boolean = false,
    val calendar: CalendarPreferences = CalendarPreferences(),
) {
    /** System icons implicitly follow these sources. Keep package lookups free of the designer entry. */
    internal val iconSourceOrder = normalizeIconPackOrder(iconPackPackages.ifEmpty { listOfNotNull(iconPackPackage) }).let {
        if (IconDesignerSource in it) it else listOf(IconDesignerSource) + it
    }
    val enabledIconPackPackages = iconSourceOrder.filterNot { it == IconDesignerSource }
    private val packsBeforeDesigner = iconSourceOrder.takeWhile { it != IconDesignerSource }

    internal fun packPrecedesDesigner(matchedPackage: String?): Boolean =
        matchedPackage != null && matchedPackage in packsBeforeDesigner

    /** Shared icon display lives inside the bulk design, same shape as per-app overrides. */
    val iconDisplay: IconDisplaySettings
        get() = iconDesign?.display ?: IconDisplaySettings()

    fun withIconPacks(packages: List<String>): LauncherSettings = copy(
        iconPackPackage = null,
        iconPackPackages = normalizeIconPackOrder(packages),
    )

    fun gestureSettings(home: Boolean): GraceButtonSettings = if (home) homeGestures else graceButton
    fun withGestureSettings(home: Boolean, transform: (GraceButtonSettings) -> GraceButtonSettings): LauncherSettings =
        if (home) copy(homeGestures = transform(homeGestures)) else copy(graceButton = transform(graceButton))
}

enum class FolderPlacement(val inFavorites: Boolean, val inAppList: Boolean) {
    Favorites(true, false), AppList(false, true), Both(true, true), None(false, false);

    fun withFavorites(enabled: Boolean): FolderPlacement = of(enabled, inAppList)
    fun withAppList(enabled: Boolean): FolderPlacement = of(inFavorites, enabled)

    companion object {
        fun of(inFavorites: Boolean, inAppList: Boolean): FolderPlacement =
            entries.first { it.inFavorites == inFavorites && it.inAppList == inAppList }

        // Preserve the existing stored Favorites/AppList values on upgrade.
        fun decode(value: String): FolderPlacement = entries.firstOrNull { it.name == value } ?: AppList
    }
}

const val RecentlyInstalledFolderId = "recently-installed"
const val RecentlyInstalledFolderKey = "folder:$RecentlyInstalledFolderId"

data class LauncherFolder(
    val id: String,
    val name: String,
    val appKeys: List<String>,
    val placement: FolderPlacement,
    /** Only affects the app list; favorites always use their shared manual order. */
    val appListAtBottom: Boolean = true,
    /** Membership-derived hiding never changes the explicit hidden-app table. */
    val autoHideApps: Boolean = false,
    /** Same membership/placement storage, rendered inline instead of as a named folder. */
    val isAppStack: Boolean = false,
    /** A widget-only group, displayed as a horizontal pager on every surface. */
    val widgetStack: WidgetStackStyle? = null,
) {
    val key: String get() = "folder:$id"
    val isWidgetStack: Boolean get() = widgetStack != null

    /** Local identity only: folders must never be sent to Android as activities. */
    fun asApp() = LauncherApp(
        componentName = android.content.ComponentName("com.galaxyrio.gracelauncher", key),
        label = name, icon = null, folderId = id, isAppStack = isAppStack, isWidgetStack = isWidgetStack,
    )
}

/** A complete first emission is available only after all Room tables have loaded. */
data class LauncherStorageSnapshot(
    val settings: LauncherSettings = LauncherSettings(),
    /** Explicit, manually hidden keys only. */
    val hiddenAppKeys: Set<String> = emptySet(),
    val folders: List<LauncherFolder> = emptyList(),
) {
    val folderHiddenAppKeys: Set<String> get() = hiddenAppsFromFolders(folders)
    val effectiveHiddenAppKeys: Set<String> get() = hiddenAppKeys + folderHiddenAppKeys
}

/** Derive this union from current membership, including folders not shown on any surface. */
internal fun hiddenAppsFromFolders(folders: List<LauncherFolder>): Set<String> =
    folders.asSequence().filter { it.autoHideApps }.flatMap { it.appKeys.asSequence() }
        .filter(String::isNotBlank).toSet()

internal fun decodePaletteStyle(value: String): PaletteStyle =
    PaletteStyle.entries.firstOrNull { it.name == value } ?: PaletteStyle.TonalSpot
