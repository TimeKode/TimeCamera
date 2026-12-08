package com.time.camera.camera

import android.app.Application
import androidx.camera.core.CameraSelector
import androidx.camera.core.MeteringPoint
import androidx.camera.core.UseCase
import androidx.camera.view.PreviewView
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * ViewModel yang mempertahankan konfigurasi sesi kamera melewati perubahan konfigurasi UI
 * serta mendelegasikan perintah perangkat keras ke CameraController.
 */
class CameraViewModel(application: Application) : AndroidViewModel(application) {

    val controller = CameraController(application)

    private val _lensFacing = MutableStateFlow(CameraSelector.LENS_FACING_BACK)
    val lensFacing: StateFlow<Int> = _lensFacing.asStateFlow()

    private val _aspectRatio = MutableStateFlow(AspectRatioOption.RATIO_4_3)
    val aspectRatio: StateFlow<AspectRatioOption> = _aspectRatio.asStateFlow()

    val capabilities: StateFlow<CameraCapabilities> = controller.capabilities
    val currentZoomRatio: StateFlow<Float> = controller.currentZoomRatio
    val currentExposureIndex: StateFlow<Int> = controller.currentExposureIndex
    val isPreviewReady: StateFlow<Boolean> = controller.isPreviewReady
    val cameraError: StateFlow<String?> = controller.cameraError

    fun startCamera(
        lifecycleOwner: LifecycleOwner,
        previewView: PreviewView,
        extraUseCases: List<UseCase> = emptyList()
    ) {
        viewModelScope.launch {
            val result = controller.bindPreview(
                lifecycleOwner = lifecycleOwner,
                previewView = previewView,
                lensFacing = _lensFacing.value,
                aspectRatio = _aspectRatio.value,
                extraUseCases = extraUseCases
            )
            result.onSuccess { resolvedLens ->
                _lensFacing.value = resolvedLens
            }
        }
    }

    fun toggleCameraLens(
        lifecycleOwner: LifecycleOwner,
        previewView: PreviewView,
        extraUseCases: List<UseCase> = emptyList()
    ) {
        if (!capabilities.value.canSwitchCamera) return
        val nextLens = if (_lensFacing.value == CameraSelector.LENS_FACING_BACK) {
            CameraSelector.LENS_FACING_FRONT
        } else {
            CameraSelector.LENS_FACING_BACK
        }
        _lensFacing.value = nextLens
        startCamera(lifecycleOwner, previewView, extraUseCases)
    }

    fun setAspectRatio(
        option: AspectRatioOption,
        lifecycleOwner: LifecycleOwner,
        previewView: PreviewView,
        extraUseCases: List<UseCase> = emptyList()
    ) {
        if (_aspectRatio.value == option) return
        _aspectRatio.value = option
        startCamera(lifecycleOwner, previewView, extraUseCases)
    }

    fun setZoomRatio(ratio: Float) {
        viewModelScope.launch {
            controller.setZoomRatio(ratio)
        }
    }

    fun setExposureIndex(index: Int) {
        viewModelScope.launch {
            controller.setExposureCompensationIndex(index)
        }
    }

    fun focusAt(point: MeteringPoint) {
        viewModelScope.launch {
            controller.focusAndMeterAt(point)
        }
    }

    override fun onCleared() {
        controller.unbind()
        super.onCleared()
    }
}
