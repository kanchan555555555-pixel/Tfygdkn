package com.example

import com.example.media.VideoMetadataHelper
import com.example.model.ResolutionTarget
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoMetadataHelperTest {

    @Test
    fun landscape_720p_upscales_to_exact_4k_uhd() {
        val (w, h) = VideoMetadataHelper.computeTargetDimensions(
            sourceWidth = 1280,
            sourceHeight = 720,
            target = ResolutionTarget.UHD_4K
        )
        assertEquals(3840, w)
        assertEquals(2160, h)
    }

    @Test
    fun portrait_1080p_upscales_to_exact_portrait_4k() {
        val (w, h) = VideoMetadataHelper.computeTargetDimensions(
            sourceWidth = 1080,
            sourceHeight = 1920,
            target = ResolutionTarget.UHD_4K
        )
        assertEquals(2160, w)
        assertEquals(3840, h)
    }

    @Test
    fun odd_aspect_dimensions_always_align_to_even_encoder_bounds() {
        val (w, h) = VideoMetadataHelper.computeTargetDimensions(
            sourceWidth = 853,
            sourceHeight = 480,
            target = ResolutionTarget.UHD_4K
        )
        assertTrue(w % 2 == 0)
        assertTrue(h % 2 == 0)
        assertEquals(2160, h)
    }

    @Test
    fun file_size_and_duration_formatting_are_readable() {
        assertEquals("01:05", VideoMetadataHelper.formatDuration(65_000L))
        assertEquals("12.0 MB", VideoMetadataHelper.formatFileSize(12L * 1024L * 1024L))
        assertEquals("45.0 Mbps", VideoMetadataHelper.formatBitrate(45_000_000))
    }
}
