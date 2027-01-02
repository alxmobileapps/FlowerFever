package com.alxmobileapps.flowerfever.ui

import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** A long list inside a popup card (Friends) moves with the finger, and stays where it was when the card is laid out again. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class OverlayListTest {
    @Test fun friendsListScrolls() {
        val ov = Overlay(); lateinit var list: Box; var tapped = -1
        ov.show(Box { maxW = 360f; p(16f)
            box { height = 200f }
            list = box { maxH = 200f; for (i in 0 until 20) box { height = 60f; self = "stretch"; onTap = { tapped = i } } }
            box { height = 60f } }, 0L)
        val x = list.frame.centerX(); val y = list.frame.centerY()
        ov.down(x, y); ov.drag(-300f); assertEquals(300f, list.scrollY, 1f)
        ov.place(); assertEquals(300f, list.scrollY, 1f)
        ov.tap(x, list.frame.top + 5f); assertEquals(5, tapped)
        ov.drag(-5000f); assertEquals(20 * 60f - 200f, list.scrollY, 1f)
        ov.down(x, list.frame.top - 50f); ov.drag(300f); assertEquals(1000f, list.scrollY, 1f)   // a swipe outside the list leaves it alone
    }
}
