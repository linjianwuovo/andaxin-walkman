package com.andaxin.core.net

import org.junit.Assert.*
import org.junit.Test

class ImageDecodePolicyTest {
    @Test fun largeCoverRetainsEnoughPixelsForCrop() {
        assertEquals(32, imageDecodeSampleSize(4032, 3024, 112, 80))
        assertEquals(16, imageDecodeSampleSize(2048, 2048, 112, 112))
    }
    @Test fun portraitAndPanoramicSourcesKeepBothDimensionsCovered() {
        assertEquals(2, imageDecodeSampleSize(4000, 200, 112, 80))
        assertEquals(2, imageDecodeSampleSize(300, 4000, 112, 112))
        assertEquals(1, imageDecodeSampleSize(225, 159, 112, 80))
    }
    @Test fun smallOrInvalidImagesRemainUnsampled() {
        assertEquals(1, imageDecodeSampleSize(40, 40, 112, 80))
        assertEquals(1, imageDecodeSampleSize(-1, -1, 112, 80))
        assertEquals(1, imageDecodeSampleSize(4000, 3000, 0, 80))
    }
    @Test fun densitySizedRequestsAndFullImagesHaveSeparateCacheEntries() {
        val url = "fixture://same-cover"
        assertNotEquals(ImageDecodeKey(url), ImageDecodeKey(url, 112, 80))
        assertNotEquals(ImageDecodeKey(url, 112, 80), ImageDecodeKey(url, 168, 120))
        assertNotEquals(ImageDecodeKey(url, 112, 80), ImageDecodeKey(url, 112, 112))
        assertEquals(ImageDecodeKey(url, 112, 80), ImageDecodeKey(url, 112, 80))
    }
    @Test fun samplesAreMaximalAndNeverUndersizeTheRequestedSlot() {
        for (width in listOf(1, 113, 225, 2048, 4032, Int.MAX_VALUE)) {
            for (height in listOf(1, 159, 3000, Int.MAX_VALUE)) {
                for (target in listOf(1, 80, 112, 168)) {
                    val sample = imageDecodeSampleSize(width, height, target, target)
                    assertTrue(sample > 0 && (sample and (sample - 1)) == 0)
                    if (width >= target && height >= target) {
                        assertTrue(width / sample >= target && height / sample >= target)
                        if (sample <= Int.MAX_VALUE / 2) assertTrue(width / (sample * 2) < target || height / (sample * 2) < target)
                    } else assertEquals(1, sample)
                }
            }
        }
    }
}
