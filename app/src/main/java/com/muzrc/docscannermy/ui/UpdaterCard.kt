package com.muzrc.docscannermy.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.InstallMobile
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.muzrc.docscannermy.BuildConfig
import com.muzrc.docscannermy.data.FormatUtils
import com.muzrc.docscannermy.ui.theme.DocScannerColors
import com.muzrc.docscannermy.updater.CachedApkInfo
import com.muzrc.docscannermy.updater.RemoteUpdateInfo
import com.muzrc.docscannermy.updater.UpdateCheckResult
import com.muzrc.docscannermy.updater.UpdateDownloadState

@Composable
fun UpdaterCard(
    isChecking: Boolean,
    checkResult: UpdateCheckResult?,
    downloadState: UpdateDownloadState,
    cachedApk: CachedApkInfo?,
    onCheckUpdate: () -> Unit,
    onStartDownload: (RemoteUpdateInfo) -> Unit,
    onCancelDownload: () -> Unit,
    onInstallApkPath: (String) -> Unit
) {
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
                        imageVector = Icons.Rounded.SystemUpdate,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "Kemas Kini Aplikasi",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }

                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant
                ) {
                    Text(
                        text = "v${BuildConfig.VERSION_NAME}",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            Text(
                text = "Semak kemas kini secara manual daripada GitHub Releases. Muat turun berjalan di latar belakang walaupun skrin dimatikan dan terus memasang selepas selesai.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            when (downloadState) {
                is UpdateDownloadState.Downloading -> {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        val pct = if (downloadState.totalBytes > 0L) {
                            (downloadState.progressFraction * 100f).toInt()
                        } else {
                            -1
                        }
                        Text(
                            text = if (pct >= 0) {
                                "Memuat turun v${downloadState.versionName} • $pct% (${FormatUtils.formatFileSize(downloadState.downloadedBytes)} / ${FormatUtils.formatFileSize(downloadState.totalBytes)})"
                            } else {
                                "Memuat turun v${downloadState.versionName} • ${FormatUtils.formatFileSize(downloadState.downloadedBytes)}"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        if (downloadState.totalBytes > 0L) {
                            LinearProgressIndicator(
                                progress = { downloadState.progressFraction },
                                modifier = Modifier.fillMaxWidth()
                            )
                        } else {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        }
                        Text(
                            text = "Muat turun kekal berjalan walaupun skrin telefon dimatikan.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedButton(
                            onClick = onCancelDownload,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Rounded.Cancel, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Batal Muat Turun")
                        }
                    }
                }

                is UpdateDownloadState.Verifying -> {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        Text(
                            text = "Mengesahkan integriti APK v${downloadState.versionName}...",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }

                is UpdateDownloadState.ReadyToInstall -> {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = DocScannerColors.EmeraldOk.copy(alpha = 0.16f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "APK v${downloadState.versionName} sedia dipasang (${FormatUtils.formatFileSize(downloadState.apkSizeBytes)})",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = DocScannerColors.EmeraldOk
                            )
                            Button(
                                onClick = { onInstallApkPath(downloadState.apkPath) },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Rounded.InstallMobile, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Pasang Sekarang")
                            }
                        }
                    }
                }

                is UpdateDownloadState.Failed -> {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = DocScannerColors.RedAlert.copy(alpha = 0.14f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = downloadState.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }

                UpdateDownloadState.Idle -> Unit
            }

            when (checkResult) {
                is UpdateCheckResult.UpdateAvailable -> {
                    val info = checkResult.info
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            val sizeSuffix = if (info.expectedSizeBytes > 0L) {
                                " • ${FormatUtils.formatFileSize(info.expectedSizeBytes)}"
                            } else {
                                ""
                            }
                            Text(
                                text = "Versi Baharu Tersedia: v${info.versionName}$sizeSuffix",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            if (info.releaseNotes.isNotBlank()) {
                                Text(
                                    text = info.releaseNotes,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            if (downloadState !is UpdateDownloadState.Downloading &&
                                downloadState !is UpdateDownloadState.Verifying
                            ) {
                                Button(
                                    onClick = { onStartDownload(info) },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(Icons.Rounded.CloudDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Muat Turun & Pasang v${info.versionName}")
                                }
                            }
                        }
                    }
                }

                is UpdateCheckResult.UpToDate -> {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = DocScannerColors.EmeraldOk.copy(alpha = 0.14f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                tint = DocScannerColors.EmeraldOk,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "DocScannerMY sudah terkini (v${checkResult.currentVersion}, Build ${checkResult.currentCode}).",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }

                is UpdateCheckResult.Error -> {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = DocScannerColors.AmberWarn.copy(alpha = 0.16f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = checkResult.message,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }

                null -> Unit
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilledTonalButton(
                    onClick = onCheckUpdate,
                    enabled = !isChecking && downloadState !is UpdateDownloadState.Downloading,
                    modifier = Modifier.weight(1f)
                ) {
                    if (isChecking) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Menyemak...")
                    } else {
                        Icon(Icons.Rounded.SystemUpdate, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Semak Kemaskini")
                    }
                }

                if (cachedApk != null && downloadState !is UpdateDownloadState.Downloading &&
                    downloadState !is UpdateDownloadState.ReadyToInstall
                ) {
                    OutlinedButton(
                        onClick = { onInstallApkPath(cachedApk.filePath) },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.InstallMobile, contentDescription = null, modifier = Modifier.size(17.dp))
                        Spacer(modifier = Modifier.width(5.dp))
                        Text("Pasang APK", maxLines = 1)
                    }
                }
            }
        }
    }
}
