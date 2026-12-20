package com.opensab.app.ui.rides

import org.junit.Assert.assertEquals
import org.junit.Test

class PostcardPhotoTest {

    @Test
    fun aLargePhotoIsScaledSoItsLongSideIsTheLimitKeepingItsShape() {
        assertEquals(PostcardPhoto.Size(1440, 1080), PostcardPhoto.scaled(4000, 3000, maxSide = 1440))
        assertEquals(PostcardPhoto.Size(1080, 1440), PostcardPhoto.scaled(3000, 4000, maxSide = 1440))
    }

    @Test
    fun aSmallPhotoKeepsItsSize() {
        assertEquals(PostcardPhoto.Size(800, 600), PostcardPhoto.scaled(800, 600, maxSide = 1440))
    }

    @Test
    fun theSampleSizeIsThePowerOfTwoThatBringsTheLongSideUnderTheLimit() {
        assertEquals(1, PostcardPhoto.sampleSize(1440, 900, maxSide = 1440))
        assertEquals(4, PostcardPhoto.sampleSize(4032, 3024, maxSide = 1440))
        assertEquals(1, PostcardPhoto.sampleSize(-1, -1, maxSide = 1440))
    }
}
