package com.muzrc.docscannermy.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Storan tetapan setempat (100% private dalam peranti).
 * Menyimpan kunci API Google AI Studio (BYOK) dan tetapan AI Kamera secara setempat tanpa hardcode dalam APK.
 */
class SettingsStore(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE
    )

    private val _settingsFlow = MutableStateFlow(readSettings())
    val settingsFlow: StateFlow<AppSettings> = _settingsFlow.asStateFlow()

    val current: AppSettings
        get() = _settingsFlow.value

    private fun readSettings(): AppSettings {
        return AppSettings(
            themeMode = AppThemeMode.fromName(prefs.getString(KEY_THEME, null)),
            defaultCaptureMode = CaptureMode.fromName(prefs.getString(KEY_CAPTURE_MODE, null)),
            defaultFilterMode = ImageFilterMode.fromName(prefs.getString(KEY_FILTER_MODE, null)),
            compressQuality = CompressQuality.fromName(prefs.getString(KEY_QUALITY, null)),
            textOcrEnabled = prefs.getBoolean(KEY_TEXT_OCR_ENABLED, false),
            autoRunOcrAfterScan = prefs.getBoolean(KEY_AUTO_RUN_OCR, true),
            ocrEngineMode = OcrEngineMode.fromName(prefs.getString(KEY_OCR_ENGINE, null)),
            geminiApiKey = prefs.getString(KEY_GEMINI_API_KEY, "")?.trim().orEmpty(),
            autoSaveToGallery = prefs.getBoolean(KEY_AUTO_SAVE_GALLERY, true),
            autoCopyExtractedText = prefs.getBoolean(KEY_AUTO_COPY_TEXT, false),
            showCameraGrid = prefs.getBoolean(KEY_SHOW_GRID, true),
            scannerPageLimit = prefs.getInt(KEY_PAGE_LIMIT, 5).coerceIn(1, 20),
            aiCameraEnabled = prefs.getBoolean(KEY_AI_CAMERA_ENABLED, true),
            aiPhotoEnhanceEnabled = prefs.getBoolean(KEY_AI_PHOTO_ENHANCE, true),
            aiQrScanEnabled = prefs.getBoolean(KEY_AI_QR_SCAN, true),
            aiFaceAutoFocusEnabled = prefs.getBoolean(KEY_AI_FACE_AF, true),
            aiSmileShutterEnabled = prefs.getBoolean(KEY_AI_SMILE_SHUTTER, false),
            aiQualityGuardEnabled = prefs.getBoolean(KEY_AI_QUALITY_GUARD, true),
            aiSoftwareBokehEnabled = prefs.getBoolean(KEY_AI_SW_BOKEH, false),
            aiSoftwareNightStackEnabled = prefs.getBoolean(KEY_AI_SW_NIGHT_STACK, false),
            aiObjectTrackingEnabled = prefs.getBoolean(KEY_AI_OBJECT_TRACKING, true),
            autoRemoveDocShadow = prefs.getBoolean(KEY_AUTO_REMOVE_SHADOW, false),
            preferredExtensionMode = CameraExtensionOption.fromName(prefs.getString(KEY_EXTENSION_MODE, null)),
            preferredFrontExtensionMode = CameraExtensionOption.fromName(prefs.getString(KEY_FRONT_EXTENSION_MODE, null))
        )
    }

    fun setThemeMode(mode: AppThemeMode) {
        prefs.edit().putString(KEY_THEME, mode.name).apply()
        _settingsFlow.value = readSettings()
    }

    fun setDefaultCaptureMode(mode: CaptureMode) {
        prefs.edit().putString(KEY_CAPTURE_MODE, mode.name).apply()
        _settingsFlow.value = readSettings()
    }

    fun setDefaultFilterMode(mode: ImageFilterMode) {
        prefs.edit().putString(KEY_FILTER_MODE, mode.name).apply()
        _settingsFlow.value = readSettings()
    }

    fun setCompressQuality(quality: CompressQuality) {
        prefs.edit().putString(KEY_QUALITY, quality.name).apply()
        _settingsFlow.value = readSettings()
    }

    fun setTextOcrEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_TEXT_OCR_ENABLED, enabled).apply()
        _settingsFlow.value = readSettings()
    }

    fun setAutoRunOcrAfterScan(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AUTO_RUN_OCR, enabled).apply()
        _settingsFlow.value = readSettings()
    }

    fun setOcrEngineMode(mode: OcrEngineMode) {
        prefs.edit().putString(KEY_OCR_ENGINE, mode.name).apply()
        _settingsFlow.value = readSettings()
    }

    fun setGeminiApiKey(apiKey: String) {
        prefs.edit().putString(KEY_GEMINI_API_KEY, apiKey.trim()).apply()
        _settingsFlow.value = readSettings()
    }

    fun clearGeminiApiKey() {
        prefs.edit().remove(KEY_GEMINI_API_KEY).apply()
        _settingsFlow.value = readSettings()
    }

    fun setAutoSaveToGallery(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AUTO_SAVE_GALLERY, enabled).apply()
        _settingsFlow.value = readSettings()
    }

    fun setAutoCopyExtractedText(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AUTO_COPY_TEXT, enabled).apply()
        _settingsFlow.value = readSettings()
    }

    fun setShowCameraGrid(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_SHOW_GRID, enabled).apply()
        _settingsFlow.value = readSettings()
    }

    fun setScannerPageLimit(limit: Int) {
        prefs.edit().putInt(KEY_PAGE_LIMIT, limit.coerceIn(1, 20)).apply()
        _settingsFlow.value = readSettings()
    }

    fun setAiCameraEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AI_CAMERA_ENABLED, enabled).apply()
        _settingsFlow.value = readSettings()
    }

    fun setAiPhotoEnhanceEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AI_PHOTO_ENHANCE, enabled).apply()
        _settingsFlow.value = readSettings()
    }

    fun setAiQrScanEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AI_QR_SCAN, enabled).apply()
        _settingsFlow.value = readSettings()
    }

    fun setAiFaceAutoFocusEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AI_FACE_AF, enabled).apply()
        _settingsFlow.value = readSettings()
    }

    fun setAiSmileShutterEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AI_SMILE_SHUTTER, enabled).apply()
        _settingsFlow.value = readSettings()
    }

    fun setAiQualityGuardEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AI_QUALITY_GUARD, enabled).apply()
        _settingsFlow.value = readSettings()
    }

    fun setAiSoftwareBokehEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AI_SW_BOKEH, enabled).apply()
        _settingsFlow.value = readSettings()
    }

    fun setAiSoftwareNightStackEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AI_SW_NIGHT_STACK, enabled).apply()
        _settingsFlow.value = readSettings()
    }

    fun setAiObjectTrackingEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AI_OBJECT_TRACKING, enabled).apply()
        _settingsFlow.value = readSettings()
    }

    fun setAutoRemoveDocShadow(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AUTO_REMOVE_SHADOW, enabled).apply()
        _settingsFlow.value = readSettings()
    }

    fun setPreferredExtensionMode(option: CameraExtensionOption) {
        prefs.edit().putString(KEY_EXTENSION_MODE, option.name).apply()
        _settingsFlow.value = readSettings()
    }

    fun setPreferredFrontExtensionMode(option: CameraExtensionOption) {
        prefs.edit().putString(KEY_FRONT_EXTENSION_MODE, option.name).apply()
        _settingsFlow.value = readSettings()
    }

    companion object {
        private const val PREFS_NAME = "docscannermy_settings"
        private const val KEY_THEME = "theme_mode"
        private const val KEY_CAPTURE_MODE = "default_capture_mode"
        private const val KEY_FILTER_MODE = "default_filter_mode"
        private const val KEY_QUALITY = "compress_quality"
        private const val KEY_TEXT_OCR_ENABLED = "text_ocr_enabled"
        private const val KEY_AUTO_RUN_OCR = "auto_run_ocr_after_scan"
        private const val KEY_OCR_ENGINE = "ocr_engine_mode"
        private const val KEY_GEMINI_API_KEY = "byok_gemini_api_key"
        private const val KEY_AUTO_SAVE_GALLERY = "auto_save_gallery"
        private const val KEY_AUTO_COPY_TEXT = "auto_copy_text"
        private const val KEY_SHOW_GRID = "show_camera_grid"
        private const val KEY_PAGE_LIMIT = "scanner_page_limit"
        private const val KEY_AI_CAMERA_ENABLED = "ai_camera_enabled"
        private const val KEY_AI_PHOTO_ENHANCE = "ai_photo_enhance_enabled"
        private const val KEY_AI_QR_SCAN = "ai_qr_scan_enabled"
        private const val KEY_AI_FACE_AF = "ai_face_af_enabled"
        private const val KEY_AI_SMILE_SHUTTER = "ai_smile_shutter_enabled"
        private const val KEY_AI_QUALITY_GUARD = "ai_quality_guard_enabled"
        private const val KEY_AI_SW_BOKEH = "ai_software_bokeh_enabled"
        private const val KEY_AI_SW_NIGHT_STACK = "ai_software_night_stack_enabled"
        private const val KEY_AI_OBJECT_TRACKING = "ai_object_tracking_enabled"
        private const val KEY_AUTO_REMOVE_SHADOW = "auto_remove_doc_shadow"
        private const val KEY_EXTENSION_MODE = "camera_extension_mode"
        private const val KEY_FRONT_EXTENSION_MODE = "front_camera_extension_mode"
    }
}
