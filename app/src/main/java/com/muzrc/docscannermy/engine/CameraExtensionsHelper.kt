package com.muzrc.docscannermy.engine

import android.content.Context
import androidx.camera.core.CameraSelector
import androidx.camera.extensions.ExtensionMode
import androidx.camera.extensions.ExtensionsManager
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.core.content.ContextCompat
import com.muzrc.docscannermy.data.AppErrorLogger
import com.muzrc.docscannermy.data.CameraExtensionOption
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

data class ResolvedCameraExtension(
    val cameraSelector: CameraSelector,
    val activeMode: CameraExtensionOption,
    val supportedModes: List<CameraExtensionOption>
)

/**
 * Pembungkus CameraX Extensions untuk mengakses pemprosesan rasmi pengeluar telefon
 * pada kedua-dua kamera belakang (Auto, HDR, Malam, Bokeh, Wajah Halus) dan kamera depan
 * (Auto, Bokeh, Wajah Halus, HDR, Malam) secara selamat dengan sandaran automatik ke Normal
 * jika perkakasan tidak menyokong sesuatu mod.
 */
object CameraExtensionsHelper {

    suspend fun getExtensionsManager(
        context: Context,
        cameraProvider: ProcessCameraProvider
    ): ExtensionsManager? = suspendCancellableCoroutine { continuation ->
        runCatching {
            val future = ExtensionsManager.getInstanceAsync(context, cameraProvider)
            future.addListener({
                val manager = runCatching { future.get() }
                    .onFailure { err ->
                        AppErrorLogger.logWarn("CAM_EXT", "CameraX Extensions tidak tersedia pada peranti ini.", err)
                    }
                    .getOrNull()
                if (continuation.isActive) {
                    continuation.resume(manager)
                }
            }, ContextCompat.getMainExecutor(context))
        }.onFailure { err ->
            AppErrorLogger.logWarn("CAM_EXT", "Gagal memulakan ExtensionsManager.", err)
            if (continuation.isActive) {
                continuation.resume(null)
            }
        }
    }

    fun querySupportedModes(
        extensionsManager: ExtensionsManager?,
        baseSelector: CameraSelector,
        isFrontCamera: Boolean = false
    ): List<CameraExtensionOption> {
        val supported = mutableListOf(CameraExtensionOption.NORMAL)
        if (extensionsManager == null) return supported

        val candidates = if (isFrontCamera) {
            listOf(
                CameraExtensionOption.AUTO to ExtensionMode.AUTO,
                CameraExtensionOption.BOKEH to ExtensionMode.BOKEH,
                CameraExtensionOption.FACE_RETOUCH to ExtensionMode.FACE_RETOUCH,
                CameraExtensionOption.HDR to ExtensionMode.HDR,
                CameraExtensionOption.NIGHT to ExtensionMode.NIGHT
            )
        } else {
            listOf(
                CameraExtensionOption.AUTO to ExtensionMode.AUTO,
                CameraExtensionOption.HDR to ExtensionMode.HDR,
                CameraExtensionOption.NIGHT to ExtensionMode.NIGHT,
                CameraExtensionOption.BOKEH to ExtensionMode.BOKEH,
                CameraExtensionOption.FACE_RETOUCH to ExtensionMode.FACE_RETOUCH
            )
        }

        for ((option, mode) in candidates) {
            val ok = runCatching {
                extensionsManager.isExtensionAvailable(baseSelector, mode)
            }.getOrDefault(false)
            if (ok) {
                supported.add(option)
            }
        }
        return supported
    }

    fun resolveCameraSelector(
        extensionsManager: ExtensionsManager?,
        baseSelector: CameraSelector,
        desiredMode: CameraExtensionOption,
        isFrontCamera: Boolean = false
    ): ResolvedCameraExtension {
        val supported = querySupportedModes(extensionsManager, baseSelector, isFrontCamera)

        if (extensionsManager == null || desiredMode == CameraExtensionOption.NORMAL) {
            return ResolvedCameraExtension(
                cameraSelector = baseSelector,
                activeMode = CameraExtensionOption.NORMAL,
                supportedModes = supported
            )
        }

        val targetMode = when {
            desiredMode in supported -> desiredMode
            CameraExtensionOption.AUTO in supported -> CameraExtensionOption.AUTO
            isFrontCamera && CameraExtensionOption.FACE_RETOUCH in supported -> CameraExtensionOption.FACE_RETOUCH
            isFrontCamera && CameraExtensionOption.BOKEH in supported -> CameraExtensionOption.BOKEH
            else -> CameraExtensionOption.NORMAL
        }

        val extConstant = toExtensionModeInt(targetMode)
        if (extConstant == ExtensionMode.NONE) {
            return ResolvedCameraExtension(
                cameraSelector = baseSelector,
                activeMode = CameraExtensionOption.NORMAL,
                supportedModes = supported
            )
        }

        val resolvedSelector = runCatching {
            extensionsManager.getExtensionEnabledCameraSelector(baseSelector, extConstant)
        }.onFailure { err ->
            AppErrorLogger.logWarn("CAM_EXT", "Gagal mengaktifkan mod $targetMode; guna kamera normal.", err)
        }.getOrNull()

        return if (resolvedSelector != null) {
            ResolvedCameraExtension(
                cameraSelector = resolvedSelector,
                activeMode = targetMode,
                supportedModes = supported
            )
        } else {
            ResolvedCameraExtension(
                cameraSelector = baseSelector,
                activeMode = CameraExtensionOption.NORMAL,
                supportedModes = supported
            )
        }
    }

    private fun toExtensionModeInt(option: CameraExtensionOption): Int = when (option) {
        CameraExtensionOption.NORMAL -> ExtensionMode.NONE
        CameraExtensionOption.AUTO -> ExtensionMode.AUTO
        CameraExtensionOption.HDR -> ExtensionMode.HDR
        CameraExtensionOption.NIGHT -> ExtensionMode.NIGHT
        CameraExtensionOption.BOKEH -> ExtensionMode.BOKEH
        CameraExtensionOption.FACE_RETOUCH -> ExtensionMode.FACE_RETOUCH
    }
}
