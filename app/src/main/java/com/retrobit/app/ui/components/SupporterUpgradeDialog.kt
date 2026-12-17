package com.retrobit.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.retrobit.app.BuildConfig
import com.retrobit.app.R
import com.retrobit.app.ui.screens.BindPhonePadDialog

private val UpgradeGold = Color(0xFFFFD166)
private val UpgradeRose = Color(0xFFFF5E7E)
private val UpgradeViolet = Color(0xFF9B7BFF)

/**
 * Reusable Supporter Pack upgrade modal for Player, Touch Studio, Settings, and Live Preview banners.
 * Works on both touch devices and Android TV / gamepad navigation.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SupporterUpgradeDialog(
    supporterPrice: String?,
    featureHighlight: String? = null,
    onBuy: () -> Unit,
    onDismiss: () -> Unit,
    heroContent: (@Composable () -> Unit)? = null
) {
    val config = LocalConfiguration.current
    val locale = config.locales[0]
    // A 1080p TV dialog is only ~540dp tall, so cap the sheet and let the taller hero, the perks and
    // the purchase button scroll into view instead of running off the window edge.
    val sheetMaxHeight = (config.screenHeightDp - 32).dp
    val buyFocus = remember { FocusRequester() }
    val closeFocus = remember { FocusRequester() }
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        BindPhonePadDialog(onDismiss = onDismiss)
        RequestFocusOnWindowFocus(if (BuildConfig.PLAY_BILLING) buyFocus else closeFocus)
        Surface(
            modifier = Modifier
                .padding(horizontal = 20.dp)
                .widthIn(max = 660.dp)
                .fillMaxWidth()
                .heightIn(max = sheetMaxHeight),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            border = BorderStroke(
                1.5.dp,
                Brush.linearGradient(
                    listOf(
                        UpgradeViolet.copy(alpha = 0.7f),
                        UpgradeGold.copy(alpha = 0.55f),
                        UpgradeRose.copy(alpha = 0.7f)
                    )
                )
            ),
            tonalElevation = 8.dp
        ) {
            Column(
                Modifier
                    .padding(horizontal = 16.dp, vertical = 14.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        Modifier
                            .size(40.dp)
                            .background(
                                Brush.radialGradient(
                                    listOf(UpgradeRose.copy(alpha = 0.34f), Color.Transparent)
                                ),
                                RoundedCornerShape(14.dp)
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Rounded.Favorite,
                            contentDescription = null,
                            tint = UpgradeRose,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            stringResource(R.string.supporter_section),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (!featureHighlight.isNullOrBlank()) {
                            Text(
                                stringResource(R.string.supporter_perk_highlight, featureHighlight),
                                style = MaterialTheme.typography.labelSmall,
                                color = UpgradeGold,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = UpgradeViolet.copy(alpha = 0.2f),
                        border = BorderStroke(1.dp, UpgradeViolet.copy(alpha = 0.55f))
                    ) {
                        Row(
                            Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                tint = UpgradeGold,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                stringResource(R.string.supporter_badge),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                        }
                    }
                }

                heroContent?.invoke()

                Text(
                    stringResource(R.string.premium_preview_body),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    lineHeight = 16.sp
                )

                val perks = listOf(
                    Triple(Icons.Rounded.Image, stringResource(R.string.premium_perk_backdrops), UpgradeGold),
                    Triple(Icons.Rounded.Palette, stringResource(R.string.premium_perk_palettes), UpgradeViolet),
                    Triple(Icons.Rounded.AutoAwesome, stringResource(R.string.premium_perk_ambient), UpgradeRose),
                    Triple(Icons.Rounded.Star, stringResource(R.string.premium_perk_shaders), Color(0xFF4FC3F7)),
                    Triple(Icons.Rounded.SportsEsports, stringResource(R.string.premium_perk_skins), Color(0xFF66BB6A)),
                    Triple(Icons.Rounded.Save, stringResource(R.string.premium_perk_slots), Color(0xFFFFB74D))
                )
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    perks.chunked(3).forEach { rowPerks ->
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            rowPerks.forEach { (icon, label, tint) ->
                                UpgradePerkTile(
                                    icon = icon,
                                    label = label,
                                    tint = tint,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    listOf(
                        stringResource(R.string.premium_perk_worlds),
                        stringResource(R.string.premium_perk_logos),
                        stringResource(R.string.premium_perk_shelf),
                        stringResource(R.string.premium_perk_motion)
                    ).forEach { tag ->
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = UpgradeGold.copy(alpha = 0.1f),
                            border = BorderStroke(1.dp, UpgradeGold.copy(alpha = 0.28f))
                        ) {
                            Text(
                                tag,
                                style = MaterialTheme.typography.labelSmall,
                                fontSize = 9.5.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                }

                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        stringResource(R.string.premium_preview_caption).uppercase(locale),
                        style = MaterialTheme.typography.labelSmall,
                        fontSize = 9.5.sp,
                        color = UpgradeRose,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.6.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f).padding(end = 8.dp)
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextButton(
                            onClick = onDismiss,
                            modifier = Modifier
                                .focusRequester(closeFocus)
                                .tvFocus(RoundedCornerShape(12.dp), UpgradeViolet)
                        ) {
                            Text(stringResource(R.string.premium_preview_close))
                        }
                        if (BuildConfig.PLAY_BILLING) {
                            Spacer(Modifier.width(6.dp))
                            Button(
                                onClick = {
                                    onBuy()
                                    onDismiss()
                                },
                                modifier = Modifier
                                    .focusRequester(buyFocus)
                                    .tvFocus(RoundedCornerShape(14.dp), UpgradeGold),
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = UpgradeViolet,
                                    contentColor = Color.White
                                ),
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 9.dp)
                            ) {
                                Icon(
                                    Icons.Rounded.Favorite,
                                    contentDescription = null,
                                    tint = UpgradeGold,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(7.dp))
                                Text(
                                    supporterPrice?.let { stringResource(R.string.supporter_buy_price, it) }
                                        ?: stringResource(R.string.premium_preview_buy),
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun UpgradePerkTile(
    icon: ImageVector,
    label: String,
    tint: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = tint.copy(alpha = 0.1f),
        border = BorderStroke(1.dp, tint.copy(alpha = 0.3f))
    ) {
        Row(
            Modifier.padding(horizontal = 8.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(15.dp))
            Text(
                label,
                style = MaterialTheme.typography.labelSmall,
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                lineHeight = 12.sp
            )
        }
    }
}
