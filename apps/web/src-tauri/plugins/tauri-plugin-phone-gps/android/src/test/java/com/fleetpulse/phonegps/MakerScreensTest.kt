package com.fleetpulse.phonegps

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MakerScreensTest {
    @Test
    fun `finds the screen of the maker with any letter case`() {
        assertEquals("miui.intent.action.OP_AUTO_START", makerScreens("Xiaomi").single().action)
        assertEquals("com.samsung.android.lool", makerScreens("samsung").single().app)
        assertEquals(makerScreens("OPPO"), makerScreens("realme"))
    }

    @Test
    fun `each screen has one way to open it`() {
        val makers = listOf("xiaomi", "samsung", "huawei", "honor", "oppo", "realme", "oneplus", "vivo", "tecno", "infinix", "itel")
        for (maker in makers) {
            val screens = makerScreens(maker)
            assertTrue(maker, screens.isNotEmpty())
            assertTrue(maker, screens.all { (it.activity == null) != (it.action == null) })
        }
    }

    @Test
    fun `a phone with the rules of Android needs no other screen`() {
        assertTrue(makerScreens("Google").isEmpty())
        assertTrue(makerScreens("motorola").isEmpty())
    }
}
