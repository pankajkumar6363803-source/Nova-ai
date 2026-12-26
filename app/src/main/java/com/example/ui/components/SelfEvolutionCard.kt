package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Healing
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.R
import com.example.data.autonomy.AutoHealReport
import com.example.data.autonomy.OtaReleaseInfo
import com.example.ui.theme.ErrorNeon
import com.example.ui.theme.LocalNeonAccent
import com.example.ui.theme.NeonAmber
import com.example.ui.theme.NeonEmerald
import com.example.ui.theme.ObsidianDeep
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import java.util.Locale

@Composable
fun SelfEvolutionCard(
    lastCrash: Pair<String, String>?,
    recentIssues: List<String>,
    autoHealReport: AutoHealReport?,
    isAutoHealing: Boolean,
    githubRepoSlug: String,
    otaRelease: OtaReleaseInfo?,
    otaError: String?,
    isCheckingOta: Boolean,
    onRunAutoHeal: () -> Unit,
    onDiagnoseCrashInStudio: () -> Unit,
    onDismissCrash: () -> Unit,
    onClearIssues: () -> Unit,
    onCheckOtaUpgrade: (String) -> Unit,
    onOpenOtaUrl: (String) -> Unit
) {
    val accent = LocalNeonAccent.current
    var repoDraft by remember(githubRepoSlug) { mutableStateOf(githubRepoSlug) }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = accent.primary,
        unfocusedBorderColor = Color.White.copy(alpha = 0.25f),
        focusedTextColor = TextPrimary,
        unfocusedTextColor = TextPrimary,
        focusedLabelColor = accent.primary,
        unfocusedLabelColor = TextSecondary
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 680.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        SectionHeader(title = "Autonomous Self-Heal & OTA Upgrade")

        GlassCard(
            modifier = Modifier.fillMaxWidth(),
            accentBorder = if (lastCrash != null) ErrorNeon else NeonEmerald
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "Nova khud se apna name, theme, voice, shortcuts aur Mini-Apps badal sakta hai, aur errors/cache auto-heal karta hai. Native APK updates GitHub Releases ke through safe install hote hain (v${BuildConfig.VERSION_NAME}).",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )

                // Captured Fatal Crash Card + AI Code Studio Patch Trigger
                if (lastCrash != null) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(ErrorNeon.copy(alpha = 0.12f))
                            .border(1.dp, ErrorNeon.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Rounded.BugReport, contentDescription = null, tint = ErrorNeon, modifier = Modifier.size(18.dp))
                            Text(
                                text = "Crash Captured (${lastCrash.first})",
                                style = MaterialTheme.typography.titleSmall,
                                color = ErrorNeon
                            )
                        }
                        Text(
                            text = lastCrash.second.lineSequence().take(4).joinToString("\n"),
                            style = MaterialTheme.typography.labelSmall,
                            color = TextPrimary,
                            maxLines = 4,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            GlassPill(
                                selected = true,
                                accentColor = accent.primary,
                                onClick = onDiagnoseCrashInStudio,
                                modifier = Modifier.testTag("fix_crash_studio_button")
                            ) {
                                Icon(Icons.Rounded.AutoFixHigh, contentDescription = null, tint = accent.primary, modifier = Modifier.size(15.dp))
                                Text("Fix in Code Studio", style = MaterialTheme.typography.labelMedium, color = TextPrimary)
                            }
                            TextButton(onClick = onDismissCrash) {
                                Text("Dismiss", color = TextSecondary)
                            }
                        }
                    }
                }

                // Auto-Heal Action Button
                Button(
                    onClick = onRunAutoHeal,
                    enabled = !isAutoHealing,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = NeonEmerald,
                        contentColor = ObsidianDeep
                    ),
                    shape = CircleShape,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("auto_heal_button")
                ) {
                    if (isAutoHealing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = ObsidianDeep
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Healing,
                            contentDescription = stringResource(R.string.cd_auto_heal),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Spacer(Modifier.size(6.dp))
                    Text(
                        text = if (isAutoHealing) "Healing & Re-warming AI…" else "Auto-Heal Errors Now",
                        style = MaterialTheme.typography.labelLarge
                    )
                }

                autoHealReport?.let { report ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(NeonEmerald.copy(alpha = 0.1f))
                            .border(1.dp, NeonEmerald.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "Auto-Heal Completed (${report.fixedCount} checks repaired)",
                            style = MaterialTheme.typography.titleSmall,
                            color = NeonEmerald
                        )
                        Text(
                            text = report.summary,
                            style = MaterialTheme.typography.bodySmall,
                            color = TextPrimary
                        )
                    }
                }

                if (recentIssues.isNotEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color.White.copy(alpha = 0.05f))
                            .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(14.dp))
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Recent Auto-Logged Issues (${recentIssues.size})",
                                style = MaterialTheme.typography.labelMedium,
                                color = NeonAmber
                            )
                            TextButton(onClick = onClearIssues) {
                                Text("Clear", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                            }
                        }
                        recentIssues.take(4).forEach { line ->
                            Text(
                                text = line,
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                // GitHub Releases OTA Upgrade Checker
                OutlinedTextField(
                    value = repoDraft,
                    onValueChange = { repoDraft = it },
                    label = { Text("GitHub Release Repo (owner/repo)") },
                    singleLine = true,
                    colors = fieldColors,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("github_repo_input")
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    GlassPill(
                        selected = true,
                        accentColor = accent.primary,
                        onClick = { onCheckOtaUpgrade(repoDraft) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("check_ota_upgrade_button")
                    ) {
                        if (isCheckingOta) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(14.dp),
                                strokeWidth = 2.dp,
                                color = accent.primary
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.SystemUpdate,
                                contentDescription = stringResource(R.string.cd_check_upgrade),
                                tint = accent.primary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        Text(
                            text = if (isCheckingOta) "Checking…" else "Check APK Upgrade",
                            style = MaterialTheme.typography.labelMedium,
                            color = TextPrimary,
                            maxLines = 1
                        )
                    }

                    otaRelease?.let { rel ->
                        val targetUrl = rel.apkDownloadUrl ?: rel.htmlUrl
                        GlassPill(
                            selected = true,
                            accentColor = NeonEmerald,
                            onClick = { onOpenOtaUrl(targetUrl) },
                            modifier = Modifier.testTag("download_ota_apk_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Download,
                                contentDescription = "Download APK",
                                tint = NeonEmerald,
                                modifier = Modifier.size(16.dp)
                            )
                            Text("Get APK", style = MaterialTheme.typography.labelMedium, color = TextPrimary)
                        }
                    }
                }

                otaRelease?.let { rel ->
                    val sizeText = rel.apkSizeMb?.let { String.format(Locale.US, " · %.1f MB", it) }.orEmpty()
                    Text(
                        text = "Latest Release: ${rel.releaseTitle} (${rel.tagName})$sizeText · ${rel.publishedAt}",
                        style = MaterialTheme.typography.bodySmall,
                        color = NeonEmerald
                    )
                }

                if (!otaError.isNullOrBlank()) {
                    Text(
                        text = otaError,
                        style = MaterialTheme.typography.bodySmall,
                        color = ErrorNeon
                    )
                }
            }
        }
    }
}
