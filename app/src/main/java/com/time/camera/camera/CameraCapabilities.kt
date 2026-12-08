package com.time.camera.camera

import android.util.Range
import android.util.Rational

/**
 * Merepresentasikan kemampuan hardware nyata dari lensa kamera yang sedang aktif.
 * Tidak ada nilai palsu: semua batas diambil langsung dari CameraInfo perangkat.
 */
data class CameraCapabilities(
    val hasBackCamera: Boolean = false,
    val hasFrontCamera: Boolean = false,
    val hasFlashUnit: Boolean = false,
    val minZoomRatio: Float = 1.0f,
    val maxZoomRatio: Float = 1.0f,
    val zoomPresets: List<Float> = listOf(1.0f),
    val isExposureSupported: Boolean = false,
    val exposureRange: Range<Int> = Range(0, 0),
    val exposureStep: Rational = Rational.ZERO,
    val sensorRotationDegrees: Int = 0
) {
    val canSwitchCamera: Boolean
        get() = hasBackCamera && hasFrontCamera

    fun exposureIndexToEv(index: Int): Float {
        if (!isExposureSupported || exposureStep == Rational.ZERO) return 0f
        return index * exposureStep.toFloat()
    }
}
