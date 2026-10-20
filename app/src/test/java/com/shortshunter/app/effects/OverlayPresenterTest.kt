package com.shortshunter.app.effects

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Pure parts of the overlay v2: siren progress total (AC3) and card window placement (04 §6). */
class OverlayPresenterTest {

    // ---- SirenProgress ----

    @Test
    fun firstSirenUpdate_setsTotal_nothingWalked() {
        val p = SirenProgress()
        assertEquals(0, p.update(100))
        assertEquals(100, p.total)
    }

    @Test
    fun sirenToSirenUpdates_keepTotal_countWalked() {
        val p = SirenProgress()
        p.update(100)
        assertEquals(1, p.update(99))
        assertEquals(40, p.update(60))
        assertEquals(40, p.update(60)) // repeated show with the same count
        assertEquals(100, p.update(0))
        assertEquals(100, p.total)
    }

    @Test
    fun reset_thenNewSiren_startsNewTotal() {
        val p = SirenProgress()
        p.update(100)
        p.update(30)
        p.reset() // overlay left the siren (other model or hide)
        assertEquals(0, p.total)
        assertEquals(0, p.update(50))
        assertEquals(50, p.total)
        assertEquals(10, p.update(40))
    }

    @Test
    fun higherRemainingWithoutReset_isTreatedAsNewSiren() {
        val p = SirenProgress()
        p.update(100)
        p.update(20)
        assertEquals(0, p.update(80)) // steps never go up within one siren
        assertEquals(80, p.total)
        assertEquals(5, p.update(75))
    }

    @Test
    fun negativeRemaining_isClampedToZero() {
        val p = SirenProgress()
        p.update(10)
        assertEquals(10, p.update(-3))
    }

    // ---- cardPlacement ----

    @Test
    fun portrait_margins12_topIsInsetPlusGap() {
        // 1080 px wide, density 2.75: 12 dp = 33 px, 8 dp = 22 px, status bar 110 px.
        assertEquals(CardPlacement(width = 1014, x = 0, y = 132), cardPlacement(1080, 0, 0, 110, 33, 22))
    }

    @Test
    fun landscapeWithSideNavBar_staysInUsableWidthAndShiftsCenter() {
        // 2400 wide, nav bar 132 px on the right, cutout 0.
        val p = cardPlacement(2400, 0, 132, 60, 33, 22)
        assertEquals(2400 - 132 - 66, p.width)
        assertEquals(-66, p.x) // center moves left by half the right inset
        assertEquals(82, p.y)
    }

    // ---- needsReplacement (geometry change while attached) ----

    @Test
    fun replacement_onlyWhenAttachedAndPlacementChanged() {
        val portrait = cardPlacement(1080, 0, 0, 110, 33, 22)
        val landscape = cardPlacement(2400, 0, 132, 60, 33, 22)
        assertFalse(needsReplacement(null, portrait)) // not attached: show() attaches with the target itself
        assertFalse(needsReplacement(portrait, portrait.copy())) // unchanged: no needless relayout
        assertTrue(needsReplacement(portrait, landscape)) // rotation
        assertTrue(needsReplacement(portrait, portrait.copy(y = portrait.y + 10))) // status-bar inset changed
    }

    @Test
    fun degenerateWidth_fallsBackToUsableWidth() {
        assertEquals(50, cardPlacement(50, 0, 0, 0, 33, 22).width)
        assertEquals(1, cardPlacement(0, 0, 0, 0, 33, 22).width)
    }
}
