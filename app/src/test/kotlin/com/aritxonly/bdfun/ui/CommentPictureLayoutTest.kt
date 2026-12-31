package com.aritxonly.bdfun.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class CommentPictureLayoutTest {
    @Test
    fun usesTwoColumnsUpToFourPictures() {
        assertEquals(1, commentPictureColumns(1))
        assertEquals(2, commentPictureColumns(2))
        assertEquals(2, commentPictureColumns(3))
        assertEquals(2, commentPictureColumns(4))
    }

    @Test
    fun usesThreeColumnsForFiveOrMorePictures() {
        assertEquals(3, commentPictureColumns(5))
        assertEquals(3, commentPictureColumns(6))
        assertEquals(3, commentPictureColumns(7))
        assertEquals(3, commentPictureColumns(8))
        assertEquals(3, commentPictureColumns(9))
    }

    @Test
    fun fourAndNinePicturesFormSquareGrids() {
        val four = (4 + commentPictureColumns(4) - 1) / commentPictureColumns(4)
        assertEquals(2, four)
        val nine = (9 + commentPictureColumns(9) - 1) / commentPictureColumns(9)
        assertEquals(3, nine)
    }
}
