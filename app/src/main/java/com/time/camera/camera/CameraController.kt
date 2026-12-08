package com.time.camera.camera

import android.content.Context
import android.util.Log
import androidx.camera.core.Camera
import androidx.camera.core.CameraControl
import androidx.camera.core.CameraInfo
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.MeteringPoint
import androidx.camera.core.Preview
import androidx.camera.core.UseCase
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.Observer
import androidx.camera.core.ZoomState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.guava.await
import java.util.concurrent.TimeUnit

/**
 * Pengontrol utama CameraX untuk Time Camera.
 * Mengelola siklus hidup ProcessCameraProvider, binding UseCase, deteksi hardware,
 * zoom, kompensasi exposure, serta tap-to-focus & metering secara aman tanpa memory leak.
 */
class CameraController(context: Context) {

    private val appContext: Context = context.applicationContext

    private var cameraProvider: ProcessCameraProvider? = null
    private var activeCamera: Camera? = null
    private var previewUseCase: Preview? = null
    private var currentZoomObserver: Observer<ZoomState>? = null
    private var currentZoomCameraInfo: CameraInfo? = null

    private val _capabilities = MutableStateFlow(CameraCapabilities())
    val capabilities: StateFlow<CameraCapabilities> = _capabilities.asStateFlow()

    private val _currentZoomRatio = MutableStateFlow(1.0f)
    val currentZoomRatio: StateFlow<Float> = _currentZoomRatio.asStateFlow()

    private val _currentExposureIndex = MutableStateFlow(0)
    val currentExposureIndex: StateFlow<Int> = _currentExposureIndex.asStateFlow()

    private val _isPreviewReady = MutableStateFlow(false)
    val isPreviewReady: StateFlow<Boolean> = _isPreviewReady.asStateFlow()

    private val _cameraError = MutableStateFlow<String?>(null)
    val cameraError: StateFlow<String?> = _cameraError.asStateFlow()

    suspend fun bindPreview(
        lifecycleOwner: LifecycleOwner,
        previewView: PreviewView,
        lensFacing: Int,
        aspectRatio: AspectRatioOption,
        extraUseCases: List<UseCase> = emptyList()
    ): Result<Int> = runCatching {
        _cameraError.value = null
        val provider = cameraProvider ?: ProcessCameraProvider.getInstance(appContext).await().also {
            cameraProvider = it
        }

        val hasBack = provider.hasCameraSafe(CameraSelector.DEFAULT_BACK_CAMERA)
        val hasFront = provider.hasCameraSafe(CameraSelector.DEFAULT_FRONT_CAMERA)

        if (!hasBack && !hasFront) {
            throw IllegalStateException("Tidak ditemukan sensor kamera yang aktif pada perangkat ini.")
        }

        val resolvedLensFacing = when {
            lensFacing == CameraSelector.LENS_FACING_BACK && hasBack -> CameraSelector.LENS_FACING_BACK
            lensFacing == CameraSelector.LENS_FACING_FRONT && hasFront -> CameraSelector.LENS_FACING_FRONT
            hasBack -> CameraSelector.LENS_FACING_BACK
            else -> CameraSelector.LENS_FACING_FRONT
        }

        val selector = CameraSelector.Builder()
            .requireLensFacing(resolvedLensFacing)
            .build()

        val resolutionSelector = ResolutionSelector.Builder()
            .setAspectRatioStrategy(aspectRatio.toAspectRatioStrategy())
            .build()

        val preview = Preview.Builder()
            .setResolutionSelector(resolutionSelector)
            .build()
            .also { it.surfaceProvider = previewView.surfaceProvider }

        detachZoomObserver()
        provider.unbindAll()

        val allUseCases = buildList {
            add(preview)
            addAll(extraUseCases)
        }.toTypedArray()

        val camera = provider.bindToLifecycle(
            lifecycleOwner,
            selector,
            *allUseCases
        )

        previewUseCase = preview
        activeCamera = camera

        val discoveredCapabilities = inspectCapabilities(
            cameraInfo = camera.cameraInfo,
            hasBack = hasBack,
            hasFront = hasFront
        )
        _capabilities.value = discoveredCapabilities
        _currentExposureIndex.value = camera.cameraInfo.exposureState.exposureCompensationIndex
        attachZoomObserver(lifecycleOwner, camera.cameraInfo)
        _isPreviewReady.value = true

        resolvedLensFacing
    }.onFailure { throwable ->
        Log.e(TAG, "Gagal mengikat sesi CameraX", throwable)
        _isPreviewReady.value = false
        _cameraError.value = throwable.localizedMessage ?: "Gagal membuka kamera"
    }

    suspend fun setZoomRatio(requestedRatio: Float) {
        val control = activeCamera?.cameraControl ?: return
        val caps = _capabilities.value
        val clamped = requestedRatio.coerceIn(caps.minZoomRatio, caps.maxZoomRatio)
        runCatching {
            control.setZoomRatio(clamped).await()
        }.onFailure {
            Log.w(TAG, "Gagal mengubah zoom ratio ke $clamped", it)
        }
    }

    suspend fun setExposureCompensationIndex(requestedIndex: Int) {
        val control = activeCamera?.cameraControl ?: return
        val caps = _capabilities.value
        if (!caps.isExposureSupported) return

        val clamped = requestedIndex.coerceIn(caps.exposureRange.lower, caps.exposureRange.upper)
        runCatching {
            control.setExposureCompensationIndex(clamped).await()
            _currentExposureIndex.value = clamped
        }.onFailure {
            Log.w(TAG, "Gagal mengatur exposure index ke $clamped", it)
        }
    }

    suspend fun focusAndMeterAt(meteringPoint: MeteringPoint): Boolean {
        val control = activeCamera?.cameraControl ?: return false
        val action = FocusMeteringAction.Builder(
            meteringPoint,
            FocusMeteringAction.FLAG_AF or FocusMeteringAction.FLAG_AE
        )
            .setAutoCancelDuration(4, TimeUnit.SECONDS)
            .build()

        return runCatching {
            val result = control.startFocusAndMetering(action).await()
            result.isFocusSuccessful
        }.getOrElse {
            Log.w(TAG, "Focus & metering gagal dijalankan", it)
            false
        }
    }

    suspend fun setTorchEnabled(enabled: Boolean) {
        val control: CameraControl = activeCamera?.cameraControl ?: return
        if (!_capabilities.value.hasFlashUnit) return
        runCatching {
            control.enableTorch(enabled).await()
        }
    }

    fun unbind() {
        detachZoomObserver()
        cameraProvider?.unbindAll()
        activeCamera = null
        previewUseCase = null
        _isPreviewReady.value = false
    }

    private fun inspectCapabilities(
        cameraInfo: CameraInfo,
        hasBack: Boolean,
        hasFront: Boolean
    ): CameraCapabilities {
        val zoom = cameraInfo.zoomState.value
        val minZoom = zoom?.minZoomRatio ?: 1.0f
        val maxZoom = zoom?.maxZoomRatio ?: 1.0f
        val presets = buildZoomPresets(minZoom, maxZoom)

        val exposure = cameraInfo.exposureState
        return CameraCapabilities(
            hasBackCamera = hasBack,
            hasFrontCamera = hasFront,
            hasFlashUnit = cameraInfo.hasFlashUnit(),
            minZoomRatio = minZoom,
            maxZoomRatio = maxZoom,
            zoomPresets = presets,
            isExposureSupported = exposure.isExposureCompensationSupported,
            exposureRange = exposure.exposureCompensationRange,
            exposureStep = exposure.exposureCompensationStep,
            sensorRotationDegrees = cameraInfo.sensorRotationDegrees
        )
    }

    private fun buildZoomPresets(minZoom: Float, maxZoom: Float): List<Float> {
        val candidates = mutableListOf<Float>()
        if (minZoom < 0.95f) {
            val roundedUltraWide = (kotlin.math.round(minZoom * 10f) / 10f).coerceAtLeast(minZoom)
            candidates.add(roundedUltraWide)
        }
        candidates.add(1.0f)
        if (maxZoom >= 2.0f) candidates.add(2.0f)
        if (maxZoom >= 5.0f) candidates.add(5.0f)
        return candidates.distinct()
    }

    private fun attachZoomObserver(lifecycleOwner: LifecycleOwner, cameraInfo: CameraInfo) {
        val observer = Observer<ZoomState> { state ->
            _currentZoomRatio.value = state.zoomRatio
        }
        currentZoomCameraInfo = cameraInfo
        currentZoomObserver = observer
        cameraInfo.zoomState.observe(lifecycleOwner, observer)
    }

    private fun detachZoomObserver() {
        val info = currentZoomCameraInfo
        val observer = currentZoomObserver
        if (info != null && observer != null) {
            info.zoomState.removeObserver(observer)
        }
        currentZoomCameraInfo = null
        currentZoomObserver = null
    }

    private fun ProcessCameraProvider.hasCameraSafe(selector: CameraSelector): Boolean =
        runCatching { hasCamera(selector) }.getOrDefault(false)

    companion object {
        private const val TAG = "CameraController"
    }
}
