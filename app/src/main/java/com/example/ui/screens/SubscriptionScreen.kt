package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.OpenInBrowser
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.WorkspacePremium
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.model.KhizrSubscriptionCatalog
import com.example.ui.KhizrUiState
import com.example.ui.components.KhizrGlassCard
import com.example.ui.components.KhizrTopBar
import com.example.ui.theme.LocalKhizrTheme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SubscriptionScreen(
    uiState: KhizrUiState,
    onRefreshEntitlement: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)
    val theme = LocalKhizrTheme.current
    val context = LocalContext.current
    val ent = uiState.entitlementState
    val dateFmt = SimpleDateFormat("dd MMM yyyy", Locale.getDefault())

    val statusColor = when {
        ent.isOwner || ent.isLifetime || ent.status == "LIFETIME_ACTIVE" || ent.status == "OWNER_ACTIVE" -> theme.secondaryAccent
        ent.isExpired -> theme.errorColor
        ent.premiumThemesUnlocked -> theme.successColor
        else -> theme.primaryAccent
    }

    val openPricingWeb: () -> Unit = {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(KhizrSubscriptionCatalog.CHEEMAAITECH_PRICING_URL))
        runCatching { context.startActivity(intent) }
        Unit
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp)
                .verticalScroll(rememberScrollState())
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            KhizrTopBar(
                title = "Subscription & Plans",
                subtitle = "Server-Verified Account Entitlements & CheemaAiTech Sync",
                onBack = onBack,
                trailingContent = {
                    IconButton(
                        onClick = onRefreshEntitlement,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("subscription_refresh_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "Refresh subscription sync",
                            tint = theme.primaryAccent
                        )
                    }
                }
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Active Account Status Card
                KhizrGlassCard(highlighted = true, accentGold = ent.isLifetime || ent.premiumThemesUnlocked, modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(Icons.Rounded.WorkspacePremium, contentDescription = null, tint = statusColor)
                                Column {
                                    Text(
                                        text = "Active Plan: ${ent.planCode}",
                                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                        color = theme.textPrimary
                                    )
                                    Text(
                                        text = "Source: ${ent.source}" + if (ent.isOfflineFallback) " (Offline Cached)" else "",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = theme.textMuted
                                    )
                                }
                            }
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = statusColor.copy(alpha = 0.16f),
                                border = BorderStroke(1.dp, statusColor.copy(alpha = 0.6f))
                            ) {
                                Text(
                                    text = ent.status,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = statusColor,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }

                        if (ent.purchasedAtMillis != null) {
                            Text(
                                text = "Activated: ${dateFmt.format(Date(ent.purchasedAtMillis))}",
                                style = MaterialTheme.typography.bodySmall,
                                color = theme.textSecondary
                            )
                        }
                        val statusLabel = when {
                            ent.isOwner -> "Validity: Permanent Owner Access (All 9 themes • Unlimited credits • No expiry)"
                            ent.isSuspendedOrPastDue -> "Validity: ${ent.status} — AI themes & subscription paused until resolved"
                            ent.isLifetime -> "Validity: Permanent Founder License (Never expires • Credit renewal pending approval)"
                            ent.isExpired -> "Validity: Expired — Paid plan required to restore full access"
                            ent.expiresAtMillis != null -> "Expires: ${dateFmt.format(Date(ent.expiresAtMillis))}"
                            !ent.hasActivePaidPlan -> "Validity: Paid subscription required (No free customer plan)"
                            else -> "Validity: Active Paid Plan"
                        }
                        Text(
                            text = statusLabel,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (ent.isExpired || ent.isSuspendedOrPastDue || !ent.hasActivePaidPlan) theme.errorColor else theme.textPrimary
                        )

                        if (ent.aiOperationsPaused) {
                            Surface(
                                shape = theme.tileShape,
                                color = theme.errorContainerColor.copy(alpha = 0.90f),
                                border = BorderStroke(1.dp, theme.errorColor),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("subscription_ai_paused_banner")
                            ) {
                                Text(
                                    text = ent.aiPauseReason.orEmpty(),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = theme.textPrimary,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Icon(Icons.Rounded.Devices, contentDescription = null, tint = theme.primaryAccent, modifier = Modifier.size(16.dp))
                                Text(
                                    text = "Synced Devices: ${ent.activeDeviceCount} / ${ent.maxDevices}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = theme.textSecondary
                                )
                            }
                            val creditsText = when {
                                ent.isOwner || ent.isUnlimitedCredits -> "Credits: Unlimited (Owner)"
                                ent.remainingCredits != null && ent.usageLimit != null ->
                                    "Credits: ${ent.remainingCredits} left (${ent.usageUsed}/${ent.usageLimit})"
                                ent.isLifetime -> "Credits: Renewal policy pending"
                                else -> "Credits: Pending approval"
                            }
                            Text(
                                text = creditsText,
                                style = MaterialTheme.typography.labelMedium,
                                color = when {
                                    ent.aiOperationsPaused -> theme.errorColor
                                    ent.isOwner || ent.isUnlimitedCredits -> theme.secondaryAccent
                                    else -> theme.primaryAccent
                                }
                            )
                        }

                        val creditLimit = ent.usageLimit
                        if (!ent.isOwner && !ent.isUnlimitedCredits && creditLimit != null && creditLimit > 0) {
                            val progress = (ent.usageUsed.toFloat() / creditLimit.toFloat()).coerceIn(0f, 1f)
                            LinearProgressIndicator(
                                progress = { progress },
                                color = if (ent.aiOperationsPaused) theme.errorColor else statusColor,
                                trackColor = theme.surfaceContainer,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = openPricingWeb,
                                shape = theme.buttonShape,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = theme.secondaryAccent,
                                    contentColor = theme.onSecondaryAccent
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("subscription_open_cheemaaitech_button")
                            ) {
                                Icon(Icons.Rounded.OpenInBrowser, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("CheemaAiTech Plans")
                            }
                            OutlinedButton(
                                onClick = onRefreshEntitlement,
                                shape = theme.buttonShape,
                                border = BorderStroke(1.dp, theme.primaryAccent),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("subscription_sync_now_button")
                            ) {
                                Text("Sync Now", color = theme.primaryAccent)
                            }
                        }

                        Text(
                            text = "Security Guarantee: Owner access, subscriptions, and credit balances are verified read-only from Firestore (/config/owner, /entitlements, /subscriptions, /credit_wallets). Client code can never edit plans or credits. Payment provider selection, top-up checkout, customer credit allowances, and Lifetime renewal policy remain pending approval.",
                            style = MaterialTheme.typography.labelSmall,
                            color = theme.textMuted
                        )
                    }
                }

                // Catalog Plan Cards
                KhizrSubscriptionCatalog.plans.forEach { plan ->
                    val isCurrent = ent.planCode.equals(plan.code, ignoreCase = true)
                    KhizrGlassCard(
                        highlighted = isCurrent || plan.code == "LIFETIME",
                        accentGold = plan.code == "LIFETIME",
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("subscription_plan_${plan.code}")
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(
                                        text = plan.title,
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                        color = theme.textPrimary
                                    )
                                    Text(
                                        text = plan.billingCycleLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = theme.textMuted
                                    )
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        text = plan.priceUsdLabel,
                                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                                        color = if (plan.code == "LIFETIME") theme.secondaryAccent else theme.primaryAccent
                                    )
                                    val badge = if (isCurrent) "ACTIVE" else plan.badge
                                    if (!badge.isNullOrBlank()) {
                                        Text(
                                            text = badge,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (isCurrent) theme.successColor else theme.secondaryAccent
                                        )
                                    }
                                }
                            }
                            HorizontalDivider(color = theme.borderSubtle)
                            plan.highlights.forEach { bullet ->
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.CheckCircle,
                                        contentDescription = null,
                                        tint = if (isCurrent) theme.successColor else theme.primaryAccent,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = bullet,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = theme.textSecondary
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
