package com.prism.player.core.settings

/** Enumerated keys only. New credentials, URLs, custom text and identifiers stay private by default. */
internal object PortableSettings {
    val keys = setOf(
        "themeMode", "visualStyle", "enablePosterDiffusion", "glassLight", "ambientBlur", "ambientFade",
        "ambientMode", "glassBlur", "controlBlur", "glassLens", "enableLiquidGlass", "showSearchOrb",
        "tabletMode", "enableListOverscroll", "autoCollapseDockOnScroll", "transitionDurationMs", "heroStyle", "posterColumns", "showRatingBadge",
        "showHomeHero", "showHomeContinueWatching", "playHomeContinueOnTap", "showHomeCategoryShelves", "showHomeCapabilities",
        "enableMediaBadges", "showBadgesInPlayer", "showBadgesInResourceCards", "showRatingsBar", "showEpisodeSynopsis",
        "enginePreference", "mpvHwdecMode", "dolbyOutputPolicy", "exoDvToneMapMode", "mpvPreferHdrBase",
        "toneMappingAlgorithm", "p5Fast", "mpvSuperResMode", "mpvInterpolationMode", "audioDownmixStereo",
        "bufferSizeMb", "maxBufferDurationSec", "diskCacheEnabled", "diskCacheWifiOnly", "diskCacheMaxMb",
        "instantStartEnabled", "resumeSeekMode", "seekStepSeconds", "tapLeft", "tapRight", "holdLeft",
        "holdRight", "swipeLevels", "swipeSeek", "holdSlide", "slowSpeed", "doubleTapSeek",
        "seekForwardSeconds", "seekBackwardSeconds", "playerOrientation", "autoPlayNextLimit", "isoPlayMode",
        "autoEnterPipOnLeave", "backgroundAudioPlayback", "rememberSeriesTracks", "assRenderMode"
    )
}
