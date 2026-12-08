package com.time.camera

import android.os.Bundle
import android.view.View
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import com.time.camera.databinding.ActivityMainBinding
import com.time.camera.permissions.CameraPermissionManager
import com.time.camera.ui.CameraFragment

/**
 * Host activity tipis yang hanya menangani window insets, gerbang izin runtime,
 * dan memasang CameraFragment saat izin kamera diberikan.
 */
class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var permissionManager: CameraPermissionManager
    private var hasRequestedPermissions = false

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        hasRequestedPermissions = true
        refreshPermissionUi()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        permissionManager = CameraPermissionManager(this)
        applySystemBarInsets()
        bindPermissionActions()
        refreshPermissionUi()
    }

    override fun onResume() {
        super.onResume()
        if (::permissionManager.isInitialized) refreshPermissionUi()
    }

    private fun applySystemBarInsets() {
        ViewCompat.setOnApplyWindowInsetsListener(binding.permissionGateContainer) { view, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            val basePadding = resources.getDimensionPixelSize(R.dimen.screen_edge_margin)
            view.updatePadding(
                left = basePadding + systemBars.left,
                top = basePadding + systemBars.top,
                right = basePadding + systemBars.right,
                bottom = basePadding + systemBars.bottom
            )
            insets
        }
    }

    private fun bindPermissionActions() {
        binding.btnPermissionAction.setOnClickListener {
            val state = permissionManager.evaluateState(this, hasRequestedPermissions)
            if (state.isCameraPermanentlyDenied) {
                startActivity(permissionManager.createAppSettingsIntent())
            } else {
                permissionLauncher.launch(permissionManager.requiredCapturePermissions())
            }
        }
    }

    private fun refreshPermissionUi() {
        val state = permissionManager.evaluateState(this, hasRequestedPermissions)
        if (state.hasCamera) {
            binding.permissionGateContainer.visibility = View.GONE
            binding.cameraHostContainer.visibility = View.VISIBLE
            attachCameraFragmentIfNeeded()
        } else {
            binding.cameraHostContainer.visibility = View.GONE
            binding.permissionGateContainer.visibility = View.VISIBLE
            binding.tvPermissionBody.setText(
                if (state.isCameraPermanentlyDenied) {
                    R.string.permission_denied_permanently
                } else {
                    R.string.permission_rationale
                }
            )
            binding.btnPermissionAction.setText(
                if (state.isCameraPermanentlyDenied) {
                    R.string.action_open_settings
                } else {
                    R.string.action_allow_camera
                }
            )
        }
    }

    private fun attachCameraFragmentIfNeeded() {
        val existing = supportFragmentManager.findFragmentById(R.id.camera_host_container)
        if (existing == null) {
            supportFragmentManager.beginTransaction()
                .replace(
                    R.id.camera_host_container,
                    CameraFragment.newInstance(),
                    CameraFragment.TAG
                )
                .commit()
        }
    }
}
