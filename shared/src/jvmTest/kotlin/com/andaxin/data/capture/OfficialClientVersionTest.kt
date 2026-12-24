package com.andaxin.data.capture

import kotlin.test.Test
import kotlin.test.assertEquals

class OfficialClientVersionTest {
    @Test
    fun uploadedVersionMatchesCurrentOfficialApp() {
        assertEquals("2.0.6", OfficialClientVersion.NAME)
        assertEquals("80", OfficialClientVersion.CODE)
    }
}

