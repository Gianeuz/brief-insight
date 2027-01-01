// Modified by Gianeuz for Brief Insight (2026). See NOTICE.
package com.kakao.taxi

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.IntSize
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PhotoRenderingTest {
    @Test fun cropResolvesTheVisibleWidthOfPortraitSources() {
        val camera = IntSize(3000, 4000)
        assertEquals(IntSize(1440, 1920), PhotoUse.News.decodeSize(camera, IntSize(1440, 660)))
        assertEquals(IntSize(832, 1109), PhotoUse.Medallion.decodeSize(camera, IntSize(832, 760)))
    }

    @Test fun viewerFitsTheOriginalWithoutUpsampling() {
        val screen = IntSize(1440, 3200)
        val camera = IntSize(4000, 3000)
        assertEquals(IntSize(1440, 1080), PhotoUse.Viewer.decodeSize(camera, screen))
        val small = IntSize(320, 240)
        for (use in PhotoUse.entries) assertEquals(small, use.decodeSize(small, screen))
    }

    @Test fun previewFitsTallPhotosAndDoesNotMagnifySmallOnes() {
        val viewport = Size(960f, 1560f)
        val scale = PhotoUse.Viewer.contentScale
        assertEquals(1f, scale.computeScaleFactor(Size(320f, 240f), viewport).scaleX, 0f)
        val portrait = scale.computeScaleFactor(Size(1080f, 2340f), viewport)
        assertEquals(1560f, portrait.scaleY * 2340f, 0.01f)
        assertEquals(portrait.scaleX, portrait.scaleY, 0f)
    }

    @Test fun veryLargeSourcesStayBounded() {
        val screen = IntSize(10000, 10000)
        val square = PhotoUse.News.decodeSize(screen, screen)
        assertEquals(IntSize(2048, 2048), square)
        val panorama = PhotoUse.Medallion.decodeSize(IntSize(90000, 1), screen)
        assertEquals(IntSize(4096, 1), panorama)
        assertTrue(PhotoUse.Viewer.decodeSize(screen, screen).width > square.width)
    }
}
