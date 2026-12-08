package com.time.camera.ui

import android.annotation.SuppressLint
import android.os.Bundle
import android.view.GestureDetector
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import android.view.ViewGroup
import androidx.camera.core.CameraSelector
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updateLayoutParams
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.time.camera.R
import com.time.camera.camera.CameraViewModel
import com.time.camera.databinding.FragmentCameraBinding
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale

/**
 * Fragment utama tampilan kamera yang menghubungkan PreviewView dengan CameraViewModel,
 * gesture pinch-to-zoom, serta animasi cincin tap-to-focus.
 */
class CameraFragment : Fragment() {

    private var _binding: FragmentCameraBinding? = null
    private val binding get() = _binding!!

    private val viewModel: CameraViewModel by viewModels()
    private var focusHideJob: Job? = null

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentCameraBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        applyWindowInsets()
        setupPreviewGestures()
        setupControls()
        observeCameraState()
        viewModel.startCamera(viewLifecycleOwner, binding.previewView)
    }

    private fun applyWindowInsets() {
        ViewCompat.setOnApplyWindowInsetsListener(binding.cameraFragmentRoot) { _, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            val baseTop = (16 * resources.displayMetrics.density).toInt()
            val baseBottom = (32 * resources.displayMetrics.density).toInt()

            binding.topStatusPill.updateLayoutParams<ViewGroup.MarginLayoutParams> {
                topMargin = bars.top + baseTop
            }
            binding.btnSwitchCameraPreview.updateLayoutParams<ViewGroup.MarginLayoutParams> {
                bottomMargin = bars.bottom + baseBottom
            }
            insets
        }
    }

    private fun setupControls() {
        binding.btnSwitchCameraPreview.setOnClickListener {
            viewModel.toggleCameraLens(viewLifecycleOwner, binding.previewView)
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun setupPreviewGestures() {
        val scaleDetector = ScaleGestureDetector(
            requireContext(),
            object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
                override fun onScale(detector: ScaleGestureDetector): Boolean {
                    val nextZoom = viewModel.currentZoomRatio.value * detector.scaleFactor
                    viewModel.setZoomRatio(nextZoom)
                    return true
                }
            }
        )

        val tapDetector = GestureDetector(
            requireContext(),
            object : GestureDetector.SimpleOnGestureListener() {
                override fun onSingleTapUp(e: MotionEvent): Boolean {
                    val factory = binding.previewView.meteringPointFactory
                    val point = factory.createPoint(e.x, e.y)
                    viewModel.focusAt(point)
                    showFocusReticle(e.x, e.y)
                    return true
                }
            }
        )

        binding.previewView.setOnTouchListener { _, event ->
            scaleDetector.onTouchEvent(event)
            if (!scaleDetector.isInProgress) {
                tapDetector.onTouchEvent(event)
            }
            true
        }
    }

    private fun showFocusReticle(touchX: Float, touchY: Float) {
        focusHideJob?.cancel()
        val reticle = binding.focusReticle
        reticle.visibility = View.VISIBLE
        reticle.translationX = touchX - (reticle.width / 2f)
        reticle.translationY = touchY - (reticle.height / 2f)
        reticle.scaleX = 1.25f
        reticle.scaleY = 1.25f
        reticle.alpha = 1.0f

        reticle.animate()
            .scaleX(1.0f)
            .scaleY(1.0f)
            .setDuration(180L)
            .start()

        focusHideJob = viewLifecycleOwner.lifecycleScope.launch {
            delay(1800L)
            reticle.animate()
                .alpha(0f)
                .setDuration(250L)
                .withEndAction { reticle.visibility = View.GONE }
                .start()
        }
    }

    private fun observeCameraState() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    viewModel.capabilities.collect { caps ->
                        binding.btnSwitchCameraPreview.visibility =
                            if (caps.canSwitchCamera) View.VISIBLE else View.GONE
                    }
                }
                launch {
                    viewModel.lensFacing.collect { facing ->
                        binding.tvLensStatus.setText(
                            if (facing == CameraSelector.LENS_FACING_FRONT) {
                                R.string.lens_front_label
                            } else {
                                R.string.lens_back_label
                            }
                        )
                    }
                }
                launch {
                    viewModel.currentZoomRatio.collect { ratio ->
                        binding.tvZoomBadge.text = String.format(Locale.US, "%.1fx", ratio)
                    }
                }
                launch {
                    viewModel.cameraError.collect { errorMsg ->
                        if (errorMsg != null) {
                            binding.tvCameraError.text = errorMsg
                            binding.tvCameraError.visibility = View.VISIBLE
                        } else {
                            binding.tvCameraError.visibility = View.GONE
                        }
                    }
                }
            }
        }
    }

    override fun onDestroyView() {
        focusHideJob?.cancel()
        _binding = null
        super.onDestroyView()
    }

    companion object {
        const val TAG = "CameraFragment"
        fun newInstance(): CameraFragment = CameraFragment()
    }
}
