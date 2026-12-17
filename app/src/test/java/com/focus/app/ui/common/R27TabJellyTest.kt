package com.focus.app.ui.common

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** R27 底栏选中片水滴/水光动效纯函数锁定。 */
class R27TabJellyTest {

    @Test fun rest_state_is_identity() {
        assertEquals(1f, TabJelly.scaleX(0f), 0.001f)
        assertEquals(1f, TabJelly.scaleX(1f), 0.001f)
        assertEquals(1f, TabJelly.scaleY(0f), 0.001f)
        assertEquals(1f, TabJelly.scaleY(1f), 0.001f)
        assertEquals(0f, TabJelly.pulseAlpha(0f), 0.001f)
    }

    @Test fun mid_flight_stretches_x_and_squashes_y() {
        val peak = TabJelly.scaleX(0.5f)
        assertTrue("stretch peak=$peak", peak >= 1.10f && peak <= 1.16f)
        val sy = TabJelly.scaleY(0.5f)
        assertTrue("squash=$sy", sy < 1f && sy >= 0.92f)
    }

    @Test fun rebound_dips_before_landing() {
        val dip = TabJelly.scaleX(0.93f)
        assertTrue("rebound dip=$dip", dip < 1f)
    }

    @Test fun pulse_peaks_at_switch_and_decays_in_300_to_400ms() {
        assertTrue(TabJelly.PULSE_MS in 300..400)
        assertEquals(TabJelly.PULSE_PEAK_ALPHA, TabJelly.pulseAlpha(1f), 0.001f)
        assertTrue(TabJelly.pulseAlpha(1f) > 0.5f)
        assertTrue(TabJelly.pulseAlpha(0.5f) < TabJelly.pulseAlpha(1f))
        assertEquals(0f, TabJelly.pulseAlpha(0f), 0.001f)
    }

    @Test fun indicator_rest_is_gray_translucent_and_base_is_milky_white() {
        val a = ((TabJelly.INDICATOR_REST_ARGB ushr 24) and 0xFF).toInt()
        val r = ((TabJelly.INDICATOR_REST_ARGB ushr 16) and 0xFF).toInt()
        val g = ((TabJelly.INDICATOR_REST_ARGB ushr 8) and 0xFF).toInt()
        val b = (TabJelly.INDICATOR_REST_ARGB and 0xFF).toInt()
        assertTrue("alpha semi-transparent: $a", a in 0xB0..0xE8)
        assertTrue("grayish rest: $r/$g/$b", r <= g && g <= b && r >= 0xDC)
        val ba = ((TabJelly.MILK_BASE_ARGB ushr 24) and 0xFF).toInt()
        assertTrue("milk base high-opacity white: $ba", ba >= 0xE6)
        assertTrue(TabJelly.MILK_BASE_ARGB and 0xFFFFFF == 0xFFFFFFL)
    }
}
