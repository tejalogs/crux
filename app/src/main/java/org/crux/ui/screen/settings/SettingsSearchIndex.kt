package org.crux.ui.screen.settings

import org.crux.R
import org.crux.ui.route.Route

internal const val SETTINGS_BREADCRUMB_SEPARATOR = " › "
private val SEARCH_WHITESPACE = Regex("\\s+")
private const val API_DYNAMIC_THEME = 31
private const val API_APP_LANGUAGE = 33

/** One searchable setting or screen. [path] is the breadcrumb above [title]; empty for hub-level screens. */
internal data class SettingsSearchEntry(
    val id: String,
    val title: String,
    val path: List<String>,
    val route: Route.Settings,
    /** Set only for Appearance entries; [route] is then Route.Settings.AppearanceTheme. */
    val initialTab: AppearanceStudioTab? = null,
    /** Fixed English words matched in addition to the visible text. */
    val keywords: List<String> = emptyList(),
)

internal fun SettingsSearchEntry.breadcrumb(): String = path.joinToString(SETTINGS_BREADCRUMB_SEPARATOR)

/** Where a result opens. Appearance tabs map to their own routes so the right tab is selected. */
internal fun SettingsSearchEntry.destination(): Route.Settings = initialTab?.let(::appearanceTabRoute) ?: route

internal fun appearanceTabRoute(tab: AppearanceStudioTab): Route.Settings =
    when (tab) {
        AppearanceStudioTab.Theme -> Route.Settings.AppearanceTheme
        AppearanceStudioTab.Layout -> Route.Settings.AppearanceLayout
        AppearanceStudioTab.Media -> Route.Settings.AppearanceMedia
        AppearanceStudioTab.Reader -> Route.Settings.AppearanceReader
    }

/** All whitespace-separated terms must appear in title, path or keywords. Blank query -> empty list. */
internal fun filterSettingsSearch(
    entries: List<SettingsSearchEntry>,
    query: String,
): List<SettingsSearchEntry> {
    val normalized = query.trim().lowercase()
    if (normalized.isEmpty()) return emptyList()
    val terms = normalized.split(SEARCH_WHITESPACE).filter { it.isNotBlank() }
    return entries
        .filter { entry -> entry.haystack().let { hay -> terms.all { hay.contains(it) } } }
        .sortedBy { it.rank(normalized, terms) } // stable: index order breaks ties
        .distinctBy { it.id }
}

private fun SettingsSearchEntry.haystack(): String =
    buildString {
        append(title.lowercase())
        path.forEach { append(' ').append(it.lowercase()) }
        keywords.forEach { append(' ').append(it.lowercase()) }
    }

/** 0 title starts with the query, 1 a title word starts with the first term, 2 title holds all terms, 3 other. */
private fun SettingsSearchEntry.rank(
    normalized: String,
    terms: List<String>,
): Int {
    val t = title.lowercase()
    return when {
        t.startsWith(normalized) -> 0
        t.split(SEARCH_WHITESPACE).any { it.startsWith(terms.first()) } -> 1
        terms.all { t.contains(it) } -> 2
        else -> 3
    }
}

/**
 * Builds the leaf index from string resources. [text] resolves a string id (Resources::getString in the
 * app, a fake in tests). [sdkInt] and [isDebug] hide entries whose rows are hidden on this device/build.
 */
internal fun buildSettingsSearchIndex(
    text: (Int) -> String,
    sdkInt: Int,
    isDebug: Boolean,
): List<SettingsSearchEntry> {
    val accS = text(R.string.settings_accounts_sites_title)
    val app = text(R.string.settings_appearance_hub_title)
    val br = text(R.string.settings_browsing_title)
    val pr = text(R.string.settings_privacy_security_title)
    val ai = text(R.string.settings_ai_config_title)
    val st = text(R.string.settings_storage_backup_title)
    val ab = text(R.string.settings_about_title)
    val adv = text(R.string.settings_advanced_title)
    val tabTheme = text(AppearanceStudioTab.Theme.labelRes)
    val tabLayout = text(AppearanceStudioTab.Layout.labelRes)
    val tabMedia = text(AppearanceStudioTab.Media.labelRes)
    val tabReader = text(AppearanceStudioTab.Reader.labelRes)
    val refresh = text(R.string.settings_browser_refresh_header)
    val links = text(R.string.settings_section_links)
    val webTabs = text(R.string.settings_section_web_tabs)
    val general = text(R.string.settings_section_general)
    val security = text(R.string.settings_section_security)
    val cleanLinks = text(R.string.settings_section_clean_links)
    val webProtection = text(R.string.settings_section_web_protection)
    val trafficLog = text(R.string.settings_privacy_traffic_log_title)
    val provider = text(R.string.settings_ai_section_provider)
    val features = text(R.string.settings_ai_section_features)
    val dataCache = text(R.string.settings_storage_section_data_cache)
    val offline = text(R.string.settings_storage_section_offline)
    val diagnostics = text(R.string.settings_advanced_section_diagnostics)
    val aiEngine = text(R.string.settings_advanced_section_ai_engine)
    val housekeeping = text(R.string.settings_advanced_section_housekeeping)
    val tools = text(R.string.settings_advanced_section_tools)
    val developer = text(R.string.settings_advanced_section_developer)

    fun entry(
        id: String,
        titleRes: Int,
        path: List<String>,
        route: Route.Settings,
        vararg keywords: String,
        tab: AppearanceStudioTab? = null,
    ) = SettingsSearchEntry(id, text(titleRes), path, route, tab, keywords.toList())

    return buildList {
        add(entry("accounts", R.string.settings_accounts_sites_title, emptyList(), Route.Settings.Accounts, "rss", "feeds", "login", "sign in", "instagram", "linkedin", "x", "twitter", "reddit", "mastodon", "platforms"))
        add(entry("web_sessions", R.string.privacy_web_sessions_title, listOf(accS), Route.Settings.Accounts, "sign out", "logout", "cookies", "clear session"))
        add(entry("clear_all_sites", R.string.web_tweaks_clear_all_data, listOf(accS), Route.Settings.Accounts, "sign out", "wipe", "cookies"))
        add(entry("appearance", R.string.settings_appearance_hub_title, emptyList(), Route.Settings.AppearanceTheme, "look", "style"))
        if (sdkInt >= API_APP_LANGUAGE) add(entry("app_language", R.string.settings_language_title, listOf(app, tabTheme), Route.Settings.AppearanceTheme, "locale", "language", tab = AppearanceStudioTab.Theme))
        add(entry("theme", R.string.settings_appearance_theme, listOf(app, tabTheme), Route.Settings.AppearanceTheme, "dark mode", "light mode", "night", tab = AppearanceStudioTab.Theme))
        add(entry("grayscale", R.string.crux_grayscale_title, listOf(app, tabTheme), Route.Settings.AppearanceTheme, "calm", "black and white", tab = AppearanceStudioTab.Theme))
        add(entry("paper_tint", R.string.crux_paper_tint_title, listOf(app, tabTheme), Route.Settings.AppearanceTheme, "calm", "sepia", "warm", tab = AppearanceStudioTab.Theme))
        add(entry("pure_black", R.string.settings_appearance_theme_pure_color, listOf(app, tabTheme), Route.Settings.AppearanceTheme, "oled", "amoled", tab = AppearanceStudioTab.Theme))
        if (sdkInt >= API_DYNAMIC_THEME) add(entry("dynamic_theme", R.string.settings_appearance_dynamic_theme, listOf(app, tabTheme), Route.Settings.AppearanceTheme, "material you", "wallpaper", tab = AppearanceStudioTab.Theme))
        add(entry("theme_color", R.string.settings_appearance_theme_color, listOf(app, tabTheme), Route.Settings.AppearanceTheme, "accent", tab = AppearanceStudioTab.Theme))
        add(entry("avatar_shape", R.string.settings_appearance_avatar_shape, listOf(app, tabTheme), Route.Settings.AppearanceTheme, "round", "square", tab = AppearanceStudioTab.Theme))
        add(entry("font_size", R.string.settings_appearance_font_size_diff, listOf(app, tabTheme), Route.Settings.AppearanceTheme, "text size", tab = AppearanceStudioTab.Theme))
        add(entry("dock_style", R.string.settings_appearance_bottombar_style, listOf(app, tabLayout), Route.Settings.AppearanceTheme, "dock", "navigation bar", "floating", tab = AppearanceStudioTab.Layout))
        add(entry("dock_behavior", R.string.settings_appearance_bottombar_behavior, listOf(app, tabLayout), Route.Settings.AppearanceTheme, "dock", "hide on scroll", tab = AppearanceStudioTab.Layout))
        add(entry("dock_labels", R.string.settings_appearance_show_bottom_bar_labels, listOf(app, tabLayout), Route.Settings.AppearanceTheme, "dock", "labels", tab = AppearanceStudioTab.Layout))
        add(entry("deck_mode", R.string.settings_appearance_deck_mode, listOf(app, tabLayout), Route.Settings.AppearanceTheme, "columns", "tablet", tab = AppearanceStudioTab.Layout))
        add(entry("timeline_display", R.string.settings_appearance_timeline_display_mode, listOf(app, tabLayout), Route.Settings.AppearanceTheme, "card", "plain", "gallery", "feed", tab = AppearanceStudioTab.Layout))
        add(entry("absolute_timestamp", R.string.settings_appearance_absolute_timestamp, listOf(app, tabLayout), Route.Settings.AppearanceTheme, "time", "date", "feed", tab = AppearanceStudioTab.Layout))
        add(entry("lite_mode", R.string.settings_lite_mode_title, listOf(app, tabMedia), Route.Settings.AppearanceTheme, "data saver", "images", tab = AppearanceStudioTab.Media))
        add(entry("save_location", R.string.settings_media_save_location, listOf(app, tabMedia), Route.Settings.AppearanceTheme, "download", "folder", tab = AppearanceStudioTab.Media))
        add(entry("reader_text_size", R.string.settings_search_reader_text_size, listOf(app, tabReader), Route.Settings.AppearanceTheme, "font size", "kindle", tab = AppearanceStudioTab.Reader))
        add(entry("reader_mode", R.string.reader_mode, listOf(app, tabReader), Route.Settings.AppearanceTheme, "pages", "scroll", tab = AppearanceStudioTab.Reader))
        add(entry("reader_theme", R.string.reader_theme, listOf(app, tabReader), Route.Settings.AppearanceTheme, "sepia", "paper", tab = AppearanceStudioTab.Reader))
        add(entry("reader_font", R.string.reader_font, listOf(app, tabReader), Route.Settings.AppearanceTheme, "serif", "typeface", tab = AppearanceStudioTab.Reader))
        add(entry("reader_spacing", R.string.reader_spacing, listOf(app, tabReader), Route.Settings.AppearanceTheme, "line height", tab = AppearanceStudioTab.Reader))
        add(entry("browsing", R.string.settings_browsing_title, emptyList(), Route.Settings.Behavior, "browser", "links", "refresh"))
        add(entry("refresh_on_launch", R.string.settings_refresh_home_timeline_on_launch, listOf(br, refresh), Route.Settings.Behavior, "launch", "startup"))
        add(entry("auto_refresh", R.string.settings_home_timeline_auto_refresh_interval, listOf(br, refresh), Route.Settings.Behavior, "interval", "minutes"))
        add(entry("link_opening", R.string.settings_link_open_defaults_title, listOf(br, links), Route.Settings.LinkOpenDefaults, "default browser", "open with"))
        add(entry("open_in_reader", R.string.web_tweaks_open_in_reader, listOf(br, links), Route.Settings.Behavior, "reader", "articles"))
        add(entry("unread_dots", R.string.settings_unread_dots_title, listOf(br, webTabs), Route.Settings.Behavior, "notifications", "badge"))
        add(entry("remember_tab", R.string.web_tweaks_remember_tab_position, listOf(br, webTabs), Route.Settings.Behavior, "scroll", "restore"))
        add(entry("native_bookmark", R.string.web_native_bookmark_title, listOf(br, webTabs), Route.Settings.Behavior, "bookmark", "save", "reading list"))
        add(entry("engagement_counts", R.string.web_tweaks_calm_metrics, listOf(br, webTabs), Route.Settings.Behavior, "likes", "calm", "numbers"))
        add(entry("pinch_zoom", R.string.web_tweaks_pinch_zoom, listOf(br, webTabs), Route.Settings.Behavior, "zoom"))
        add(entry("haptics", R.string.settings_appearance_haptics, listOf(br, general), Route.Settings.Behavior, "vibration", "vibrate"))
        add(entry("privacy", R.string.settings_privacy_security_title, emptyList(), Route.Settings.Privacy, "privacy", "trackers", "security"))
        add(entry("app_lock", R.string.settings_privacy_app_lock, listOf(pr, security), Route.Settings.Privacy, "fingerprint", "pin", "biometric"))
        add(entry("secure_window", R.string.web_tweaks_secure_window, listOf(pr, security), Route.Settings.Privacy, "screenshot", "recents"))
        add(entry("clean_links_feeds", R.string.settings_privacy_clean_links_feeds, listOf(pr, cleanLinks), Route.Settings.Privacy, "strip tracking parameters", "utm", "fbclid"))
        add(entry("clean_links_web", R.string.settings_privacy_clean_links_web, listOf(pr, cleanLinks), Route.Settings.Privacy, "clean outgoing links", "utm", "redirects"))
        add(entry("third_party_cookies", R.string.web_tweaks_block_third_party_cookies, listOf(pr, webProtection), Route.Settings.Privacy, "cookies", "tracking"))
        add(entry("gpc", R.string.web_tweaks_gpc, listOf(pr, webProtection), Route.Settings.Privacy, "do not track", "opt out"))
        add(entry("site_tweaks", R.string.web_tweaks_title, listOf(pr, webProtection), Route.Settings.PrivacyTweaks, "strict", "ads", "reels", "focus", "autoplay", "protection"))
        add(entry("privacy_checkup", R.string.privacy_checkup_title, listOf(pr), Route.Settings.PrivacyCheckup, "ad settings", "data"))
        add(entry("record_requests", R.string.settings_privacy_traffic_log, listOf(pr, trafficLog), Route.Settings.Privacy, "logging", "network"))
        add(entry("traffic_log", R.string.settings_privacy_traffic_log_title, listOf(pr, trafficLog), Route.Settings.PrivacyTrafficLog, "requests", "hosts"))
        add(entry("ai", R.string.settings_ai_config_title, emptyList(), Route.Settings.AiConfig, "llm", "gemma", "on-device"))
        add(entry("on_device_models", R.string.settings_ai_config_on_device_model, listOf(ai, provider), Route.Settings.AiConfig, "download", "model", "gemma"))
        add(entry("tldr", R.string.settings_ai_config_enable_tldr, listOf(ai, features), Route.Settings.AiConfig, "summary", "tldr"))
        add(entry("storage", R.string.settings_storage_backup_title, emptyList(), Route.Settings.Storage, "cache", "backup"))
        add(entry("clear_image_cache", R.string.settings_storage_clear_image_cache, listOf(st, dataCache), Route.Settings.Storage, "images", "cache"))
        add(entry("export", R.string.settings_storage_export_data, listOf(st, dataCache), Route.Settings.Storage, "backup"))
        add(entry("import", R.string.settings_storage_import_data, listOf(st, dataCache), Route.Settings.Storage, "restore"))
        add(entry("media_cache_limit", R.string.storage_media_cache_limit, listOf(st, offline), Route.Settings.Storage, "cache size"))
        add(entry("prefetch", R.string.storage_prefetch_media, listOf(st, offline), Route.Settings.Storage, "offline"))
        add(entry("wifi_only", R.string.storage_wifi_only, listOf(st, offline), Route.Settings.Storage, "wifi", "mobile data"))
        add(entry("reading_list_cache", R.string.storage_reading_list_cache, listOf(st, offline), Route.Settings.Storage, "offline"))
        add(entry("about", R.string.settings_about_title, emptyList(), Route.Settings.About, "version", "crux"))
        add(entry("check_updates", R.string.settings_check_for_updates, listOf(ab), Route.Settings.About, "update", "version"))
        add(entry("auto_check_updates", R.string.settings_auto_check_updates, listOf(ab), Route.Settings.About, "update"))
        add(entry("site_fixes", R.string.settings_site_fixes, listOf(ab), Route.Settings.About, "rules", "fixes", "broken", "tweaks"))
        add(entry("replay_tour", R.string.crux_replay_welcome, listOf(ab), Route.Settings.About, "onboarding", "intro", "welcome"))
        add(entry("oss_licenses", R.string.settings_about_open_source_licenses, listOf(ab), Route.Settings.OpenSourceLicenses, "licenses", "libraries"))
        add(entry("report_issue", R.string.settings_about_report_issue, listOf(ab), Route.Settings.About, "bug", "feedback"))
        add(entry("source_code", R.string.settings_about_source_code, listOf(ab), Route.Settings.About, "github", "repository"))
        add(entry("license", R.string.settings_about_license, listOf(ab), Route.Settings.About, "gpl", "terms"))
        add(entry("privacy_policy", R.string.settings_privacy_policy, listOf(ab), Route.Settings.About, "policy", "data"))
        add(entry("advanced", R.string.settings_advanced_title, emptyList(), Route.Settings.Advanced, "developer", "diagnostics"))
        add(entry("app_logs", R.string.settings_storage_app_log, listOf(adv, diagnostics), Route.Settings.AppLogging, "logs", "debug"))
        add(entry("blocklist", R.string.settings_privacy_open_blocklist, listOf(adv, diagnostics), Route.Settings.PrivacyBlocklist, "block", "hosts"))
        add(entry("hardware_backend", R.string.settings_ai_config_on_device_backend, listOf(adv, aiEngine), Route.Settings.Advanced, "gpu", "npu", "cpu"))
        add(entry("mtp", R.string.settings_ai_config_on_device_mtp, listOf(adv, aiEngine), Route.Settings.Advanced, "speed"))
        add(entry("ollama", R.string.settings_ai_config_on_device_ollama, listOf(adv, aiEngine), Route.Settings.Advanced, "localhost", "server"))
        add(entry("tldr_prompt", R.string.settings_ai_config_tldr_prompt, listOf(adv, aiEngine), Route.Settings.Advanced, "prompt", "summary"))
        add(entry("clear_database", R.string.settings_storage_clear_database, listOf(adv, housekeeping), Route.Settings.Advanced, "database", "articles"))
        add(entry("retention", R.string.storage_feed_cache_retention, listOf(adv, housekeeping), Route.Settings.Advanced, "days", "database"))
        add(entry("auto_prune", R.string.storage_auto_prune, listOf(adv, housekeeping), Route.Settings.Advanced, "database", "cleanup"))
        add(entry("prune_now", R.string.storage_prune_now, listOf(adv, housekeeping), Route.Settings.Advanced, "database", "cleanup"))
        add(entry("in_app_browser", R.string.settings_hardened_browser_title, listOf(adv, tools), Route.Settings.HardenedBrowser, "private browser", "hardened"))
        add(entry("reset_web_tweaks", R.string.web_tweaks_reset_defaults, listOf(adv, webTabs), Route.Settings.Advanced, "reset", "defaults"))
        if (isDebug) add(entry("simulate_update", R.string.settings_test_update_prompt, listOf(adv, developer), Route.Settings.Advanced, "debug", "notification"))
        if (isDebug) add(entry("color_tokens", R.string.settings_color_space_title, listOf(adv, developer), Route.Settings.ColorSpace, "debug", "palette"))
    }
}
