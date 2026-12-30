package com.muzrc.docscannermy.data

import java.util.Locale

enum class CaptureMode(val label: String) {
    CAMERA("Kamera"),
    TEXT_SCANNER("Text Scanner");

    companion object {
        fun fromName(name: String?): CaptureMode =
            entries.firstOrNull { it.name == name } ?: CAMERA
    }
}

enum class ImageFilterMode(val label: String) {
    ASAL("Asal"),
    JELAS("Teks Tajam"),
    SKALA_KELABU("Skala Kelabu"),
    HITAM_PUTIH("Hitam Putih");

    companion object {
        fun fromName(name: String?): ImageFilterMode =
            entries.firstOrNull { it.name == name } ?: ASAL
    }
}

enum class CompressQuality(
    val label: String,
    val maxDimensionPx: Int,
    val jpegQuality: Int,
    val approxSizeLabel: String
) {
    JIMAT(
        label = "Jimat",
        maxDimensionPx = 1600,
        jpegQuality = 72,
        approxSizeLabel = "~150 KB"
    ),
    SEIMBANG(
        label = "Seimbang",
        maxDimensionPx = 2200,
        jpegQuality = 82,
        approxSizeLabel = "~280 KB"
    ),
    TAJAM(
        label = "Tajam (HD)",
        maxDimensionPx = 3000,
        jpegQuality = 90,
        approxSizeLabel = "~500 KB"
    );

    companion object {
        fun fromName(name: String?): CompressQuality =
            entries.firstOrNull { it.name == name } ?: SEIMBANG
    }
}

enum class OcrEngineMode(val label: String, val subtitle: String) {
    OFFLINE_MLKIT(
        label = "Luar Talian (ML Kit)",
        subtitle = "100% offline & pantas tanpa kunci API"
    ),
    HIBRID_BYOK(
        label = "Hibrid + AI BYOK",
        subtitle = "ML Kit segera + opsyen naik taraf AI Gemini (kunci sendiri)"
    ),
    AI_BYOK_UTAMA(
        label = "AI Gemini (BYOK)",
        subtitle = "Guna kunci API sendiri terus untuk tulisan kecil & tulisan tangan"
    );

    companion object {
        fun fromName(name: String?): OcrEngineMode =
            entries.firstOrNull { it.name == name } ?: HIBRID_BYOK
    }
}

enum class AppThemeMode(val label: String) {
    GELAP("Gelap (Lalai)"),
    CERAH("Cerah"),
    SISTEM("Ikut Sistem");

    companion object {
        fun fromName(name: String?): AppThemeMode =
            entries.firstOrNull { it.name == name } ?: GELAP
    }
}

enum class CameraExtensionOption(val label: String) {
    NORMAL("Normal"),
    AUTO("AI Auto"),
    HDR("HDR"),
    NIGHT("Malam"),
    BOKEH("Bokeh"),
    FACE_RETOUCH("Wajah Halus");

    companion object {
        fun fromName(name: String?): CameraExtensionOption =
            entries.firstOrNull { it.name == name } ?: AUTO
    }
}

enum class AiSceneType(val label: String, val shortHint: String) {
    UMUM("Normal", "Kamera harian"),
    DOKUMEN("Dokumen / Teks", "Teks dikesan — ketik untuk imbas pantas"),
    MALAM("Cahaya Malap", "Penggalak cahaya rendah diaktifkan"),
    MAKANAN("Makanan", "Tona warna hangat & lebih menyelerakan"),
    LANDSKAP("Landskap", "Warna alam & langit lebih menyerlah"),
    POTRET("Potret", "Tona semula jadi untuk wajah");

    companion object {
        fun fromName(name: String?): AiSceneType =
            entries.firstOrNull { it.name == name } ?: UMUM
    }
}

enum class AiQualityAlert(val label: String) {
    NONE(""),
    KABUR("Agak kabur — pegang stabil atau ketik fokus"),
    SILAU("Cahaya silau — laras EV atau ubah sudut"),
    GELAP("Suasana gelap — cuba Lampu Suluh / Mod Malam")
}

enum class AiTextAction(val label: String, val shortLabel: String) {
    TERJEMAH_BM("Terjemah ke Bahasa Melayu", "Terjemah BM"),
    TERJEMAH_EN("Terjemah ke Bahasa Inggeris", "Terjemah EN"),
    RINGKAS("Ringkaskan Isi Penting", "Ringkas"),
    SUSUN_RESIT("Susun Resit / Jadual", "Susun Resit");
}

enum class OfflineTranslateTarget(val label: String, val shortLabel: String) {
    BM("Terjemah Offline ke BM", "Offline -> BM"),
    EN("Terjemah Offline ke Inggeris", "Offline -> EN")
}

data class AppSettings(
    val themeMode: AppThemeMode = AppThemeMode.GELAP,
    val defaultCaptureMode: CaptureMode = CaptureMode.CAMERA,
    val defaultFilterMode: ImageFilterMode = ImageFilterMode.ASAL,
    val compressQuality: CompressQuality = CompressQuality.SEIMBANG,
    val textOcrEnabled: Boolean = false,
    val autoRunOcrAfterScan: Boolean = true,
    val ocrEngineMode: OcrEngineMode = OcrEngineMode.HIBRID_BYOK,
    val geminiApiKey: String = "",
    val autoSaveToGallery: Boolean = true,
    val autoCopyExtractedText: Boolean = false,
    val showCameraGrid: Boolean = true,
    val scannerPageLimit: Int = 5,
    val aiCameraEnabled: Boolean = true,
    val aiPhotoEnhanceEnabled: Boolean = true,
    val aiQrScanEnabled: Boolean = true,
    val aiFaceAutoFocusEnabled: Boolean = true,
    val aiSmileShutterEnabled: Boolean = false,
    val aiQualityGuardEnabled: Boolean = true,
    val aiSoftwareBokehEnabled: Boolean = false,
    val aiSoftwareNightStackEnabled: Boolean = false,
    val aiObjectTrackingEnabled: Boolean = true,
    val autoRemoveDocShadow: Boolean = false,
    val preferredExtensionMode: CameraExtensionOption = CameraExtensionOption.AUTO,
    val preferredFrontExtensionMode: CameraExtensionOption = CameraExtensionOption.AUTO
) {
    val hasByokApiKey: Boolean
        get() = geminiApiKey.trim().length >= 16
}

data class ScanSessionItem(
    val id: String,
    val title: String,
    val imagePaths: List<String>,
    val extractedText: String,
    val filterUsed: ImageFilterMode,
    val createdAtMillis: Long,
    val savedGalleryUri: String? = null
)

object FormatUtils {
    fun formatFileSize(bytes: Long): String {
        if (bytes < 1024L) return "$bytes B"
        val kb = bytes / 1024.0
        if (kb < 1024.0) return String.format(Locale.ENGLISH, "%.1f KB", kb)
        val mb = kb / 1024.0
        return String.format(Locale.ENGLISH, "%.2f MB", mb)
    }

    fun maskApiKey(apiKey: String): String {
        val clean = apiKey.trim()
        if (clean.isEmpty()) return "Belum ditetapkan"
        if (clean.length <= 8) return "••••••••"
        return "${clean.take(4)}••••••••${clean.takeLast(4)}"
    }
}
