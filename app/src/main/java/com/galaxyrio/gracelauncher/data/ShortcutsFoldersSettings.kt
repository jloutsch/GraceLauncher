package com.galaxyrio.gracelauncher.data

import com.galaxyrio.gracelauncher.data.notifications.AppNotification
import org.json.JSONArray
import org.json.JSONObject

enum class NotificationDisplay(val id: String) {
    Normal("normal"), ExpandedOnly("expanded"), Hidden("hidden");

    fun visible(expanded: Boolean): Boolean = this == Normal || (expanded && this == ExpandedOnly)
}

enum class NotificationIndicator(val id: String) {
    Text("text"), Dot("dot"), Outline("outline"), Shade("shade");

    companion object {
        val defaults = setOf(Text)

        fun decode(array: JSONArray?): Set<NotificationIndicator> {
            if (array == null) return defaults
            return buildSet {
                for (index in 0 until array.length()) {
                    entries.firstOrNull { it.id == array.optString(index) }?.let(::add)
                }
            }
        }
    }
}

data class NotificationIndicatorStyle(
    val useAppColor: Boolean = false,
    /** null follows the App stack radius or the icon silhouette when only the icon is visible. */
    val outlineRadiusDp: Int? = null,
    val showCount: Boolean = false,
    val shadeOpacity: Int = DefaultShadeOpacity,
    val blurShadeBackground: Boolean = false,
    val shadeBlurRadius: Int = DefaultShadeBlurRadius,
) {
    internal fun json() = JSONObject().apply {
        put("useAppColor", useAppColor)
        outlineRadiusDp?.let { put("outlineRadiusDp", it.coerceIn(RadiusRange)) }
        put("showCount", showCount)
        put("shadeOpacity", shadeOpacity.coerceIn(0, 100))
        put("blurShadeBackground", blurShadeBackground)
        put("shadeBlurRadius", shadeBlurRadius.coerceIn(ShadeBlurRange))
    }

    companion object {
        const val DefaultShadeOpacity = 25
        const val DefaultShadeBlurRadius = 16
        val ShadeBlurRange = 0..48
        val RadiusRange = 0..48

        internal fun decode(json: JSONObject?) = if (json == null) NotificationIndicatorStyle() else NotificationIndicatorStyle(
            useAppColor = json.optBoolean("useAppColor"),
            outlineRadiusDp = json.optInt("outlineRadiusDp", -1).takeIf { it >= 0 }?.coerceIn(RadiusRange),
            showCount = json.optBoolean("showCount"),
            shadeOpacity = json.optInt("shadeOpacity", DefaultShadeOpacity).coerceIn(0, 100),
            blurShadeBackground = json.optBoolean("blurShadeBackground", false),
            shadeBlurRadius = json.optInt("shadeBlurRadius", DefaultShadeBlurRadius).coerceIn(ShadeBlurRange),
        )
    }
}

data class ShortcutsFoldersSettings(
    val enabled: Boolean = true,
    /** Fork: app stacks grow to show every app (upstream's behavior) instead of paging sideways. */
    val expandAppStacks: Boolean = false,
    val swipeLeft: PopupGestureActions = PopupGestureActions.defaults(PopupGesture.SwipeLeft),
    val swipeRight: PopupGestureActions = PopupGestureActions.defaults(PopupGesture.SwipeRight),
    val doubleTap: PopupGestureActions = PopupGestureActions.defaults(PopupGesture.DoubleTap),
    val silentNotifications: NotificationDisplay = NotificationDisplay.Hidden,
    val normalNotifications: NotificationDisplay = NotificationDisplay.Normal,
    val popupSwipeDistanceDp: Int = 8,
    val popupSwipeAngleDegrees: Int = 45,
    val singleLineNotificationPreviews: Boolean = false,
    val multipleAppNotificationPreviews: Boolean = false,
    val reduceRepeatedSenders: Boolean = true,
    val insideGestures: Map<PopupGesture, PopupGestureActions> = DefaultInsideGestures,
    val notificationActions: Boolean = true,
    val notificationDirectReply: Boolean = true,
    val notificationSuggestedReplies: Boolean = true,
    val notificationProgress: Boolean = true,
    val hideDuringDnd: Boolean = false,
    val widerNotificationDetails: Boolean = false,
    val centerNotificationIcons: Boolean = true,
    val showAbsoluteNotificationTime: Boolean = false,
    val showNotificationPopupButton: Boolean = true,
    val compactNotificationArrow: Boolean = false,
    val notificationIndicators: Set<NotificationIndicator> = NotificationIndicator.defaults,
    val indicatorStyle: NotificationIndicatorStyle = NotificationIndicatorStyle(),
    val appStackGestures: Map<PopupGesture, PopupGestureActions> = mapOf(
        PopupGesture.SwipeLeft to swipeLeft, PopupGesture.SwipeRight to swipeRight),
) {
    fun gesture(gesture: PopupGesture, scope: PopupGestureScope = PopupGestureScope.List): PopupGestureActions = when (scope) {
        PopupGestureScope.InsidePopup -> insideGestures[gesture] ?: DefaultInsideGestures.getValue(gesture)
        PopupGestureScope.AppStack -> if (gesture == PopupGesture.DoubleTap) PopupGestureActions()
            else appStackGestures[gesture] ?: PopupGestureActions.defaults(gesture)
        PopupGestureScope.List -> when (gesture) {
            PopupGesture.SwipeLeft -> swipeLeft
            PopupGesture.SwipeRight -> swipeRight
            PopupGesture.DoubleTap -> doubleTap
        }
    }

    fun withGesture(gesture: PopupGesture, value: PopupGestureActions, scope: PopupGestureScope = PopupGestureScope.List): ShortcutsFoldersSettings = when (scope) {
        PopupGestureScope.InsidePopup -> copy(insideGestures = insideGestures + (gesture to value.normalized()))
        PopupGestureScope.AppStack -> if (gesture == PopupGesture.DoubleTap) this
            else copy(appStackGestures = appStackGestures + (gesture to value.normalized()))
        PopupGestureScope.List -> when (gesture) {
            PopupGesture.SwipeLeft -> copy(swipeLeft = value.normalized())
            PopupGesture.SwipeRight -> copy(swipeRight = value.normalized())
            PopupGesture.DoubleTap -> copy(doubleTap = value.normalized())
        }
    }

    fun showsNotification(silent: Boolean, expanded: Boolean, blockedByDnd: Boolean = false): Boolean = enabled &&
        !(hideDuringDnd && blockedByDnd) && (if (silent) silentNotifications else normalNotifications).visible(expanded)

    /** Select from already visible, newest-first notifications without changing the full pop-up. */
    fun previewNotifications(notifications: List<AppNotification>): List<AppNotification> =
        if (multipleAppNotificationPreviews) notifications.distinctBy { it.packageName } else notifications.take(1)

    fun encode(): String = JSONObject().put("enabled", enabled)
        .put("expandAppStacks", expandAppStacks)
        .put("swipeLeft", swipeLeft.json())
        .put("swipeRight", swipeRight.json())
        .put("doubleTap", doubleTap.json())
        .put("silentNotifications", silentNotifications.id)
        .put("normalNotifications", normalNotifications.id)
        .put("singleLineNotificationPreviews", singleLineNotificationPreviews)
        .put("multipleAppNotificationPreviews", multipleAppNotificationPreviews)
        .put("reduceRepeatedSenders", reduceRepeatedSenders)
        .put("insideGestures", JSONObject().apply {
            PopupGesture.entries.forEach { put(it.id, gesture(it, PopupGestureScope.InsidePopup).json()) }
        })
        .put("appStackGestures", JSONObject().apply {
            PopupGestureScope.AppStack.gestures.forEach { put(it.id, gesture(it, PopupGestureScope.AppStack).json()) }
        })
        .put("notificationActions", notificationActions)
        .put("notificationDirectReply", notificationDirectReply)
        .put("notificationSuggestedReplies", notificationSuggestedReplies)
        .put("notificationProgress", notificationProgress)
        .put("hideDuringDnd", hideDuringDnd)
        .put("widerNotificationDetails", widerNotificationDetails)
        .put("centerNotificationIcons", centerNotificationIcons)
        .put("showAbsoluteNotificationTime", showAbsoluteNotificationTime)
        .put("showNotificationPopupButton", showNotificationPopupButton)
        .put("compactNotificationArrow", compactNotificationArrow)
        .put("notificationIndicators", JSONArray(NotificationIndicator.entries.filter { it in notificationIndicators }.map { it.id }))
        .put("indicatorStyle", indicatorStyle.json())
        .put("popupSwipeDistanceDp", popupSwipeDistanceDp.coerceIn(0, 48))
        .put("popupSwipeAngleDegrees", popupSwipeAngleDegrees.coerceIn(10, 90)).toString()

    companion object {
        private val DefaultInsideGestures = PopupGestureActions.legacyInsideGestures()

        fun decode(value: String?): ShortcutsFoldersSettings = runCatching {
            val json = JSONObject(value ?: "{}")
            val left = PopupGestureActions.decode(json.optJSONArray("swipeLeft"),
                if (json.has("swipeLeftToOpenFirst")) PopupGestureActions(selected =
                    if (json.optBoolean("swipeLeftToOpenFirst")) setOf(PopupGestureAction.OpenFirstItem) else emptySet())
                else PopupGestureActions.defaults(PopupGesture.SwipeLeft))
            val right = PopupGestureActions.decode(json.optJSONArray("swipeRight"), PopupGestureActions.defaults(PopupGesture.SwipeRight))
            val inside = json.optJSONObject("insideGestures")
            val stack = json.optJSONObject("appStackGestures")
            ShortcutsFoldersSettings(
                enabled = json.optBoolean("enabled", true),
                expandAppStacks = json.optBoolean("expandAppStacks", false),
                swipeLeft = left,
                swipeRight = right,
                appStackGestures = mapOf(
                    PopupGesture.SwipeLeft to PopupGestureActions.decode(stack?.optJSONArray("swipeLeft"), left),
                    PopupGesture.SwipeRight to PopupGestureActions.decode(stack?.optJSONArray("swipeRight"), right)),
                insideGestures = if (inside == null) PopupGestureActions.legacyInsideGestures(left, right,
                    json.optBoolean("notificationSwipeRightDismiss", true))
                else PopupGesture.entries.associateWith { gesture ->
                    PopupGestureActions.decode(inside.optJSONArray(gesture.id), DefaultInsideGestures.getValue(gesture))
                },
                doubleTap = PopupGestureActions.decode(json.optJSONArray("doubleTap"), PopupGestureActions.defaults(PopupGesture.DoubleTap)),
                singleLineNotificationPreviews = json.optBoolean("singleLineNotificationPreviews", false),
                multipleAppNotificationPreviews = json.optBoolean("multipleAppNotificationPreviews", false),
                reduceRepeatedSenders = json.optBoolean("reduceRepeatedSenders", true),
                notificationActions = json.optBoolean("notificationActions", true),
                notificationDirectReply = json.optBoolean("notificationDirectReply", true),
                notificationSuggestedReplies = json.optBoolean("notificationSuggestedReplies", true),
                notificationProgress = json.optBoolean("notificationProgress", true),
                hideDuringDnd = json.optBoolean("hideDuringDnd", false),
                widerNotificationDetails = json.optBoolean("widerNotificationDetails", false),
                centerNotificationIcons = json.optBoolean("centerNotificationIcons", true),
                showAbsoluteNotificationTime = json.optBoolean("showAbsoluteNotificationTime", false),
                showNotificationPopupButton = json.optBoolean("showNotificationPopupButton", true),
                compactNotificationArrow = json.optBoolean("compactNotificationArrow", false),
                notificationIndicators = NotificationIndicator.decode(json.optJSONArray("notificationIndicators")),
                indicatorStyle = NotificationIndicatorStyle.decode(json.optJSONObject("indicatorStyle")),
                popupSwipeDistanceDp = json.optInt("popupSwipeDistanceDp", 8).coerceIn(0, 48),
                popupSwipeAngleDegrees = json.optInt("popupSwipeAngleDegrees", 45).coerceIn(10, 90),
                silentNotifications = NotificationDisplay.entries.firstOrNull { it.id == json.optString("silentNotifications") }
                    ?: NotificationDisplay.Hidden,
                normalNotifications = NotificationDisplay.entries.firstOrNull { it.id == json.optString("normalNotifications") }
                    ?: NotificationDisplay.Normal,
            )
        }.getOrDefault(ShortcutsFoldersSettings())
    }
}
