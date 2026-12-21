package com.retrobit.app.ui.screens

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.text.format.DateUtils
import androidx.annotation.DrawableRes
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AllInclusive
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.retrobit.app.AppViewModel
import com.retrobit.app.BuildConfig
import com.retrobit.app.R
import com.retrobit.app.billing.ArcadePrice
import com.retrobit.app.billing.ArcadeProducts
import com.retrobit.app.data.ArcadeWalletRepository
import com.retrobit.app.data.ArcadeWalletState
import com.retrobit.app.data.DeviceClass
import com.retrobit.app.data.UiEffect
import com.retrobit.app.ui.components.LocalPadUse
import com.retrobit.app.ui.components.LocalUiEffects
import com.retrobit.app.ui.components.orionSpringPress
import com.retrobit.app.ui.components.tvFocus
import com.retrobit.app.ui.theme.TechFont
import kotlinx.coroutines.delay
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.NumberFormat
import java.util.Currency
import java.util.Locale

private val GoldLight = Color(0xFFFFF1A8)
private val GoldMid = Color(0xFFFBBF24)
private val GoldDeep = Color(0xFFD97706)
private val GoldRim = Color(0xFF78350F)

private fun Context.findActivity(): Activity? {
    var current: Context? = this
    while (current is ContextWrapper) {
        if (current is Activity) return current
        current = current.baseContext
    }
    return current as? Activity
}

/**
 * Custom Canvas 3D golden Arcade Jeton coin — crisp at any DPI with zero bitmap overhead.
 */
@Composable
fun ArcadeCoinIcon(
    size: Dp = 20.dp,
    modifier: Modifier = Modifier
) {
    Canvas(modifier.size(size)) {
        val r = this.size.minDimension / 2f
        val c = Offset(this.size.width / 2f, this.size.height / 2f)
        // Outer metallic rim
        drawCircle(
            brush = Brush.linearGradient(
                listOf(GoldLight, GoldMid, GoldDeep, GoldRim),
                start = Offset(0f, 0f),
                end = Offset(this.size.width, this.size.height)
            ),
            radius = r,
            center = c
        )
        // Recessed inner face
        drawCircle(
            brush = Brush.radialGradient(
                listOf(GoldLight, GoldMid, GoldDeep),
                center = Offset(c.x - r * 0.2f, c.y - r * 0.25f),
                radius = r * 0.95f
            ),
            radius = r * 0.78f,
            center = c
        )
        drawCircle(
            color = GoldRim.copy(alpha = 0.55f),
            radius = r * 0.78f,
            center = c,
            style = Stroke(width = (r * 0.12f).coerceAtLeast(1f))
        )
        // Iconic 4-point arcade star in the center
        val star = Path().apply {
            val outer = r * 0.48f
            val inner = r * 0.18f
            moveTo(c.x, c.y - outer)
            lineTo(c.x + inner, c.y - inner)
            lineTo(c.x + outer, c.y)
            lineTo(c.x + inner, c.y + inner)
            lineTo(c.x, c.y + outer)
            lineTo(c.x - inner, c.y + inner)
            lineTo(c.x - outer, c.y)
            lineTo(c.x - inner, c.y - inner)
            close()
        }
        drawPath(star, Color(0xFFFFFBEB))
    }
}

/**
 * Sleek glowing Arcade Jeton balance pill for top bars (SystemsScreen, Online Catalog, Detail).
 * One tap/click opens the Supercell-style Retro Arcade Shop.
 */
@Composable
fun ArcadeWalletPill(
    wallet: ArcadeWalletState,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false
) {
    val unlimited = wallet.hasUnlimitedPass
    val shape = RoundedCornerShape(50)
    val padUse = LocalPadUse.current
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val borderBrush = if (unlimited) {
        Brush.horizontalGradient(listOf(Color(0xFF38BDF8), GoldMid, Color(0xFF38BDF8)))
    } else {
        Brush.horizontalGradient(listOf(GoldLight, GoldMid, GoldDeep))
    }
    val bgBrush = if (unlimited) {
        Brush.horizontalGradient(listOf(Color(0xFF0D2A4A), Color(0xFF192447)))
    } else {
        Brush.horizontalGradient(listOf(Color(0xFF2B1F0A), Color(0xFF1A140A)))
    }
    Row(
        modifier = modifier
            .then(if (padUse) Modifier.focusProperties { canFocus = true } else Modifier)
            .orionSpringPress(interaction, allowFocusLift = true)
            .clip(shape)
            .background(bgBrush)
            .border(if (focused) 2.5.dp else 1.5.dp, borderBrush, shape)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .padding(horizontal = if (compact) 8.dp else 12.dp, vertical = if (compact) 5.dp else 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (unlimited) {
            Icon(
                Icons.Rounded.AllInclusive,
                contentDescription = null,
                tint = Color(0xFF38BDF8),
                modifier = Modifier.size(if (compact) 16.dp else 18.dp)
            )
            Text(
                stringResource(R.string.arcade_tokens_unlimited),
                fontFamily = TechFont,
                fontWeight = FontWeight.ExtraBold,
                fontSize = if (compact) 10.sp else 11.sp,
                color = GoldLight,
                maxLines = 1,
                softWrap = false
            )
        } else {
            ArcadeCoinIcon(size = if (compact) 16.dp else 19.dp)
            Text(
                if (compact) wallet.tokens.toString()
                else stringResource(R.string.arcade_tokens_balance, wallet.tokens),
                fontFamily = TechFont,
                fontWeight = FontWeight.ExtraBold,
                fontSize = if (compact) 11.sp else 12.sp,
                color = GoldLight,
                maxLines = 1,
                softWrap = false
            )
            Box(
                Modifier
                    .size(if (compact) 15.dp else 17.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF22C55E)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    "+",
                    color = Color.White,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 11.sp,
                    lineHeight = 11.sp
                )
            }
        }
    }
}

private val Cyan = Color(0xFF54E5FF)
private val Ruby = Color(0xFFFF6D91)
private val Emerald = Color(0xFF6AEEAA)
private val OfferShape = RoundedCornerShape(22.dp)
private val ActionShape = RoundedCornerShape(13.dp)

private fun examplePrice(product: String, turkish: Boolean): ArcadePrice {
    val cents = when (product) {
        ArcadeProducts.OFFER_YEARLY -> if (turkish) 39_999 else 1_499
        ArcadeProducts.OFFER_MONTHLY -> if (turkish) 6_999 else 299
        ArcadeProducts.SUPPORTER_PACK -> if (turkish) 9_999 else 499
        ArcadeProducts.TOKENS_25 -> if (turkish) 4_999 else 199
        ArcadeProducts.TOKENS_100 -> if (turkish) 12_999 else 499
        ArcadeProducts.TOKENS_300 -> if (turkish) 27_999 else 999
        else -> error("Unknown shop product: $product")
    }
    val code = if (turkish) "TRY" else "USD"
    val amount = cents * 10_000L
    val formatted = formatCurrency(BigDecimal.valueOf(amount, 6), code, if (turkish) Turkish else Locale.US)
    return ArcadePrice(formatted, amount, code)
}

private val Turkish = Locale.forLanguageTag("tr-TR")

private fun formatCurrency(amount: BigDecimal, code: String, locale: Locale): String {
    val currency = Currency.getInstance(code)
    return NumberFormat.getCurrencyInstance(locale).apply {
        this.currency = currency
        val digits = currency.defaultFractionDigits.coerceAtLeast(0)
        minimumFractionDigits = digits
        maximumFractionDigits = digits
    }.format(amount)
}

@Composable
fun ArcadeShopScreen(vm: AppViewModel, onClose: () -> Unit) {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val constrained = remember(context) { DeviceClass.isConstrained(context) }
    val walletState = vm.arcadeWallet.collectAsStateWithLifecycle()
    val settingsState = vm.settings.collectAsStateWithLifecycle()
    val settingsLoaded = vm.settingsLoaded.collectAsStateWithLifecycle()
    val prices by vm.arcadePrices.collectAsStateWithLifecycle()
    val isTr by vm.isTr.collectAsStateWithLifecycle()
    val wallet = walletState.value
    val settings = settingsState.value
    val reducedMotion = settings.reducedMotion
    val padUse = LocalPadUse.current
    val closeFocus = remember { FocusRequester() }
    val clock = rememberShopClock(enabled = !reducedMotion)
    val colors = MaterialTheme.colorScheme
    val previewPrices = BuildConfig.PLAY_BILLING && prices.size < 6

    LaunchedEffect(vm) { vm.refreshArcadeStore() }
    fun buy(product: String) {
        activity?.let { vm.buyArcadeProduct(it, product) }
    }

    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        BindPhonePadDialog(onDismiss = onClose)
        Box(
            Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 8.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                modifier = Modifier.widthIn(max = 1152.dp).fillMaxWidth().fillMaxHeight(),
                shape = OfferShape,
                color = colors.surface,
                border = BorderStroke(1.dp, colors.outlineVariant)
            ) {
                BoxWithConstraints(Modifier.fillMaxSize()) {
                    val wide = maxWidth >= 600.dp
                    val fontScale = LocalDensity.current.fontScale.coerceAtLeast(1f)
                    val gap = if (wide) 12.dp else 8.dp
                    val supporterArtSize = if (wide) 72.dp else 56.dp
                    Column(
                        Modifier.fillMaxSize()
                            .padding(horizontal = if (wide) 16.dp else 8.dp, vertical = gap),
                        verticalArrangement = Arrangement.spacedBy(gap)
                    ) {
                        Row(
                            Modifier.fillMaxWidth().background(colors.surfaceContainer, ActionShape).padding(start = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            WalletHeader(wallet, clock, !reducedMotion, vm::restoreArcadePurchases, Modifier.weight(1f))
                            IconButton(
                                onClick = onClose,
                                modifier = Modifier.focusRequester(closeFocus).tvFocus(ActionShape, scaleOnFocus = false)
                            ) {
                                Icon(Icons.Rounded.Close, stringResource(R.string.catalog_close))
                            }
                        }
                        LaunchedEffect(padUse) { if (padUse) closeFocus.requestFocus() }

                        Column(
                            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())
                                .padding(bottom = gap),
                            verticalArrangement = Arrangement.spacedBy(gap)
                        ) {
                            CloudPassHeading(wallet.hasUnlimitedPass, previewPrices)
                            CloudPassOffers(
                                wide, wallet.hasUnlimitedPass, isTr, prices, clock, ::buy,
                                Modifier.height((if (wide) 166.dp else 204.dp) * fontScale)
                            )
                            Column {
                                ShopHeading(stringResource(R.string.arcade_packs_section))
                                Text(
                                    stringResource(R.string.arcade_rules_strip),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.onSurfaceVariant
                                )
                            }
                            TokenOffers(wide, isTr, prices, clock, ::buy, fontScale)
                            if (BuildConfig.SUPPORTER_TEST_UNLOCK) {
                                ShopTestControls(wallet.hasUnlimitedPass, vm)
                            }
                            SupporterOffer(
                                artSize = supporterArtSize,
                                wide = wide,
                                isTr = isTr,
                                purchased = settings.supporterPackPurchased,
                                includedWithPass = settings.supporterViaCloudPass,
                                price = prices[ArcadeProducts.SUPPORTER_PACK],
                                clock = clock,
                                onBuy = { buy(ArcadeProducts.SUPPORTER_PACK) }
                            )
                        }
                    }
                    ShopCelebration(walletState, settingsState, settingsLoaded, constrained, reducedMotion)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WalletHeader(
    wallet: ArcadeWalletState,
    clock: State<Float>?,
    animateBalance: Boolean,
    onRestore: () -> Unit,
    modifier: Modifier
) {
    FlowRow(
        modifier,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        val nudge = rememberWalletNudge(wallet.tokens, wallet.loaded, animateBalance)
        Row(
            Modifier.align(Alignment.CenterVertically).graphicsLayer {
                scaleX = nudge.value
                scaleY = nudge.value
            }.clip(CircleShape)
                .background(Color(0xFF302009))
                .border(1.dp, GoldMid, CircleShape)
                .metallicShimmer(clock, GoldLight)
                .padding(horizontal = 8.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ArcadeCoinIcon(19.dp)
            Text(
                stringResource(R.string.arcade_tokens_balance, wallet.tokens),
                color = GoldLight,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.ExtraBold,
                fontFamily = TechFont
            )
        }
        DailyRefillPill(wallet, Modifier.align(Alignment.CenterVertically))
        if (BuildConfig.PLAY_BILLING) {
            OutlinedButton(
                onRestore, Modifier.align(Alignment.CenterVertically).tvFocus(ActionShape, scaleOnFocus = false),
                shape = ActionShape
            ) {
                Icon(Icons.Rounded.Refresh, null, Modifier.size(17.dp))
                Text(stringResource(R.string.arcade_restore_purchases), Modifier.padding(start = 7.dp))
            }
        }
    }
}

@Composable
private fun DailyRefillPill(wallet: ArcadeWalletState, modifier: Modifier) {
    val cap = ArcadeWalletRepository.DAILY_REFILL_CAP
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(wallet.nextRefillEpochMs, wallet.tokens < cap) {
        now = System.currentTimeMillis()
        while (wallet.tokens < cap && now < wallet.nextRefillEpochMs) {
            delay(30_000)
            now = System.currentTimeMillis()
        }
    }
    val text = when {
        wallet.tokens >= cap -> stringResource(R.string.arcade_daily_refill_full)
        wallet.nextRefillEpochMs > now -> stringResource(
            R.string.arcade_daily_refill_timer,
            DateUtils.formatElapsedTime((wallet.nextRefillEpochMs - now) / 1_000)
        )
        else -> stringResource(R.string.arcade_daily_refill_ready)
    }
    Surface(modifier, shape = ActionShape, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
        Column(Modifier.padding(horizontal = 8.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(text, style = MaterialTheme.typography.labelSmall)
            LinearProgressIndicator(
                progress = { (wallet.tokens.toFloat() / cap).coerceIn(0f, 1f) },
                modifier = Modifier.size(width = 112.dp, height = 4.dp)
            )
        }
    }
}

@Composable
private fun CloudPassHeading(active: Boolean, previewPrices: Boolean) {
    val uriHandler = LocalUriHandler.current
    val packageName = LocalContext.current.packageName
    Column {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ShopHeading(stringResource(R.string.arcade_pass_section), Modifier.weight(1f))
            if (active && BuildConfig.PLAY_BILLING) {
                TextButton(
                    onClick = {
                        runCatching {
                            uriHandler.openUri(
                                "https://play.google.com/store/account/subscriptions?sku=${ArcadeProducts.CLOUD_PASS_SUB}&package=$packageName"
                            )
                        }
                    },
                    modifier = Modifier.tvFocus(ActionShape, scaleOnFocus = false)
                ) { Text(stringResource(R.string.arcade_manage_pass), style = MaterialTheme.typography.labelSmall) }
            }
        }
        Text(
            stringResource(if (active) R.string.arcade_pass_active_banner else R.string.arcade_pass_desc),
            style = MaterialTheme.typography.labelMedium
        )
        Text(
            stringResource(R.string.arcade_sub_disclosure),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (previewPrices) {
            Text(
                stringResource(R.string.arcade_example_price_notice),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun CloudPassOffers(
    wide: Boolean,
    active: Boolean,
    isTr: Boolean,
    prices: Map<String, ArcadePrice>,
    clock: State<Float>?,
    onBuy: (String) -> Unit,
    modifier: Modifier
) {
    val yearly = prices[ArcadeProducts.OFFER_YEARLY]
    val monthly = prices[ArcadeProducts.OFFER_MONTHLY]
    val yearlyPrice = yearly ?: examplePrice(ArcadeProducts.OFFER_YEARLY, isTr)
    val monthlyPrice = monthly ?: examplePrice(ArcadeProducts.OFFER_MONTHLY, isTr)
    val locale = if (yearly != null) LocalConfiguration.current.locales[0] else if (isTr) Turkish else Locale.US
    val monthlyEquivalent = remember(yearlyPrice, locale) {
        val amount = BigDecimal.valueOf(yearlyPrice.amountMicros, 6)
            .divide(BigDecimal.valueOf(12), 6, RoundingMode.HALF_UP)
        formatCurrency(amount, yearlyPrice.currencyCode, locale)
    }
    val comparable = (yearly == null) == (monthly == null) &&
        yearlyPrice.currencyCode == monthlyPrice.currencyCode && monthlyPrice.amountMicros > 0
    val savings = if (comparable) {
        ((1 - yearlyPrice.amountMicros / (12.0 * monthlyPrice.amountMicros)) * 100).toInt()
    } else 0

    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        val cardModifier = Modifier.weight(1f).fillMaxHeight()
        PassOffer(
            wide = wide,
            title = stringResource(R.string.arcade_pass_yearly_title),
            artwork = R.drawable.shop_pack_cloud_yearly,
            accent = GoldMid,
            priceLabel = stringResource(R.string.arcade_yearly_price, yearlyPrice.formatted),
            enabled = yearly != null && !active,
            example = yearly == null,
            clock = clock,
            savingsBadge = if (savings > 0) stringResource(R.string.arcade_badge_best_value, savings) else null,
            monthlyAnchor = stringResource(R.string.arcade_monthly_equivalent, monthlyEquivalent),
            onBuy = { onBuy(ArcadeProducts.OFFER_YEARLY) },
            modifier = cardModifier
        )
        PassOffer(
            wide = wide,
            title = stringResource(R.string.arcade_pass_monthly_title),
            artwork = R.drawable.shop_pack_cloud_monthly,
            accent = Cyan,
            priceLabel = stringResource(R.string.arcade_monthly_price, monthlyPrice.formatted),
            enabled = monthly != null && !active,
            example = monthly == null,
            onBuy = { onBuy(ArcadeProducts.OFFER_MONTHLY) },
            modifier = cardModifier
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PassOffer(
    wide: Boolean,
    title: String,
    @DrawableRes artwork: Int,
    accent: Color,
    priceLabel: String,
    enabled: Boolean,
    example: Boolean,
    onBuy: () -> Unit,
    modifier: Modifier = Modifier,
    clock: State<Float>? = null,
    savingsBadge: String? = null,
    monthlyAnchor: String? = null
) {
    ShopCard(accent, enabled, onBuy, modifier, clock) {
        val details: @Composable () -> Unit = {
            ShopHeading(title)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                if (savingsBadge != null) ShopBadge(savingsBadge, GoldLight, clock)
                ShopBadge(stringResource(R.string.arcade_supporter_included), Ruby)
            }
            if (monthlyAnchor != null) {
                Text(monthlyAnchor, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            ShopPrice(priceLabel, accent, enabled, example)
        }
        if (wide) {
            Row(
                Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ShopArtStage(artwork, accent, Modifier.weight(1f).fillMaxHeight(), starlight = monthlyAnchor != null, clock = clock)
                Column(Modifier.weight(1.5f), verticalArrangement = Arrangement.spacedBy(3.dp)) { details() }
            }
        } else {
            ShopArtStage(artwork, accent, Modifier.fillMaxWidth().weight(1f), starlight = monthlyAnchor != null, clock = clock)
            details()
        }
    }
}

@Composable
private fun SupporterOffer(
    artSize: Dp,
    wide: Boolean,
    isTr: Boolean,
    purchased: Boolean,
    includedWithPass: Boolean,
    price: ArcadePrice?,
    clock: State<Float>?,
    onBuy: () -> Unit
) {
    val enabled = price != null && !purchased
    ShopCard(Ruby, enabled, onBuy, Modifier.fillMaxWidth(), clock) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ShopArtStage(R.drawable.shop_pack_supporter_50, Ruby, Modifier.size(artSize), starlight = true, clock = clock)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                ShopHeading(stringResource(R.string.supporter_section))
                Text(
                    stringResource(if (purchased) R.string.arcade_supporter_campaign_owned else R.string.arcade_badge_campaign),
                    style = MaterialTheme.typography.labelSmall,
                    color = if (purchased) Emerald else GoldLight
                )
                Text(
                    stringResource(
                        if (includedWithPass) R.string.arcade_supporter_via_cloud
                        else if (wide) R.string.arcade_supporter_campaign_desc
                        else R.string.arcade_badge_lifetime
                    ),
                    style = MaterialTheme.typography.labelSmall
                )
                if (!wide && !purchased) {
                    ShopPrice(price?.formatted ?: examplePrice(ArcadeProducts.SUPPORTER_PACK, isTr).formatted, GoldLight, enabled, price == null)
                }
            }
            if (wide && !purchased) {
                ShopPrice(
                    price?.formatted ?: examplePrice(ArcadeProducts.SUPPORTER_PACK, isTr).formatted,
                    GoldLight, enabled, price == null, Modifier.weight(0.37f)
                )
            }
        }
    }
}

@Composable
private fun TokenOffers(
    wide: Boolean,
    isTr: Boolean,
    prices: Map<String, ArcadePrice>,
    clock: State<Float>?,
    onBuy: (String) -> Unit,
    fontScale: Float
) {
    val offers: @Composable (Modifier) -> Unit = { card ->
        TokenOffer(
            ArcadeProducts.TOKENS_25, R.drawable.shop_pack_tokens_25, stringResource(R.string.arcade_pack_25_title),
            stringResource(R.string.arcade_pack_25_sub), GoldMid, isTr, prices, onBuy, card, horizontal = !wide
        )
        TokenOffer(
            ArcadeProducts.TOKENS_100, R.drawable.shop_pack_tokens_100, stringResource(R.string.arcade_pack_100_title),
            stringResource(R.string.arcade_pack_100_sub), Cyan, isTr, prices, onBuy, card,
            badge = stringResource(R.string.arcade_badge_popular), horizontal = !wide
        )
        TokenOffer(
            ArcadeProducts.TOKENS_300, R.drawable.shop_pack_tokens_300, stringResource(R.string.arcade_pack_300_title),
            stringResource(R.string.arcade_pack_300_sub), Emerald, isTr, prices, onBuy, card,
            badge = stringResource(R.string.arcade_badge_jackpot), clock = clock, horizontal = !wide
        )
    }
    if (wide) {
        Row(Modifier.fillMaxWidth().height(198.dp * fontScale), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            offers(Modifier.weight(1f).fillMaxHeight())
        }
    } else {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            offers(Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun TokenOffer(
    product: String,
    @DrawableRes artwork: Int,
    title: String,
    name: String,
    accent: Color,
    isTr: Boolean,
    prices: Map<String, ArcadePrice>,
    onBuy: (String) -> Unit,
    modifier: Modifier,
    badge: String? = null,
    clock: State<Float>? = null,
    horizontal: Boolean = false
) {
    val price = prices[product]
    ShopCard(accent, price != null, { onBuy(product) }, modifier, clock) {
        val details: @Composable () -> Unit = {
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                ArcadeCoinIcon(15.dp)
                ShopHeading(title)
            }
            if (badge != null) ShopBadge(badge, GoldLight, clock)
            Text(name, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            ShopPrice(price?.formatted ?: examplePrice(product, isTr).formatted, accent, price != null, price == null)
        }
        if (horizontal) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ShopArtStage(artwork, accent, Modifier.size(84.dp), clock = clock)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) { details() }
            }
        } else {
            ShopArtStage(artwork, accent, Modifier.fillMaxWidth().weight(1f), clock = clock)
            details()
        }
    }
}

@Composable
private fun ShopCard(
    accent: Color,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier,
    clock: State<Float>?,
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val pressed by interaction.collectIsPressedAsState()
    val padUse = LocalPadUse.current
    val animateInput = LocalUiEffects.current.animates(UiEffect.FOCUS)
    val targetScale = when {
        !animateInput -> 1f
        pressed -> 0.965f
        focused -> 1.022f
        else -> 1f
    }
    val scale = animateFloatAsState(targetScale, spring(dampingRatio = 0.63f), label = "shopCardScale")
    val focusRing = MaterialTheme.colorScheme.onSurface
    val colors = MaterialTheme.colorScheme
    val border = remember(accent) { Brush.linearGradient(listOf(GoldLight, accent, accent.copy(alpha = 0.48f), GoldMid)) }
    Column(
        modifier.zIndex(if (focused) 1f else 0f)
            .graphicsLayer {
                scaleX = scale.value
                scaleY = scale.value
            }
            .clip(OfferShape)
            .background(lerp(colors.surfaceContainerLowest, accent, 0.09f))
            .border(2.dp, border, OfferShape)
            .metallicShimmer(clock, GoldLight)
            .then(
                if (focused) Modifier.border(5.dp, accent.copy(alpha = 0.55f), OfferShape)
                    .border(2.5.dp, focusRing, OfferShape)
                else Modifier
            )
            .clickable(interactionSource = interaction, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
            .then(if (!enabled && padUse) Modifier.focusable(interactionSource = interaction) else Modifier)
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp),
        content = content
    )
}

@Composable
private fun ShopArtStage(
    @DrawableRes artwork: Int,
    accent: Color,
    modifier: Modifier,
    starlight: Boolean = false,
    clock: State<Float>? = null
) {
    Box(modifier.shopArtGlow(accent), contentAlignment = Alignment.Center) {
        if (starlight) ShopStarlight(Modifier.matchParentSize(), clock)
        Image(
            painter = painterResource(artwork),
            contentDescription = null,
            modifier = Modifier.matchParentSize(),
            contentScale = ContentScale.Fit
        )
    }
}

@Composable
private fun ShopHeading(title: String, modifier: Modifier = Modifier) {
    Text(
        title,
        modifier,
        style = MaterialTheme.typography.titleSmall,
        fontFamily = TechFont,
        fontWeight = FontWeight.ExtraBold
    )
}

@Composable
private fun ShopBadge(
    text: String,
    accent: Color,
    clock: State<Float>? = null,
    modifier: Modifier = Modifier
) {
    Text(
        text,
        modifier.clip(CircleShape).background(accent).shopBadgePulse(clock)
            .padding(horizontal = 6.dp, vertical = 1.dp),
        color = Color(0xFF17101B),
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.ExtraBold
    )
}

@Composable
private fun ShopPrice(
    price: String,
    accent: Color,
    enabled: Boolean,
    example: Boolean,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    val fill = if (enabled) Brush.verticalGradient(listOf(lerp(accent, Color.White, 0.3f), accent))
    else Brush.verticalGradient(listOf(colors.surfaceContainerLow, colors.surfaceContainerLowest))
    Box(
        modifier.fillMaxWidth().clip(ActionShape).background(fill)
            .border(1.dp, if (enabled) accent else colors.outlineVariant, ActionShape)
            .padding(horizontal = 4.dp, vertical = 3.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            if (example) stringResource(R.string.arcade_example_price, price) else price,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.ExtraBold,
            color = if (enabled) Color(0xFF17101B) else colors.onSurface,
            textAlign = TextAlign.Center
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ShopTestControls(active: Boolean, vm: AppViewModel) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick = { vm.debugArcadeGrantTokens(25) }) { Text("+25") }
        OutlinedButton(onClick = { vm.debugArcadeSetTokens(0) }) { Text("0") }
        OutlinedButton(onClick = vm::debugArcadeToggleUnlimited) { Text(if (active) "Test pass: on" else "Test pass: off") }
        TextButton(onClick = vm::debugArcadeReset) { Text("Reset test wallet") }
    }
}


