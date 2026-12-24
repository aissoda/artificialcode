package com.waktu.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NavigationTest {
    @Test fun plannerLaunchKeepsDateAndEntryIdUntilConsumed() {
        val launched = Navigation().launchPlanner("2026-12-24", "entry-2")

        assertEquals("2026-12-24", launched.plannerDate)
        assertEquals("entry-2", launched.plannerEntryId)
        assertEquals(
            Navigation(HomeRoute),
            launched.consumePlannerLaunch(),
        )
    }

    @Test fun quranLaunchCanBeConsumedAndRepeatedTargetsRemainDistinct() {
        val first = Navigation().launchQuran(18)
        val consumed = first.consumeQuranLaunch()

        assertEquals(18, first.quranChapter)
        assertEquals(Navigation(QiraahRoute), consumed)
        assertEquals(19, consumed.launchQuran(19).quranChapter)
    }

    @Test fun searchReturnContextIsRestoredOnceAndDockClearsIt() {
        val searching = Navigation(QiraahRoute)
            .rememberSearchReturn("kahf", QiraahRoute)

        assertEquals("kahf", searching.searchReturnQuery)
        assertEquals(QiraahRoute, searching.searchReturnRoute)
        assertEquals(
            Navigation(QiraahRoute),
            searching.consumeSearchReturn(),
        )
        assertEquals(
            Navigation(QiraahRoute),
            searching.clearTransientContext(),
        )
    }

    @Test fun searchReturnBackWorksFromSalahAndNavigationRoundTripsContext() {
        val original = Navigation(SalahRoute, qibla = true)
            .rememberSearchReturn("kahf & review", QiraahRoute)
        val restored = Navigation.restore(original.keys())

        assertEquals(original, restored)
        assertEquals(QiraahRoute, restored.back()?.route)
        assertNull(restored.back()?.searchReturnQuery)
    }

    @Test fun pendingLaunchesSurviveRecreationWithoutChangingLegacyKeys() {
        val original = Navigation()
            .launchPlanner("2026-12-24", "entry/2")

        val restored = Navigation.restore(original.keys())

        assertEquals(original, restored)
        val quran = Navigation().launchQuran(18)
        assertEquals(quran, Navigation.restore(quran.keys()))
    }

    @Test fun legacyPrayerTabsRestoreAsOneDestination() {
        assertEquals(Navigation(), Navigation.restore(listOf("adzan")))
        assertEquals(Navigation(), Navigation.restore(listOf("unknown")))
        val compass = Navigation.restore(listOf("adzan", "qibla"))
        assertEquals(Navigation(SalahRoute, qibla = true), compass)
        assertNull(compass.back())
        assertEquals(Navigation(), Navigation.restore(listOf("qibla", "adzan")))
    }

    @Test fun repeatedSelectionAndBackKeepCompassAcrossRecreation() {
        val compass = Navigation(SalahRoute, qibla = true)
        val away = compass.copy(route = HomeRoute).copy(route = SettingsRoute)
        val restored = Navigation.restore(away.keys())
        assertEquals(SettingsRoute, restored.route)
        assertEquals(compass, restored.back())
        assertEquals(compass, restored.copy(route = SalahRoute).copy(route = SalahRoute))
    }
}
