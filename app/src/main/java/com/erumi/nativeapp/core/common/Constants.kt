package com.erumi.nativeapp.core.common

object Constants {
    const val USER_AGENT = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36"
    const val ALLANIME_API_URL = "https://api.mkissa.net/api"
    const val ALLANIME_REFERER = "https://mkissa.to"
    const val ANILIST_GQL_URL = "https://graphql.anilist.co"
    const val HIANIME_BASE_URL = "https://hianime.at"
    const val ANIDB_BASE_URL = "https://anidb.app"
    const val ANINEKO_BASE_URL = "https://anineko.to"

    const val DATABASE_NAME = "erumi_native_db"
    const val DATASTORE_PREFS_NAME = "erumi_preferences"

    // Default Playback Preferences
    const val DEFAULT_PREFERRED_QUALITY = "1080p"
    const val DEFAULT_AUTO_NEXT = true
    const val DEFAULT_SUB_LANG = "en"
    const val DEFAULT_AUDIO_LANG = "sub"
    const val DEFAULT_SKIP_INTRO = true
    const val DEFAULT_SKIP_INTRO_SECONDS = 85
    const val THEME_DARK_CINEMA = "Dark Cinema"
    const val THEME_OLED_BLACK = "OLED Black"
    const val THEME_MONOCHROME = "Monochrome"
    const val THEME_MIDNIGHT_TEAL = "Midnight Teal"
    const val THEME_ARCTIC_LIGHT = "Arctic Light"
    const val THEME_GRAPHITE = "Graphite"
    const val THEME_EMERALD = "Emerald"
    const val THEME_CRIMSON = "Crimson"
    const val DEFAULT_APP_THEME = THEME_MIDNIGHT_TEAL

    const val THEME_MODE_SYSTEM = "system"
    const val THEME_MODE_LIGHT = "light"
    const val THEME_MODE_DARK = "dark"
    const val DEFAULT_THEME_MODE = THEME_MODE_DARK
}
