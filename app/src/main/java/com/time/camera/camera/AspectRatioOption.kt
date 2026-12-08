package com.time.camera.camera

import androidx.camera.core.AspectRatio
import androidx.camera.core.resolutionselector.AspectRatioStrategy

/**
 * Opsi rasio aspek pratinjau dan tangkapan yang didukung oleh Time Camera.
 */
enum class AspectRatioOption(
    val label: String,
    val cameraXRatio: Int
) {
    RATIO_4_3("4:3", AspectRatio.RATIO_4_3),
    RATIO_16_9("16:9", AspectRatio.RATIO_16_9);

    fun toAspectRatioStrategy(): AspectRatioStrategy =
        AspectRatioStrategy(cameraXRatio, AspectRatioStrategy.FALLBACK_RULE_AUTO)
}
