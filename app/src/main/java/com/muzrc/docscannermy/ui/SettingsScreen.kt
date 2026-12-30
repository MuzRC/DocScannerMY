package com.muzrc.docscannermy.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.muzrc.docscannermy.BuildConfig
import com.muzrc.docscannermy.data.AppSettings
import com.muzrc.docscannermy.data.AppThemeMode
import com.muzrc.docscannermy.data.CameraExtensionOption
import com.muzrc.docscannermy.data.CaptureMode
import com.muzrc.docscannermy.data.CompressQuality
import com.muzrc.docscannermy.data.ErrorLogSnapshot
import com.muzrc.docscannermy.data.FormatUtils
import com.muzrc.docscannermy.data.ImageFilterMode
import com.muzrc.docscannermy.data.OcrEngineMode
import com.muzrc.docscannermy.ui.theme.DocScannerColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    settings: AppSettings,
    supportedExtensions: List<CameraExtensionOption>,
    supportedFrontExtensions: List<CameraExtensionOption>,
    isTestingByokKey: Boolean,
    byokTestStatus: String?,
    byokTestIsSuccess: Boolean,
    errorLogSnapshot: ErrorLogSnapshot,
    onBack: () -> Unit,
    onSaveByokKey: (String) -> Unit,
    onTestByokKey: (String) -> Unit,
    onClearByokKey: () -> Unit,
    onToggleTextOcr: (Boolean) -> Unit,
    onToggleAutoRunOcr: (Boolean) -> Unit,
    onSelectOcrEngine: (OcrEngineMode) -> Unit,
    onToggleAiCamera: (Boolean) -> Unit,
    onToggleAiPhotoEnhance: (Boolean) -> Unit,
    onToggleAiQrScan: (Boolean) -> Unit,
    onToggleAiFaceAutoFocus: (Boolean) -> Unit,
    onToggleAiSmileShutter: (Boolean) -> Unit,
    onToggleAiQualityGuard: (Boolean) -> Unit,
    onToggleAiSoftwareBokeh: (Boolean) -> Unit,
    onToggleAiSoftwareNightStack: (Boolean) -> Unit,
    onToggleAiObjectTracking: (Boolean) -> Unit,
    onToggleAutoRemoveDocShadow: (Boolean) -> Unit,
    onSelectExtensionMode: (CameraExtensionOption) -> Unit,
    onSelectFrontExtensionMode: (CameraExtensionOption) -> Unit,
    onSelectDefaultMode: (CaptureMode) -> Unit,
    onSelectDefaultFilter: (ImageFilterMode) -> Unit,
    onSelectQuality: (CompressQuality) -> Unit,
    onSelectPageLimit: (Int) -> Unit,
    onToggleAutoSaveGallery: (Boolean) -> Unit,
    onToggleAutoCopyText: (Boolean) -> Unit,
    onToggleCameraGrid: (Boolean) -> Unit,
    onSelectTheme: (AppThemeMode) -> Unit,
    onExportErrorLog: () -> Unit,
    onClearErrorLog: () -> Unit,
    updaterSection: @Composable () -> Unit = {}
) {
    val clipboard = LocalClipboardManager.current
    var apiKeyInput by remember(settings.geminiApiKey) { mutableStateOf(settings.geminiApiKey) }
    var showApiKey by remember { mutableStateOf(false) }
    var showLogDialog by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "Tetapan DocScannerMY",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Versi v${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE})",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Kembali")
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 1. Kad AI Kamera & CameraX Extensions
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "AI Kamera Depan & Belakang",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    SettingsSwitchRow(
                        title = "AI Kamera Pintar (Depan & Belakang)",
                        subtitle = "Pengesan wajah sebenar, adegan tepat (Dokumen, Makanan, Landskap, Malam) & penjejak muka",
                        checked = settings.aiCameraEnabled,
                        onCheckedChange = onToggleAiCamera
                    )
                    SettingsSwitchRow(
                        title = "Penambahbaik Warna, Auto-AWB & Swafoto",
                        subtitle = "Betulkan tona lampu, angkat bayang gelap tanpa silau, dan cerahkan swafoto malap",
                        checked = settings.aiPhotoEnhanceEnabled,
                        onCheckedChange = onToggleAiPhotoEnhance
                    )
                    SettingsSwitchRow(
                        title = "Pengimbas QR & Kod Bar Langsung",
                        subtitle = "Kesan pautan, Wi-Fi, telefon & kod produk terus daripada paparan kamera biasa",
                        checked = settings.aiQrScanEnabled,
                        onCheckedChange = onToggleAiQrScan
                    )
                    SettingsSwitchRow(
                        title = "Auto-Fokus Wajah & Amaran Mata Tertutup",
                        subtitle = "Kunci fokus tepat pada muka dan beri amaran jika mata tertutup sebelum tangkap",
                        checked = settings.aiFaceAutoFocusEnabled,
                        onCheckedChange = onToggleAiFaceAutoFocus
                    )
                    SettingsSwitchRow(
                        title = "Auto-Tangkap Bila Senyum (Smile Shutter)",
                        subtitle = "Tangkap gambar secara automatik apabila senyuman jelas dikesan pada wajah",
                        checked = settings.aiSmileShutterEnabled,
                        onCheckedChange = onToggleAiSmileShutter
                    )
                    SettingsSwitchRow(
                        title = "AI Pengawal Kualiti & Cahaya Aktif",
                        subtitle = "Beri amaran kabur/silau/gelap dan bantu laras EV automatik dalam ruang malap",
                        checked = settings.aiQualityGuardEnabled,
                        onCheckedChange = onToggleAiQualityGuard
                    )
                    SettingsSwitchRow(
                        title = "Potret Bokeh AI Perisian (Semua Telefon)",
                        subtitle = "Kaburkan latar belakang secara perisian pada kamera depan & belakang walaupun Bokeh perkakasan N/A",
                        checked = settings.aiSoftwareBokehEnabled,
                        onCheckedChange = onToggleAiSoftwareBokeh
                    )
                    SettingsSwitchRow(
                        title = "Mod Malam Multi-Bingkai 3x (Perisian)",
                        subtitle = "Gabungkan 3 tangkapan pantas berturut-turut untuk kurangkan hingar & cerahkan suasana gelap",
                        checked = settings.aiSoftwareNightStackEnabled,
                        onCheckedChange = onToggleAiSoftwareNightStack
                    )
                    SettingsSwitchRow(
                        title = "Penjejak & Auto-Fokus Objek Bergerak",
                        subtitle = "Kesan dan kunci fokus pada objek, haiwan atau barangan apabila tiada wajah dalam bingkai",
                        checked = settings.aiObjectTrackingEnabled,
                        onCheckedChange = onToggleAiObjectTracking
                    )

                    Text(
                        text = "Mod Kamera Belakang (CameraX Extensions)",
                        style = MaterialTheme.typography.labelLarge
                    )
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CameraExtensionOption.entries.forEach { option ->
                            val isSupported = option == CameraExtensionOption.NORMAL || option in supportedExtensions
                            FilterChip(
                                selected = settings.preferredExtensionMode == option,
                                onClick = { onSelectExtensionMode(option) },
                                label = {
                                    Text(if (isSupported) option.label else "${option.label} (N/A)")
                                }
                            )
                        }
                    }

                    Text(
                        text = "Mod Kamera Depan / Swafoto (Bokeh & Wajah Halus)",
                        style = MaterialTheme.typography.labelLarge
                    )
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(
                            CameraExtensionOption.NORMAL,
                            CameraExtensionOption.AUTO,
                            CameraExtensionOption.BOKEH,
                            CameraExtensionOption.FACE_RETOUCH,
                            CameraExtensionOption.HDR,
                            CameraExtensionOption.NIGHT
                        ).forEach { option ->
                            val isSupported = option == CameraExtensionOption.NORMAL || option in supportedFrontExtensions
                            FilterChip(
                                selected = settings.preferredFrontExtensionMode == option,
                                onClick = { onSelectFrontExtensionMode(option) },
                                label = {
                                    Text(if (isSupported) option.label else "${option.label} (N/A)")
                                }
                            )
                        }
                    }

                    Text(
                        text = "Mod bertanda (N/A) bermaksud perkakasan pengeluar telefon tidak membukanya kepada aplikasi luar; kamera akan jatuh ke mod selamat secara automatik.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // 2. Kad Pilihan Fungsi Baca Teks (OCR) & AI BYOK
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Key,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "Baca Teks (OCR) & AI BYOK",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (settings.textOcrEnabled) {
                                DocScannerColors.EmeraldOk.copy(alpha = 0.18f)
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant
                            }
                        ) {
                            Text(
                                text = if (settings.textOcrEnabled) "Aktif" else "Mati",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = if (settings.textOcrEnabled) {
                                    DocScannerColors.EmeraldOk
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }

                    SettingsSwitchRow(
                        title = "Aktifkan Fungsi Baca Teks (OCR)",
                        subtitle = "Jika dimatikan, Text Scanner hanya fokus imbas gambar & PDF dokumen yang bersih tanpa panel baca teks.",
                        checked = settings.textOcrEnabled,
                        onCheckedChange = onToggleTextOcr
                    )

                    if (settings.textOcrEnabled) {
                        SettingsSwitchRow(
                            title = "Auto Baca Teks Selepas Imbas",
                            subtitle = "Jalankan pengecaman teks secara automatik sebaik dokumen diimbas atau diimport",
                            checked = settings.autoRunOcrAfterScan,
                            onCheckedChange = onToggleAutoRunOcr
                        )

                        SettingsSwitchRow(
                            title = "Auto Salin Teks OCR",
                            subtitle = "Salin teks automatik ke papan keratan selepas bacaan teks berjaya",
                            checked = settings.autoCopyExtractedText,
                            onCheckedChange = onToggleAutoCopyText
                        )

                        Text(
                            text = "Kunci API Google AI Studio (BYOK — Pilihan)",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Masukkan kunci API sendiri untuk bacaan teks halus/tulisan tangan serta tindakan Terjemah, Ringkas & Susun Resit. Kunci disimpan 100% setempat dalam telefon.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        OutlinedTextField(
                            value = apiKeyInput,
                            onValueChange = { apiKeyInput = it },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            label = { Text("Kunci API Google AI Studio") },
                            placeholder = { Text("AIzaSy...") },
                            visualTransformation = if (showApiKey) VisualTransformation.None else PasswordVisualTransformation(),
                            trailingIcon = {
                                Row {
                                    IconButton(
                                        onClick = {
                                            val clipText = clipboard.getText()?.text?.trim().orEmpty()
                                            if (clipText.isNotEmpty()) apiKeyInput = clipText
                                        }
                                    ) {
                                        Icon(Icons.Rounded.ContentPaste, contentDescription = "Tampal")
                                    }
                                    IconButton(onClick = { showApiKey = !showApiKey }) {
                                        Icon(
                                            imageVector = if (showApiKey) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                            contentDescription = "Tunjuk/Sembunyi"
                                        )
                                    }
                                }
                            }
                        )

                        if (settings.hasByokApiKey) {
                            Text(
                                text = "Kunci tersimpan: ${FormatUtils.maskApiKey(settings.geminiApiKey)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = { onSaveByokKey(apiKeyInput) },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Simpan")
                            }
                            FilledTonalButton(
                                onClick = { onTestByokKey(apiKeyInput) },
                                enabled = !isTestingByokKey && apiKeyInput.trim().isNotEmpty(),
                                modifier = Modifier.weight(1f)
                            ) {
                                if (isTestingByokKey) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                }
                                Text("Uji Kunci")
                            }
                            if (settings.hasByokApiKey) {
                                IconButton(
                                    onClick = {
                                        apiKeyInput = ""
                                        onClearByokKey()
                                    }
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Delete,
                                        contentDescription = "Padam Kunci",
                                        tint = MaterialTheme.colorScheme.error
                                    )
                                }
                            }
                        }

                        byokTestStatus?.let { status ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (byokTestIsSuccess) {
                                    DocScannerColors.EmeraldOk.copy(alpha = 0.16f)
                                } else {
                                    DocScannerColors.AmberWarn.copy(alpha = 0.16f)
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    if (byokTestIsSuccess) {
                                        Icon(
                                            imageVector = Icons.Rounded.CheckCircle,
                                            contentDescription = null,
                                            tint = DocScannerColors.EmeraldOk,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    Text(
                                        text = status,
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "Mod Enjin OCR",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                        OcrEngineMode.entries.forEach { mode ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                RadioButton(
                                    selected = settings.ocrEngineMode == mode,
                                    onClick = { onSelectOcrEngine(mode) }
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = mode.label,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium
                                    )
                                    Text(
                                        text = mode.subtitle,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 3. Kad Tetapan Kamera & Text Scanner
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Kamera & Text Scanner",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )

                    Text("Mod Lalai Semasa Buka", style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CaptureMode.entries.forEach { mode ->
                            FilterChip(
                                selected = settings.defaultCaptureMode == mode,
                                onClick = { onSelectDefaultMode(mode) },
                                label = { Text(mode.label) }
                            )
                        }
                    }

                    Text("Penapis Lalai Dokumen", style = MaterialTheme.typography.labelLarge)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ImageFilterMode.entries.forEach { filter ->
                            FilterChip(
                                selected = settings.defaultFilterMode == filter,
                                onClick = { onSelectDefaultFilter(filter) },
                                label = { Text(filter.label) }
                            )
                        }
                    }

                    Text("Kualiti Gambar Imbasan", style = MaterialTheme.typography.labelLarge)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CompressQuality.entries.forEach { q ->
                            FilterChip(
                                selected = settings.compressQuality == q,
                                onClick = { onSelectQuality(q) },
                                label = { Text("${q.label} (${q.approxSizeLabel})") }
                            )
                        }
                    }

                    Text("Had Muka Surat Text Scanner", style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(1, 5, 10, 20).forEach { limit ->
                            FilterChip(
                                selected = settings.scannerPageLimit == limit,
                                onClick = { onSelectPageLimit(limit) },
                                label = { Text("$limit hal") }
                            )
                        }
                    }

                    SettingsSwitchRow(
                        title = "Auto Buang Bayang Dokumen (Anti-Shadow)",
                        subtitle = "Padam bayang tangan atau telefon di atas kertas secara automatik selepas imbasan",
                        checked = settings.autoRemoveDocShadow,
                        onCheckedChange = onToggleAutoRemoveDocShadow
                    )
                    SettingsSwitchRow(
                        title = "Papar Grid Kamera",
                        subtitle = "Bantu meluruskan teks & dokumen semasa menangkap gambar",
                        checked = settings.showCameraGrid,
                        onCheckedChange = onToggleCameraGrid
                    )
                    SettingsSwitchRow(
                        title = "Auto Simpan Foto Kamera ke Galeri",
                        subtitle = "Simpan tangkapan kamera biasa terus ke DCIM/DocScannerMY",
                        checked = settings.autoSaveToGallery,
                        onCheckedChange = onToggleAutoSaveGallery
                    )
                }
            }

            // 4. Kad Tema Paparan
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Tema Antara Muka",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        AppThemeMode.entries.forEach { mode ->
                            FilterChip(
                                selected = settings.themeMode == mode,
                                onClick = { onSelectTheme(mode) },
                                label = { Text(mode.label) }
                            )
                        }
                    }
                }
            }

            // 5. Kemas Kini Manual Aplikasi (In-App Updater)
            updaterSection()

            // 6. Kad Diagnostik & Log Ralat
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.BugReport,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "Log Ralat Tempatan",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Text(
                        text = "${errorLogSnapshot.entryCount} rekod • ${FormatUtils.formatFileSize(errorLogSnapshot.fileSizeBytes)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { showLogDialog = true },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Lihat Log")
                        }
                        FilledTonalButton(
                            onClick = onExportErrorLog,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(5.dp))
                            Text("Kongsi")
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }

    if (showLogDialog) {
        AlertDialog(
            onDismissRequest = { showLogDialog = false },
            title = { Text("Log Ralat (${errorLogSnapshot.entryCount})") },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    Text(
                        text = errorLogSnapshot.rawTextNewestFirst.ifBlank { "Tiada ralat direkodkan." },
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = FontFamily.Monospace
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showLogDialog = false }) {
                    Text("Tutup")
                }
            },
            dismissButton = {
                if (errorLogSnapshot.entryCount > 0) {
                    TextButton(
                        onClick = {
                            onClearErrorLog()
                            showLogDialog = false
                        }
                    ) {
                        Text("Kosongkan", color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        )
    }
}

@Composable
private fun SettingsSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
