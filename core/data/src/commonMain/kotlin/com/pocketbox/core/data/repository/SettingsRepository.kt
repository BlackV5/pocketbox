package com.pocketbox.core.data.repository

import com.pocketbox.core.data.platform.SettingsStore
import com.pocketbox.core.model.AppSettings
import com.pocketbox.core.model.GlassMode
import com.pocketbox.core.model.NavPosition
import com.pocketbox.core.model.ParseOptions
import com.pocketbox.core.model.StartPage
import com.pocketbox.core.model.ThemeMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 设置项读写。写入即持久化（SharedPreferences / java.util.prefs），
 * 同时把新值推给 StateFlow，界面无需再读一次磁盘。
 */
class SettingsRepository(private val store: SettingsStore) {

    private val _settings = MutableStateFlow(read())
    val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    val current: AppSettings get() = _settings.value

    fun update(transform: (AppSettings) -> AppSettings): AppSettings {
        val next = transform(_settings.value)
        write(next)
        _settings.value = next
        return next
    }

    private fun read(): AppSettings = AppSettings(
        navPosition = enumOf(store.getString(Keys.NAV_POSITION, NavPosition.BOTTOM.name), NavPosition.BOTTOM),
        themeMode = enumOf(store.getString(Keys.THEME_MODE, ThemeMode.SYSTEM.name), ThemeMode.SYSTEM),
        accentId = store.getString(Keys.ACCENT, "blue"),
        glassMode = enumOf(store.getString(Keys.GLASS, GlassMode.AUTO.name), GlassMode.AUTO),
        // 历史版本里可能存了全角 ￥（U+FFE5），统一收敛到半角 ¥（U+00A5）
        currencySymbol = store.getString(Keys.CURRENCY, "¥").let { if (it == "￥") "¥" else it },
        monthlyBudgetCents = store.getLong(Keys.BUDGET, 0L),
        pickupRetentionDays = store.getInt(Keys.RETENTION, 30),
        mirrorId = store.getString(Keys.MIRROR_ID, "ghfast"),
        customMirrorPrefix = store.getString(Keys.MIRROR_CUSTOM, ""),
        mirrorPrefixOverride = store.getString(Keys.MIRROR_OVERRIDE, ""),
        autoCheckUpdate = store.getBoolean(Keys.AUTO_UPDATE, true),
        hapticsEnabled = store.getBoolean(Keys.HAPTICS, true),
        lastUpdateCheckAt = store.getLong(Keys.LAST_UPDATE_CHECK, 0L),
        startPage = StartPage.of(store.getString(Keys.START_PAGE, StartPage.LEDGER.id)).id,
        hourlyRateCents = store.getLong(Keys.HOURLY_RATE, 0L),
        webdavUrl = store.getString(Keys.WEBDAV_URL, ""),
        webdavUser = store.getString(Keys.WEBDAV_USER, ""),
        webdavPassword = store.getString(Keys.WEBDAV_PASSWORD, ""),
        webdavPath = store.getString(Keys.WEBDAV_PATH, AppSettings.DEFAULT_WEBDAV_PATH),
        parse = ParseOptions(
            codeKeywords = ParseOptions.cleanKeywords(
                store.getString(Keys.PARSE_KEYWORDS, ParseOptions.DEFAULT_KEYWORDS.joinToString("|")),
            ),
            detectLocker = store.getBoolean(Keys.PARSE_LOCKER, true),
            detectShelf = store.getBoolean(Keys.PARSE_SHELF, true),
            detectPhoneTail = store.getBoolean(Keys.PARSE_TAIL, true),
            fallbackCode = store.getBoolean(Keys.PARSE_FALLBACK, true),
            autoStation = store.getBoolean(Keys.PARSE_STATION, true),
            noteLength = store.getInt(Keys.PARSE_NOTE, ParseOptions.DEFAULT_NOTE_LENGTH),
        ),
    )

    private fun write(settings: AppSettings) {
        store.putString(Keys.NAV_POSITION, settings.navPosition.name)
        store.putString(Keys.THEME_MODE, settings.themeMode.name)
        store.putString(Keys.ACCENT, settings.accentId)
        store.putString(Keys.GLASS, settings.glassMode.name)
        store.putString(Keys.CURRENCY, settings.currencySymbol)
        store.putLong(Keys.BUDGET, settings.monthlyBudgetCents)
        store.putInt(Keys.RETENTION, settings.pickupRetentionDays)
        store.putString(Keys.MIRROR_ID, settings.mirrorId)
        store.putString(Keys.MIRROR_CUSTOM, settings.customMirrorPrefix)
        store.putString(Keys.MIRROR_OVERRIDE, settings.mirrorPrefixOverride)
        store.putBoolean(Keys.AUTO_UPDATE, settings.autoCheckUpdate)
        store.putBoolean(Keys.HAPTICS, settings.hapticsEnabled)
        store.putLong(Keys.LAST_UPDATE_CHECK, settings.lastUpdateCheckAt)
        store.putString(Keys.START_PAGE, settings.startPage)
        store.putLong(Keys.HOURLY_RATE, settings.hourlyRateCents)
        store.putString(Keys.WEBDAV_URL, settings.webdavUrl)
        store.putString(Keys.WEBDAV_USER, settings.webdavUser)
        store.putString(Keys.WEBDAV_PASSWORD, settings.webdavPassword)
        store.putString(Keys.WEBDAV_PATH, settings.webdavPath)
        store.putString(Keys.PARSE_KEYWORDS, settings.parse.keywordSpec)
        store.putBoolean(Keys.PARSE_LOCKER, settings.parse.detectLocker)
        store.putBoolean(Keys.PARSE_SHELF, settings.parse.detectShelf)
        store.putBoolean(Keys.PARSE_TAIL, settings.parse.detectPhoneTail)
        store.putBoolean(Keys.PARSE_FALLBACK, settings.parse.fallbackCode)
        store.putBoolean(Keys.PARSE_STATION, settings.parse.autoStation)
        store.putInt(Keys.PARSE_NOTE, settings.parse.noteLength)
    }

    private inline fun <reified T : Enum<T>> enumOf(raw: String, fallback: T): T =
        runCatching { enumValueOf<T>(raw) }.getOrDefault(fallback)

    private object Keys {
        const val NAV_POSITION = "nav.position"
        const val THEME_MODE = "theme.mode"
        const val ACCENT = "theme.accent"
        const val GLASS = "theme.glass"
        const val CURRENCY = "ledger.currency"
        const val BUDGET = "ledger.budget"
        const val RETENTION = "pickup.retentionDays"
        const val MIRROR_ID = "update.mirrorId"
        const val MIRROR_CUSTOM = "update.mirrorCustom"
        const val MIRROR_OVERRIDE = "update.mirrorOverride"
        const val AUTO_UPDATE = "update.auto"
        const val HAPTICS = "ui.haptics"
        const val LAST_UPDATE_CHECK = "update.lastCheck"
        const val START_PAGE = "ui.startPage"
        const val HOURLY_RATE = "work.hourlyRate"
        const val WEBDAV_URL = "backup.webdavUrl"
        const val WEBDAV_USER = "backup.webdavUser"
        const val WEBDAV_PASSWORD = "backup.webdavPassword"
        const val WEBDAV_PATH = "backup.webdavPath"
        const val PARSE_KEYWORDS = "pickup.parse.keywords"
        const val PARSE_LOCKER = "pickup.parse.locker"
        const val PARSE_SHELF = "pickup.parse.shelf"
        const val PARSE_TAIL = "pickup.parse.tail"
        const val PARSE_FALLBACK = "pickup.parse.fallback"
        const val PARSE_STATION = "pickup.parse.station"
        const val PARSE_NOTE = "pickup.parse.noteLength"
    }
}
