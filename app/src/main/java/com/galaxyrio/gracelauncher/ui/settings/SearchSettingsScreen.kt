@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.galaxyrio.gracelauncher.ui.settings

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.galaxyrio.gracelauncher.R
import com.galaxyrio.gracelauncher.data.CustomShortcut
import com.galaxyrio.gracelauncher.data.LauncherApp
import com.galaxyrio.gracelauncher.data.SearchContacts
import com.galaxyrio.gracelauncher.data.SearchEngine
import com.galaxyrio.gracelauncher.data.SearchSettings
import com.galaxyrio.gracelauncher.platform.SearchLauncher
import com.galaxyrio.gracelauncher.ui.LauncherActions
import com.galaxyrio.gracelauncher.ui.LauncherUiState
import com.galaxyrio.gracelauncher.ui.components.AppIcon
import com.galaxyrio.gracelauncher.ui.components.LauncherIcon
import com.galaxyrio.gracelauncher.ui.components.LauncherSymbol

private const val SearchOptionCount = 4
private const val SearchScopeOptionCount = 5

@Composable
internal fun SearchSettingsScreen(uiState: LauncherUiState, actions: LauncherActions, onBack: () -> Unit,
    navigate: (SettingsPage) -> Unit) {
    val settings = uiState.settings.search
    var engineDialog by rememberSaveable { mutableStateOf<String?>(null) }
    fun update(change: (SearchSettings) -> SearchSettings) = actions.updateSettings { it.copy(search = change(it.search)) }
    SettingsScaffold(stringResource(R.string.settings_search), "settings_search", onBack) { padding ->
        SettingsList(padding) {
            item {
                SettingsFeatureBanner(stringResource(R.string.search_enable), settings.enabled, "search_enabled") { value ->
                    update { it.copy(enabled = value) }
                }
            }
            item {
                SettingsActionItem(stringResource(R.string.settings_search_scope), stringResource(R.string.settings_search_scope_summary),
                    0, SearchOptionCount, "search_scope", enabled = settings.enabled) { navigate(SettingsPage.SearchScope) }
            }
            item {
                SettingsActionItem(stringResource(R.string.search_files), stringResource(R.string.settings_coming_soon),
                    1, SearchOptionCount, "search_files", enabled = false, onClick = {})
            }
            item {
                val title = stringResource(R.string.search_internet_setting)
                val engineLabel = if (settings.engine == SearchEngine.Custom && settings.customEngineName.isNotBlank()) {
                    settings.customEngineName
                } else settings.engine.label()
                SearchOptionWithSwitch(title, engineLabel, settings.internet, 2, "search_internet", settings.enabled,
                    onOpen = { engineDialog = "select" }, onToggle = { value -> update { it.copy(internet = value) } })
            }
            item {
                SearchOptionWithSwitch(stringResource(R.string.search_shortcuts), stringResource(R.string.search_shortcuts_summary),
                    settings.shortcuts, 3, "search_shortcuts", settings.enabled,
                    onOpen = { navigate(SettingsPage.ShortcutSearch) }, onToggle = { value -> update { it.copy(shortcuts = value) } })
            }
            item { Spacer(Modifier.height(16.dp)) }
            item {
                SettingsActionItem(stringResource(R.string.settings_search_appearance), stringResource(R.string.settings_coming_soon),
                    0, 1, "settings_search_appearance") { navigate(SettingsPage.SearchAppearance) }
            }
            relatedSettings(navigate, SettingsPage.HiddenApps to R.string.settings_hide_apps)
        }
    }
    when (engineDialog) {
        "select" -> SettingsSelectionDialog(
            title = stringResource(R.string.search_engine), items = SearchEngine.entries,
            selectedItem = settings.engine, tag = "search_engine", itemKey = { it.id }, itemLabel = { it.label() },
            onSelect = { engine ->
                if (engine == SearchEngine.Custom) engineDialog = "custom"
                else {
                    update { it.copy(engine = engine) }
                    engineDialog = null
                }
            },
            onDismiss = { engineDialog = null },
        )
        "custom" -> CustomSearchEngineDialog(settings,
            onSave = { name, url ->
                update { it.copy(engine = SearchEngine.Custom, customEngineName = name, customEngineUrl = url) }
                engineDialog = null
            },
            onDismiss = { engineDialog = "select" },
        )
    }
}

@Composable
internal fun SearchScopeSettings(uiState: LauncherUiState, actions: LauncherActions, onBack: () -> Unit) {
    val settings = uiState.settings.search
    val context = LocalContext.current
    val contacts = remember(context) { SearchContacts(context) }
    var hasAccess by remember(contacts) { mutableStateOf(contacts.hasAccess()) }
    var permissionRequested by rememberSaveable { mutableStateOf(false) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle, contacts) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_RESUME) hasAccess = contacts.hasAccess() }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    fun update(change: (SearchSettings) -> SearchSettings) = actions.updateSettings { it.copy(search = change(it.search)) }
    fun permissionResult(granted: Boolean) {
        hasAccess = granted
        update { it.copy(contacts = granted) }
        if (!granted) Toast.makeText(context, R.string.search_contacts_permission, Toast.LENGTH_LONG).show()
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission(), ::permissionResult)
    val systemSettings = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        permissionResult(contacts.hasAccess())
    }
    SettingsScaffold(stringResource(R.string.settings_search_scope), "settings_search_scope", onBack) { padding ->
        SettingsList(padding) {
            item { Spacer(Modifier.height(24.dp)) }
            item {
                SettingsToggleItem(stringResource(R.string.search_suggestions), stringResource(R.string.search_suggestions_summary),
                    settings.suggestions, 0, SearchScopeOptionCount, "search_suggestions", enabled = settings.enabled) { value ->
                    update { it.copy(suggestions = value) }
                }
            }
            item {
                SettingsToggleItem(stringResource(R.string.search_contacts), stringResource(R.string.search_contacts_summary),
                    settings.contacts && hasAccess, 1, SearchScopeOptionCount, "search_contacts", enabled = settings.enabled) { value ->
                    if (!value || contacts.hasAccess()) update { it.copy(contacts = value) }
                    else if (permissionRequested && (context as? Activity)?.let {
                        ActivityCompat.shouldShowRequestPermissionRationale(it, Manifest.permission.READ_CONTACTS)
                    } == false) {
                        systemSettings.launch(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)))
                    } else {
                        permissionRequested = true
                        permission.launch(Manifest.permission.READ_CONTACTS)
                    }
                }
            }
            item {
                SettingsToggleItem(stringResource(R.string.search_fuzzy), stringResource(R.string.search_fuzzy_summary),
                    settings.fuzzy, 2, SearchScopeOptionCount, "search_fuzzy", enabled = settings.enabled) { value ->
                    update { it.copy(fuzzy = value) }
                }
            }
            item {
                SettingsToggleItem(stringResource(R.string.search_hidden_apps), stringResource(R.string.search_hidden_apps_summary),
                    settings.hiddenApps, 3, SearchScopeOptionCount, "search_hidden_apps", enabled = settings.enabled) { value ->
                    update { it.copy(hiddenApps = value) }
                }
            }
            item {
                SettingsToggleItem(stringResource(R.string.search_calculator), stringResource(R.string.search_calculator_summary),
                    settings.calculator, 4, SearchScopeOptionCount, "search_calculator", enabled = settings.enabled) { value ->
                    update { it.copy(calculator = value) }
                }
            }
        }
    }
}

@Composable
private fun SearchOptionWithSwitch(title: String, summary: String, checked: Boolean, index: Int, tag: String,
    enabled: Boolean, onOpen: () -> Unit, onToggle: (Boolean) -> Unit) {
    SettingsActionItem(title, summary, index, SearchOptionCount, tag, enabled = enabled, onClick = onOpen, trailing = {
        Row(verticalAlignment = Alignment.CenterVertically) {
            VerticalDivider(Modifier.height(32.dp))
            Switch(checked, onCheckedChange = onToggle, enabled = enabled && LocalSettingsStorageState.current.canEdit,
                modifier = Modifier.padding(start = 16.dp).testTag("${tag}_switch").semantics { contentDescription = title })
        }
    })
}

@Composable
private fun SearchEngine.label(): String = stringResource(when (this) {
    SearchEngine.Google -> R.string.search_engine_google
    SearchEngine.Bing -> R.string.search_engine_bing
    SearchEngine.Sogou -> R.string.search_engine_sogou
    SearchEngine.DuckDuckGo -> R.string.search_engine_duckduckgo
    SearchEngine.Qwant -> R.string.search_engine_qwant
    SearchEngine.Startpage -> R.string.search_engine_startpage
    SearchEngine.Custom -> R.string.search_engine_custom
})

@Composable
private fun CustomSearchEngineDialog(settings: SearchSettings, onSave: (String, String) -> Unit, onDismiss: () -> Unit) {
    var name by rememberSaveable { mutableStateOf(settings.customEngineName) }
    var url by rememberSaveable { mutableStateOf(settings.customEngineUrl) }
    val canEdit = LocalSettingsStorageState.current.canEdit
    val validUrl = remember(url) { SearchLauncher.isValidSearchUrl(url) }
    fun save() { if (canEdit && validUrl) onSave(name.trim(), url.trim()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.search_engine_custom)) },
        text = {
            Column(Modifier.heightIn(max = 440.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                OutlinedTextField(name, onValueChange = { name = it.take(80) }, enabled = canEdit, singleLine = true,
                    label = { Text(stringResource(R.string.search_engine_name)) },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                    modifier = Modifier.fillMaxWidth().testTag("search_engine_custom_name"))
                OutlinedTextField(url, onValueChange = { url = it.take(2048) }, enabled = canEdit, singleLine = true,
                    label = { Text(stringResource(R.string.search_engine_url)) },
                    placeholder = { Text(stringResource(R.string.search_engine_url_example)) },
                    supportingText = { Text(stringResource(if (url.isNotBlank() && !validUrl) R.string.search_engine_url_error else R.string.search_engine_url_hint)) },
                    isError = url.isNotBlank() && !validUrl,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { save() }),
                    modifier = Modifier.fillMaxWidth().testTag("search_engine_custom_url"))
            }
        },
        confirmButton = {
            TextButton(onClick = ::save, enabled = canEdit && validUrl, modifier = Modifier.testTag("search_engine_custom_save")) {
                Text(stringResource(R.string.save))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.settings_cancel)) } },
    )
}

@Composable
internal fun ShortcutSearchSettings(uiState: LauncherUiState, actions: LauncherActions, onBack: () -> Unit) {
    val shortcuts = uiState.settings.search.customShortcuts
    val apps = remember(uiState.apps, uiState.privateApps, uiState.privateContentVisible, uiState.settings.privateSpace) {
        uiState.allApps.filter { it.folderId == null && it.shortcut == null }
    }
    val appsByKey = remember(apps) { apps.associateBy { it.key } }
    var creating by rememberSaveable { mutableStateOf(false) }
    fun updateShortcuts(change: (List<CustomShortcut>) -> List<CustomShortcut>) {
        actions.updateSettings { settings ->
            settings.copy(search = settings.search.copy(customShortcuts = change(settings.search.customShortcuts)))
        }
    }

    SettingsScaffold(stringResource(R.string.search_shortcuts), "settings_shortcut_search", onBack) { padding ->
        SettingsList(padding) {
            item { Spacer(Modifier.height(24.dp)) }
            item {
                SettingsActionItem(stringResource(R.string.search_custom_shortcut_create), null, 0, 1,
                    "search_custom_shortcut_create", leading = { LauncherIcon(LauncherSymbol.Plus) }) { creating = true }
            }
            if (shortcuts.isEmpty()) {
                item {
                    Text(stringResource(R.string.search_custom_shortcuts_empty), Modifier.padding(horizontal = 4.dp, vertical = 24.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            } else {
                item { SettingsHeading(stringResource(R.string.search_custom_shortcuts)) }
                itemsIndexed(shortcuts, key = { _, shortcut -> shortcut.id }) { index, shortcut ->
                    val app = appsByKey[shortcut.appKey]
                    SegmentedListItem(
                        shapes = ListItemDefaults.segmentedShapes(index, shortcuts.size),
                        colors = ListItemDefaults.segmentedColors(containerColor = MaterialTheme.colorScheme.surfaceBright),
                        modifier = Modifier.testTag("search_custom_shortcut:${shortcut.id}"),
                        leadingContent = {
                            when {
                                app != null -> AppIcon(app, size = 32.dp)
                                shortcut.isApp -> LauncherIcon(LauncherSymbol.Apps)
                                else -> Icon(painterResource(R.drawable.ms_link), null)
                            }
                        },
                        content = { Text(shortcut.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        supportingContent = {
                            Text(app?.label ?: shortcut.url ?: stringResource(R.string.app_unavailable),
                                maxLines = 1, overflow = TextOverflow.Ellipsis)
                        },
                        trailingContent = {
                            IconButton(onClick = { updateShortcuts { saved -> saved.filterNot { it.id == shortcut.id } } },
                                enabled = LocalSettingsStorageState.current.canEdit,
                                modifier = Modifier.testTag("search_custom_shortcut_delete:${shortcut.id}")) {
                                Icon(painterResource(R.drawable.ms_delete), stringResource(R.string.search_custom_shortcut_delete, shortcut.name))
                            }
                        },
                    )
                }
            }
        }
    }
    if (creating) {
        CreateCustomShortcutDialog(shortcuts, apps, onAdd = { shortcut ->
            updateShortcuts { saved -> if (saved.any { it.sameEntryAs(shortcut) }) saved else saved + shortcut }
            creating = false
        }, onDismiss = { creating = false })
    }
}

private enum class ShortcutTarget(val labelRes: Int) {
    App(R.string.search_custom_shortcut_target_app),
    WebLink(R.string.search_custom_shortcut_target_url),
}

@Composable
private fun CreateCustomShortcutDialog(
    shortcuts: List<CustomShortcut>,
    apps: List<LauncherApp>,
    onAdd: (CustomShortcut) -> Unit,
    onDismiss: () -> Unit,
) {
    var name by rememberSaveable { mutableStateOf("") }
    var target by rememberSaveable { mutableStateOf(ShortcutTarget.App) }
    var chosenAppKey by rememberSaveable { mutableStateOf<String?>(null) }
    var url by rememberSaveable { mutableStateOf("") }
    var pickApp by rememberSaveable { mutableStateOf(false) }
    val canEdit = LocalSettingsStorageState.current.canEdit
    val chosenApp = apps.firstOrNull { it.key == chosenAppKey }
    val urlValid = remember(url) {
        runCatching {
            val uri = Uri.parse(url.trim())
            (uri.scheme == "http" || uri.scheme == "https") && !uri.host.isNullOrBlank()
        }.getOrDefault(false)
    }
    val canSave = canEdit && name.isNotBlank() && if (target == ShortcutTarget.App) chosenApp != null else urlValid
    val context = LocalContext.current
    fun save() {
        if (!canSave) return
        val candidate = when (target) {
            ShortcutTarget.App -> CustomShortcut.forApp(name, chosenApp?.key ?: return)
            ShortcutTarget.WebLink -> CustomShortcut.forUrl(name, url)
        }
        if (shortcuts.any { it.sameEntryAs(candidate) }) {
            Toast.makeText(context, R.string.search_custom_shortcut_duplicate, Toast.LENGTH_SHORT).show()
            return
        }
        onAdd(candidate)
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.search_custom_shortcut_create)) },
        text = {
            Column(Modifier.heightIn(max = 440.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                OutlinedTextField(name, onValueChange = { name = it.take(80) }, enabled = canEdit, singleLine = true,
                    label = { Text(stringResource(R.string.search_custom_shortcut_name)) },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                    modifier = Modifier.fillMaxWidth().testTag("search_custom_shortcut_name"))
                DesignerConnectedChoices(ShortcutTarget.entries, target, canEdit, "search_custom_shortcut_target",
                    label = { stringResource(it.labelRes) }, topPadding = 0.dp, onSelect = { target = it })
                if (target == ShortcutTarget.App) {
                    OutlinedButton(onClick = { pickApp = true }, enabled = canEdit, modifier = Modifier.fillMaxWidth().testTag("search_custom_shortcut_choose_app")) {
                        Text(chosenApp?.label ?: stringResource(R.string.search_custom_shortcut_choose_app))
                    }
                } else {
                    OutlinedTextField(url, onValueChange = { url = it.take(2048) }, enabled = canEdit, singleLine = true,
                        label = { Text(stringResource(R.string.search_custom_shortcut_url)) },
                        placeholder = { Text("https://example.com") },
                        supportingText = { Text(stringResource(if (url.isNotBlank() && !urlValid) R.string.search_custom_shortcut_url_error else R.string.search_custom_shortcut_url_hint)) },
                        isError = url.isNotBlank() && !urlValid,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { save() }),
                        modifier = Modifier.fillMaxWidth().testTag("search_custom_shortcut_url"))
                }
            }
        },
        confirmButton = {
            TextButton(onClick = ::save, enabled = canSave, modifier = Modifier.testTag("search_custom_shortcut_save")) {
                Text(stringResource(R.string.search_custom_shortcut_add))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.settings_cancel)) } },
    )
    if (pickApp) {
        SettingsSelectionDialog(
            title = stringResource(R.string.search_custom_shortcut_choose_app), items = apps,
            selectedItem = chosenApp, tag = "search_custom_shortcut_app", itemKey = { it.key },
            itemLabel = { it.label },
            onSelect = { chosenAppKey = it.key; pickApp = false },
            onDismiss = { pickApp = false },
        )
    }
}
