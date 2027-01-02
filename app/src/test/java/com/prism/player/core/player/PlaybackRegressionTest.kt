package com.prism.player.core.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackRegressionTest {
    @Test fun assRenderingUsesScreenPixelsAsACeilingAndKeepsSmallerOverlays() {
        assertEquals(4_096_000, AssSurfaceSizeLogic.renderPixelLimit(2560, 1600))
        assertEquals(4_096_000, AssSurfaceSizeLogic.renderPixelLimit(1600, 2560))
        assertEquals(921_600, AssSurfaceSizeLogic.renderPixelLimit(1280, 720))
        assertEquals(Int.MAX_VALUE, AssSurfaceSizeLogic.renderPixelLimit(65536, 65536))
        assertEquals(1280 to 720, AssSurfaceSizeLogic.resolveValidSurfaceSize(
            assOverlayW = 1280, assOverlayH = 720, surfaceW = 2560, surfaceH = 1600,
            videoW = 3840, videoH = 2160
        ))
    }

    @Test fun sustainedDropsRequireThreeBadWindowsAfterWarmup() {
        val monitor = SustainedFrameDrops()
        for (i in 0..3) assertTrue(!monitor.sample(i * 2000L, i * 45, i * 5))
        assertTrue(monitor.sample(8000L, 180, 20))
        assertTrue(!monitor.sample(10000L, 225, 25))
    }

    @Test fun isolatedDropsSeeksAndCounterChangesDoNotSwitchEngine() {
        val monitor = SustainedFrameDrops()
        var rendered = 0
        var dropped = 0
        for ((i, loss) in listOf(0, 23, 9, 8, 0, 7, 9, 7, 7, 6, 0).withIndex()) {
            if (i == 7) monitor.reset()
            rendered += 50 - loss
            dropped += loss
            assertTrue(!monitor.sample(i * 2000L, rendered, dropped))
        }
        assertTrue(!monitor.sample(22000L, 0, 0))
        assertTrue(!monitor.sample(30000L, 4, 10))
    }

    @Test fun highFrameRatesUseTheDroppedRatio() {
        val monitor = SustainedFrameDrops()
        for (i in 0..8) assertTrue(!monitor.sample(i * 2000L, i * 111, i * 9))
    }


    @Test fun launchKeepsRestoredHomeAndOnlyLoadsMissingContent() {
        assertTrue(HeroBatchRefreshLogic.needsInitialLoad(false, false))
        assertTrue(!HeroBatchRefreshLogic.needsInitialLoad(true, true))
        assertTrue(!HeroBatchRefreshLogic.needsInitialLoad(true, false))
        assertTrue(!HeroBatchRefreshLogic.needsInitialLoad(false, true))
        assertEquals(600_000L, HeroBatchRefreshLogic.DEFAULT_AUTO_REFRESH_INTERVAL_MS)
    }

    @Test fun heroTransitionsNeverBlendBodyTextOrExposeEmptyCaptionHandoff() {
        for (step in 0..1000) {
            val p = step / 1000f
            if (HeroTransitionMath.detailHeroAlpha(p) > 0f) assertEquals(1f, HeroTransitionMath.homeCover(p), .0001f)
            if (HeroTransitionMath.captionReveal(p) > 0f) assertEquals(1f, HeroTransitionMath.captionArrival(p), .0001f)
            assertEquals(HeroTransitionMath.pagerTextAlpha(p), HeroTransitionMath.pagerTextAlpha(-p), .0001f)
        }
        assertEquals(1f, HeroTransitionMath.pagerTextAlpha(0f), .0001f)
        assertEquals(0f, HeroTransitionMath.pagerTextAlpha(.5f), .0001f)
    }

    @org.junit.Test fun heroCaptionHandoffIsReversibleAndBounded() {
        val steps = (0..100).map { it / 100f }
        val title = steps.map(HeroTransitionMath::captionReveal)
        val text = steps.map(HeroTransitionMath::detailTextReveal)
        val summary = steps.map(HeroTransitionMath::secondaryFade)
        for (values in listOf(text, summary.reversed())) {
            org.junit.Assert.assertTrue(values.first() == 0f && values.last() == 1f)
            org.junit.Assert.assertTrue(values.zipWithNext().all { (a, b) -> b >= a && b - a < .08f })
        }
        // Captions hand off directly at flight end so they cannot linger over the landing frame.
        org.junit.Assert.assertTrue(title.take(70).all { it == 0f })
        org.junit.Assert.assertTrue(title.drop(70).all { it == 1f })
        org.junit.Assert.assertTrue(steps.indices.none { text[it] > 0f && summary[it] > 0f })
    }

    @Test fun portableBackupExcludesConnectionAndIdentityData() {
        val keys = com.prism.player.core.settings.PortableSettings.keys
        assertTrue(keys.containsAll(listOf("themeMode", "dolbyOutputPolicy", "mpvPreferHdrBase")))
        assertTrue(keys.none { it.contains(Regex("(?i)key|token|cookie|account|url|sources|server|header|history|password|device")) })
    }

    @Test fun sessionOnlyPushesOnChangeDriftOrHeartbeat() {
        fun update(ms: Long, pos: Long, playing: Boolean = true) =
            PlaybackMediaSessionLogic.shouldPushPlaybackStateUpdate(
                true, false, 1f, "a", false, false, 0, 0,
                playing, false, 1f, "a", false, false, pos, ms)
        assertTrue(!update(500, 500))
        assertTrue(update(500, 500, false))
        assertTrue(update(1000, 30000))
        assertTrue(update(16000, 16000))
    }

    @Test fun hdrPreferenceProtectsP5AndUnknownProfiles() {
        val base = DolbyOutputPolicy.HDR_BASE_FALLBACK
        for (profile in listOf(DvProfile.PROFILE_5, DvProfile.NONE, DvProfile.OTHER_DV)) {
            assertEquals(DolbyOutputPolicy.AUTO, DolbyVisionPolicyLogic.effectivePolicy(base, profile))
        }
        assertEquals(DvDecoderDecision.NATIVE_DV_ONLY,
            DolbyVisionPolicyLogic.selectDecoderStrategy(DvProfile.PROFILE_5, base, true, true))
        assertEquals(DvDecoderDecision.REJECT_UNSUPPORTED_P5,
            DolbyVisionPolicyLogic.selectDecoderStrategy(DvProfile.PROFILE_5, base, false, true))
    }

    @Test fun hdrPreferenceChoosesBaseOnlyOnCompatibleProfiles() {
        for (profile in listOf(DvProfile.PROFILE_7, DvProfile.PROFILE_8)) {
            assertEquals(DvDecoderDecision.HEVC_BASE_ONLY, DolbyVisionPolicyLogic.selectDecoderStrategy(
                profile, DolbyOutputPolicy.HDR_BASE_FALLBACK, true, true))
            assertEquals(DvDecoderDecision.NATIVE_DV_ONLY, DolbyVisionPolicyLogic.selectDecoderStrategy(
                profile, DolbyOutputPolicy.HDR_BASE_FALLBACK, true, false))
        }
    }

    @Test fun mpvBaseFilterRequiresPositiveProfileAndOptIn() {
        for (profile in listOf(null, 0, 5, 7, 8, 9)) {
            assertEquals(profile == 7 || profile == 8, DolbyVisionPolicyLogic.useMpvBase(true, profile, false))
            assertTrue(!DolbyVisionPolicyLogic.useMpvBase(true, profile, true))
            assertTrue(!DolbyVisionPolicyLogic.useMpvBase(false, profile, false))
        }
    }

    @Test fun seekUsesExtractorCursorForVariableBitrate() {
        val state = DiskPrefetchLogic.computeMedia3DiskCacheState(
            positionMs = 30_000, durationMs = 100_000, ramBufferedMs = 40_000,
            spans = listOf(0L to 100L, 700L to 800L, 750L to 850L),
            totalContentBytes = 1_000, bitrateBps = 0, readEndBytes = 700
        )
        assertEquals(70_000L, state.contiguousEndMs)
        assertEquals(150L, state.contiguousForwardBytes)
        assertEquals(250L, state.totalCachedBytes)
        assertEquals(0.4f, state.normalizedRanges.last().first, 0.00001f)
    }

    @Test fun distantDataDoesNotBridgeAnUncachedHole() {
        val state = DiskPrefetchLogic.computeMedia3DiskCacheState(
            10_000, 100_000, 20_000, listOf(0L to 99L, 101L to 200L), 500, 0, 100
        )
        assertEquals(20_000L, state.contiguousEndMs)
        assertEquals(0L, state.contiguousForwardBytes)
        assertEquals(2, state.normalizedRanges.size)
    }

    @Test fun unknownLengthDoesNotTreatBudgetAsFileSize() {
        val state = DiskPrefetchLogic.computeMedia3DiskCacheState(
            50_000, 100_000, 55_000, listOf(60_000_000L to 62_000_000L), -1, 8_000_000, 60_000_000
        )
        assertEquals(57_000L, state.contiguousEndMs)
    }

    @Test fun ramAlwaysPrecedesDisk() {
        assertEquals(Triple(.5f, .6f, .6f), SeekBarBufferLogic.computeBarFractions(50, 100, 60, 20, true))
        assertEquals(Triple(0f, 0f, 0f), SeekBarBufferLogic.computeBarFractions(50, 0, 60, 70, true))
    }

    @Test fun mpvKeepsDistinctSeekableRanges() {
        val ranges = DiskPrefetchLogic.parseMpvSeekableRanges(
            """[{"start":0,"end":10},{"start":11,"end":20}]""", 100_000
        )
        assertEquals(listOf(0f to .1f, .11f to .2f), ranges)
    }

    @Test fun detailRevealNeverFlashesBackwards() {
        val alpha = (0..1000).map { HeroTransitionMath.detailHeroAlpha(it / 1000f) }
        assertTrue(alpha.zipWithNext().all { (a, b) -> a <= b })
        assertEquals(0f, alpha.first(), 0f)
        assertEquals(1f, alpha.last(), 0f)
    }

    @Test fun dolbyTargetsMatchShaderModes() {
        for (avg in listOf(-1f, 10f, 40f, 100f)) {
            assertEquals(203f, DvToneMapLogic.targetNits(ExoDvToneMapMode.BT2446A, avg, 1000f), 0f)
            assertTrue(DvToneMapLogic.targetNits(ExoDvToneMapMode.BT2390_ADAPTIVE, avg, 1000f) in 115f..175f)
        }
    }

    @Test fun posterQualityUpgradesLegacyEmbyPrimaryAndPreservesLogoAndFeiniu() {
        val oldPrimary = "https://emby.example/Items/abc/Images/Primary?maxWidth=360&quality=82&format=webp&tag=t1&api_key=k"
        val upgraded = PosterQualityLogic.resolveHeroPrimaryUrl("", oldPrimary)
        assertTrue(upgraded.contains("maxWidth=1200"))
        assertTrue(upgraded.contains("quality=92"))
        assertTrue(!upgraded.contains("format=webp"))
        assertTrue(upgraded.contains("tag=t1"))
        assertTrue(upgraded.contains("api_key=k"))

        val logo = "https://emby.example/Items/abc/Images/Logo?maxWidth=720&quality=88&format=webp&tag=l1"
        val logoAfter = PosterQualityLogic.upgradeEmbyImageUrl(logo, 720, 90)
        assertTrue(logoAfter.contains("format=webp"))
        assertTrue(logoAfter.contains("quality=90"))

        val feiniu = "https://fn.example/v/api/v1/sys/img/poster.jpg"
        assertEquals(feiniu, PosterQualityLogic.resolveHeroPrimaryUrl("", feiniu))
    }

    @Test fun calendarExcludesMoviesAndOldUnsubscribedShowsAndSortsByAirDate() {
        val candidates = listOf(
            CalendarFilterLogic.CalendarShowCandidate("old_movie", "Movie", false, false, false, true, null, null),
            CalendarFilterLogic.CalendarShowCandidate("old_series", "Series", false, false, false, true, null, null),
            CalendarFilterLogic.CalendarShowCandidate("ended_sub", "Series", true, true, false, true, "2026-12-31", null),
            CalendarFilterLogic.CalendarShowCandidate("continuing_idle", "Series", false, false, true, true, null, null),
            CalendarFilterLogic.CalendarShowCandidate("sub_idle", "Series", false, true, false, false, null, null),
            CalendarFilterLogic.CalendarShowCandidate("past_older", "Series", false, false, true, true, null, "2026-12-20"),
            CalendarFilterLogic.CalendarShowCandidate("past_newer", "Series", false, false, true, true, null, "2026-12-28"),
            CalendarFilterLogic.CalendarShowCandidate("upcoming_later", "Series", false, false, true, true, "2027-01-05", null),
            CalendarFilterLogic.CalendarShowCandidate("upcoming_soon", "Series", false, false, true, true, "2027-01-01", null)
        )
        assertEquals(
            listOf("upcoming_soon", "upcoming_later", "past_newer", "past_older", "sub_idle", "continuing_idle"),
            CalendarFilterLogic.selectAndSortShowIds(candidates, filterMode = 0)
        )
        assertEquals(
            listOf("sub_idle"),
            CalendarFilterLogic.selectAndSortShowIds(candidates, filterMode = 1)
        )
        assertEquals(
            listOf("upcoming_soon", "upcoming_later", "past_newer", "past_older", "continuing_idle"),
            CalendarFilterLogic.selectAndSortShowIds(candidates, filterMode = 2)
        )
    }

    @Test fun heroBatchRefreshRespectsTenMinuteIntervalInteractionAndUnseenPriority() {
        val interval = HeroBatchRefreshLogic.DEFAULT_AUTO_REFRESH_INTERVAL_MS
        assertEquals(10L * 60L * 1000L, interval)
        val t0 = 5_000L
        assertEquals(
            false,
            HeroBatchRefreshLogic.shouldAutoRefresh(
                lastRefreshElapsedMs = t0,
                nowElapsedMs = t0 + interval - 1_000L,
                isHeroVisible = true,
                isUserInteracting = false,
                hasActiveServer = true
            )
        )
        assertEquals(
            true,
            HeroBatchRefreshLogic.shouldAutoRefresh(
                lastRefreshElapsedMs = t0,
                nowElapsedMs = t0 + interval,
                isHeroVisible = true,
                isUserInteracting = false,
                hasActiveServer = true
            )
        )
        assertEquals(
            false,
            HeroBatchRefreshLogic.shouldAutoRefresh(
                lastRefreshElapsedMs = t0,
                nowElapsedMs = t0 + interval,
                isHeroVisible = true,
                isUserInteracting = true,
                hasActiveServer = true
            )
        )
        assertEquals(
            false,
            HeroBatchRefreshLogic.shouldAutoRefresh(
                lastRefreshElapsedMs = t0,
                nowElapsedMs = t0 + interval,
                isHeroVisible = false,
                isUserInteracting = false,
                hasActiveServer = true
            )
        )
        assertEquals(
            false,
            HeroBatchRefreshLogic.shouldAutoRefresh(
                lastRefreshElapsedMs = 0L,
                nowElapsedMs = t0 + interval,
                isHeroVisible = true,
                isUserInteracting = false,
                hasActiveServer = true
            )
        )
        assertEquals(1_000L, HeroBatchRefreshLogic.remainingDelayMs(t0, t0 + interval - 1_000L))
        assertEquals(0L, HeroBatchRefreshLogic.remainingDelayMs(t0, t0 + interval + 5_000L))

        val picked = HeroBatchRefreshLogic.selectNextBatch(
            candidates = listOf("a", "b", "c", "d", "a"),
            idOf = { it },
            excludeIds = setOf("a", "b"),
            targetSize = 3
        )
        assertEquals(listOf("c", "d", "a"), picked)
    }

    @Test fun doubanPublicParserRanksCandidatesAndExtractsAbstractRate() {
        assertEquals(
            7.7,
            DoubanPublicLogic.parseSubjectAbstractRate("""{"r":0,"subject":{"id":"3001114","rate":"7.7"}}""") ?: -1.0,
            0.001
        )
        assertEquals(null, DoubanPublicLogic.parseSubjectAbstractRate("""{"r":0,"subject":{"rate":""}}"""))
        assertEquals(null, DoubanPublicLogic.parseSubjectAbstractRate("not json"))

        val imdbCandidates = listOf(
            DoubanPublicLogic.DoubanSearchCandidate("999", "沙丘", 2021, "book", "图书", 9.0),
            DoubanPublicLogic.DoubanSearchCandidate("3001114", "沙丘", 2021, "movie", "电影", 7.7)
        )
        assertEquals(
            "3001114",
            DoubanPublicLogic.selectBestCandidate(imdbCandidates, "tt1160419", 2021, preferTv = false)?.id
        )

        val titleCandidates = listOf(
            DoubanPublicLogic.DoubanSearchCandidate("101", "庆余年", 2019, "movie", "电影", 6.5),
            DoubanPublicLogic.DoubanSearchCandidate("102", "庆余年", 2019, "movie", "电视剧", 7.9),
            DoubanPublicLogic.DoubanSearchCandidate("103", "庆余年", 2024, "movie", "电视剧", 7.3),
            DoubanPublicLogic.DoubanSearchCandidate("104", "庆余年", 2019, "book", "图书", 8.8)
        )
        assertEquals(
            "102",
            DoubanPublicLogic.selectBestCandidate(titleCandidates, "庆余年", 2019, preferTv = true)?.id
        )
    }

    @Test fun heroTransitionZoomAndVerticalShiftAreSmoothAndReversible() {
        val zoom0 = HeroTransitionMath.posterZoomScale(0f)
        val zoomMid = HeroTransitionMath.posterZoomScale(0.5f)
        val zoom1 = HeroTransitionMath.posterZoomScale(1f)
        assertEquals(1.0f, zoom0, 0.0001f)
        assertTrue(zoomMid > zoom0 && zoom1 > zoomMid)
        assertEquals(HeroTransitionMath.SETTLED_POSTER_ZOOM, zoom1, 0.0001f)
        assertEquals(1.0f, HeroTransitionMath.posterZoomScale(-0.5f), 0.0001f)
        assertEquals(HeroTransitionMath.SETTLED_POSTER_ZOOM, HeroTransitionMath.posterZoomScale(1.5f), 0.0001f)

        assertEquals(0f, HeroTransitionMath.posterVerticalShiftFraction(0f, heroTopAligned = true), 0.0001f)
        assertEquals(HeroTransitionMath.SETTLED_PORTRAIT_SHIFT_FRACTION, HeroTransitionMath.posterVerticalShiftFraction(1f, heroTopAligned = true), 0.0001f)
        assertEquals(HeroTransitionMath.SETTLED_WIDE_SHIFT_FRACTION, HeroTransitionMath.posterVerticalShiftFraction(1f, heroTopAligned = false), 0.0001f)
        assertEquals(0f, HeroTransitionMath.posterVerticalShiftFraction(-0.5f, heroTopAligned = true), 0.0001f)
        assertEquals(HeroTransitionMath.SETTLED_WIDE_SHIFT_FRACTION, HeroTransitionMath.posterVerticalShiftFraction(1.5f, heroTopAligned = false), 0.0001f)

        // Zero dead gap between homeCover finishing and detailHeroAlpha beginning
        assertEquals(1.0f, HeroTransitionMath.homeCover(0.22f), 0.0001f)
        assertEquals(0.0f, HeroTransitionMath.detailHeroAlpha(0.22f), 0.0001f)
        assertEquals(0.5f, HeroTransitionMath.detailHeroAlpha(0.34f), 0.0001f)
        assertEquals(1.0f, HeroTransitionMath.detailHeroAlpha(0.46f), 0.0001f)

        // Flight finishes at 0.70f; detail captions hand off immediately at flight end.
        assertEquals(1.0f, HeroTransitionMath.flightFraction(0.70f), 0.0001f)
        assertEquals(0.0f, HeroTransitionMath.captionArrival(0.699f), 0.0001f)
        assertEquals(1.0f, HeroTransitionMath.captionArrival(0.70f), 0.0001f)
        assertEquals(1.0f, HeroTransitionMath.captionReveal(0.70f), 0.0001f)
    }

    @Test fun heroCaptionArrivalStaysHiddenDuringFlightAndSwitchesOnLanding() {
        for (step in 0..699) {
            val hp = step / 1000f
            assertEquals(0f, HeroTransitionMath.captionArrival(hp), 0.0001f)
        }
        assertEquals(1f, HeroTransitionMath.captionArrival(0.70f), 0.0001f)
    }

    @Test fun heroCloseCurvesFadeSmoothlyWithoutHomeBodyOverlap() {
        val steps = (0..100).map { it / 100f }
        val detailClose = steps.map(HeroTransitionMath::detailCloseAlpha)
        val homeClose = steps.map(HeroTransitionMath::homeCloseCover)
        assertEquals(0f, detailClose.first(), 0.0001f)
        assertEquals(1f, detailClose.last(), 0.0001f)
        assertEquals(0f, homeClose.first(), 0.0001f)
        assertEquals(1f, homeClose.last(), 0.0001f)
        assertTrue(detailClose.zipWithNext().all { (a, b) -> b >= a })
        assertTrue(homeClose.zipWithNext().all { (a, b) -> b >= a })
        for (i in steps.indices) {
            if (detailClose[i] > 0f) {
                assertEquals(1f, homeClose[i], 0.0001f)
            }
        }
    }

    @Test fun diskPrefetchWaitsForFirstFrameAndBufferWhenPlaying() {
        assertTrue(!DiskPrefetchLogic.shouldStartBackgroundPrefetch(false, false, false, 0L))
        assertTrue(!DiskPrefetchLogic.shouldStartBackgroundPrefetch(true, false, true, 10_000L))
        assertTrue(!DiskPrefetchLogic.shouldStartBackgroundPrefetch(false, true, false, 10_000L))
        assertTrue(!DiskPrefetchLogic.shouldStartBackgroundPrefetch(true, true, false, 3_999L))
        assertTrue(DiskPrefetchLogic.shouldStartBackgroundPrefetch(true, true, false, 4_000L))
        assertTrue(DiskPrefetchLogic.shouldStartBackgroundPrefetch(false, true, true, 0L))
    }

    @Test fun heroPrefetchOrdersNearestNeighborsFirst() {
        assertEquals(emptyList<Int>(), HeroPrefetchLogic.orderedPrefetchIndices(0, 0))
        assertEquals(emptyList<Int>(), HeroPrefetchLogic.orderedPrefetchIndices(0, 1))
        assertEquals(listOf(1, 4, 2, 3), HeroPrefetchLogic.orderedPrefetchIndices(0, 5, maxPrefetch = 12))
        assertEquals(listOf(3, 1, 4, 0), HeroPrefetchLogic.orderedPrefetchIndices(2, 5, maxPrefetch = 12))
        assertEquals(listOf(1, 5, 2), HeroPrefetchLogic.orderedPrefetchIndices(0, 6, maxPrefetch = 3))
    }

    @Test fun imageIntegrityRejectsTruncatedJpegPngAndWebp() {
        val completeJpeg = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0x01, 0x02, 0xFF.toByte(), 0xD9.toByte())
        val truncatedJpeg = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0x01, 0x02, 0x03, 0x04)
        assertTrue(ImageIntegrityLogic.isCompleteImageBytes(completeJpeg, "image/jpeg", 6L))
        assertTrue(!ImageIntegrityLogic.isCompleteImageBytes(truncatedJpeg, "image/jpeg", -1L))
        assertTrue(!ImageIntegrityLogic.isCompleteImageBytes(completeJpeg, "image/jpeg", 10L))

        val completePng = byteArrayOf(
            0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A,
            0x00, 0x00, 0x00, 0x00,
            0x49, 0x45, 0x4E, 0x44, 0xAE.toByte(), 0x42, 0x60, 0x82.toByte()
        )
        val truncatedPng = completePng.copyOfRange(0, 12)
        assertTrue(ImageIntegrityLogic.isCompleteImageBytes(completePng, "image/png", completePng.size.toLong()))
        assertTrue(!ImageIntegrityLogic.isCompleteImageBytes(truncatedPng, "image/png", -1L))

        val completeWebp = byteArrayOf(
            'R'.code.toByte(), 'I'.code.toByte(), 'F'.code.toByte(), 'F'.code.toByte(),
            0x0C, 0x00, 0x00, 0x00,
            'W'.code.toByte(), 'E'.code.toByte(), 'B'.code.toByte(), 'P'.code.toByte(),
            0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00
        )
        val truncatedWebp = completeWebp.copyOfRange(0, 14)
        assertTrue(ImageIntegrityLogic.isCompleteImageBytes(completeWebp, "image/webp", -1L))
        assertTrue(!ImageIntegrityLogic.isCompleteImageBytes(truncatedWebp, "image/webp", -1L))
        assertTrue(!ImageIntegrityLogic.isCompleteImageBytes(byteArrayOf(), "image/jpeg", -1L))
    }

    @Test fun serverPingSummaryCountsOnlyReachableServers() {
        val pings = listOf(48L, 120L, ServerPingSummaryLogic.PING_UNTESTED, ServerPingSummaryLogic.PING_UNREACHABLE)
        assertEquals(2 to 4, ServerPingSummaryLogic.summarize(pings))
        assertEquals(0 to 0, ServerPingSummaryLogic.summarize(emptyList()))
        assertTrue(ServerPingSummaryLogic.isReachable(0L))
        assertTrue(!ServerPingSummaryLogic.isReachable(-1L))
        assertTrue(!ServerPingSummaryLogic.isReachable(-2L))
    }
}
