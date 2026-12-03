package com.premraj.safeshake.core

import android.content.Context
import android.hardware.camera2.CameraAccessException
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager

class FlashlightController(context: Context) {
    private val cameraManager = context.getSystemService(CameraManager::class.java)
    private var torchEnabled = false
    private val cameraId: String? by lazy { findBestTorchCamera() }

    fun isAvailable(): Boolean = cameraId != null

    fun toggle(): Result<Boolean> {
        return setEnabled(!torchEnabled)
    }

    fun setEnabled(enabled: Boolean): Result<Boolean> {
        val id = cameraId ?: return Result.failure(IllegalStateException("No flashlight is available on this device."))
        return try {
            cameraManager.setTorchMode(id, enabled)
            torchEnabled = enabled
            Result.success(enabled)
        } catch (exception: CameraAccessException) {
            Result.failure(exception)
        } catch (exception: IllegalArgumentException) {
            Result.failure(exception)
        } catch (exception: SecurityException) {
            Result.failure(exception)
        }
    }

    fun turnOff() {
        if (torchEnabled) setEnabled(false)
    }

    private fun findBestTorchCamera(): String? {
        var fallback: String? = null
        return runCatching {
            cameraManager.cameraIdList.forEach { id ->
                val characteristics = cameraManager.getCameraCharacteristics(id)
                if (characteristics.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) != true) return@forEach
                if (fallback == null) fallback = id
                if (characteristics.get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_BACK) {
                    return@runCatching id
                }
            }
            fallback
        }.getOrNull()
    }
}
