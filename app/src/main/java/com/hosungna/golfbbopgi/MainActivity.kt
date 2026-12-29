package com.hosungna.golfbbopgi

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.os.VibrationEffect
import android.os.Vibrator
import android.view.HapticFeedbackConstants
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.List as ListIcon
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings as SettingsIcon
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.AdSize
import com.google.android.gms.ads.AdView
import com.google.android.gms.ads.MobileAds
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.random.Random

private const val PREFS_NAME = "golfbbopgi_prefs"
private const val KEY_SETTINGS = "settings_v1"
private const val KEY_GAME = "game_v1"

// Masters Emerald & Brushed Gold
private val Emerald = Color(0xFF0B4D31)
private val EmeraldLight = Color(0xFF17724B)
private val Gold = Color(0xFFD8B86A)
private val GoldDeep = Color(0xFF8C6D2F)
private val PaperBg = Color(0xFFF3F0E7)
private val CardWhite = Color(0xFFFFFFFF)
private val Ink = Color(0xFF1E2A24)
private val Muted = Color(0xFF6B7168)
private val BorderSoft = Color(0xFFDDD7C6)
private val WinGreen = Color(0xFF0E7A3C)
private val LoseRed = Color(0xFFB3261E)
private val RedTeam = Color(0xFFC62828)
private val RedTint = Color(0xFFFFEBEE)
private val GreenTeam = Color(0xFF1B7F3B)
private val GreenTint = Color(0xFFE7F4EA)

/** Host (Activity) context, kept outside the in-app localized context override. */
val LocalHostContext = staticCompositionLocalOf<Context> { error("Host context not provided") }

enum class AppScreen { SETUP, PLAY, SETTLEMENT }

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT))
        MobileAds.initialize(this) {}
        setContent { GolfBbopgiApp() }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// Root state + persistence + live KO/EN switch
// ─────────────────────────────────────────────────────────────────────────────

@Composable
fun GolfBbopgiApp() {
    val hostContext = LocalContext.current
    val prefs = remember { hostContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE) }
    var settings by remember { mutableStateOf(loadSettings(prefs)) }
    var game by remember { mutableStateOf(loadGame(prefs)) }
    var screen by remember { mutableStateOf(if (game.started) AppScreen.PLAY else AppScreen.SETUP) }
    val undoStack = remember { mutableStateListOf<GameData>() }

    fun saveSettings(s: Settings) {
        settings = s
        prefs.edit().putString(KEY_SETTINGS, settingsToJson(s)).apply()
    }

    fun saveGame(g: GameData) {
        game = g
        prefs.edit().putString(KEY_GAME, gameToJson(g)).apply()
    }

    fun pushUndo(g: GameData) {
        undoStack.add(game)
        if (undoStack.size > 80) undoStack.removeAt(0)
        saveGame(g)
    }

    fun undo() {
        if (undoStack.isEmpty()) return
        val prev = undoStack.removeAt(undoStack.size - 1)
        saveGame(prev)
    }

    fun startNewRound() {
        undoStack.clear()
        saveGame(GameData(started = true))
        screen = AppScreen.PLAY
    }

    fun resetRound() {
        undoStack.clear()
        saveGame(GameData())
        screen = AppScreen.SETUP
    }

    CompositionLocalProvider(LocalHostContext provides hostContext) {
        LocalizedContent(settings.lang) {
            MaterialTheme(
                colorScheme = lightColorScheme(
                    primary = Emerald,
                    onPrimary = Color.White,
                    secondary = Gold,
                    onSecondary = Color(0xFF231A00),
                    background = PaperBg,
                    onBackground = Ink,
                    surface = CardWhite,
                    onSurface = Ink,
                    surfaceVariant = Color(0xFFEDE8DA),
                    onSurfaceVariant = Muted
                )
            ) {
                when (screen) {
                    AppScreen.SETUP -> SetupScreen(
                        settings = settings,
                        game = game,
                        onSettingsChange = { saveSettings(it) },
                        onStart = { startNewRound() },
                        onResume = { screen = AppScreen.PLAY }
                    )
                    AppScreen.PLAY -> PlayScreen(
                        settings = settings,
                        game = game,
                        canUndo = undoStack.isNotEmpty(),
                        onUndo = { undo() },
                        onGameChange = { pushUndo(it) },
                        onNavigate = { saveGame(it) },
                        onSettingsChange = { saveSettings(it) },
                        onOpenSettlement = { screen = AppScreen.SETTLEMENT },
                        onOpenSetup = { screen = AppScreen.SETUP },
                        onReset = { resetRound() }
                    )
                    AppScreen.SETTLEMENT -> SettlementScreen(
                        settings = settings,
                        game = game,
                        hostContext = hostContext,
                        onBack = { screen = AppScreen.PLAY },
                        onNewRound = { screen = AppScreen.SETUP },
                        onSettingsChange = { saveSettings(it) },
                        onOpenHole = { i ->
                            saveGame(game.copy(currentHole = i.coerceIn(0, HOLE_COUNT - 1), maxHole = maxOf(game.maxHole, i.coerceIn(0, HOLE_COUNT - 1))))
                            screen = AppScreen.PLAY
                        }
                    )
                }
            }
        }
    }
}

/** Wraps content in a Context configured with the chosen app language so stringResource switches live. */
@Composable
fun LocalizedContent(lang: Lang, content: @Composable () -> Unit) {
    val context = LocalContext.current
    val localized = remember(lang, context) {
        val config = Configuration(context.resources.configuration)
        config.setLocale(Locale.forLanguageTag(lang.code))
        context.createConfigurationContext(config)
    }
    CompositionLocalProvider(LocalContext provides localized) { content() }
}

private fun loadSettings(prefs: SharedPreferences): Settings =
    prefs.getString(KEY_SETTINGS, null)?.let { settingsFromJson(it) } ?: Settings()

private fun loadGame(prefs: SharedPreferences): GameData =
    prefs.getString(KEY_GAME, null)?.let { gameFromJson(it) } ?: GameData()

// ─────────────────────────────────────────────────────────────────────────────
// Shared small pieces
// ─────────────────────────────────────────────────────────────────────────────

@Composable
private fun LangToggle(lang: Lang, onChange: (Lang) -> Unit) {
    Row(
        modifier = Modifier.clip(RoundedCornerShape(14.dp)).border(1.dp, Gold.copy(alpha = 0.85f), RoundedCornerShape(14.dp)),
        verticalAlignment = Alignment.CenterVertically
    ) {
        listOf(Lang.KO, Lang.EN).forEach { option ->
            val selected = lang == option
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (selected) Gold else Color.Transparent)
                    .clickable(enabled = !selected) { onChange(option) }
                    .padding(horizontal = 6.dp, vertical = 5.dp)
            ) {
                Text(
                    text = stringResource(if (option == Lang.KO) R.string.lang_ko else R.string.lang_en),
                    color = if (selected) Color(0xFF1B1300) else Color.White,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 10.sp
                )
            }
        }
    }
}

@Composable
private fun SectionCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = CardWhite,
        border = BorderStroke(1.dp, BorderSoft),
        shadowElevation = 1.dp
    ) {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp), content = content)
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(text, color = Emerald, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
}

@Composable
private fun SegmentedOption(label: String, selected: Boolean, onClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = if (selected) Emerald else CardWhite,
        border = BorderStroke(1.dp, if (selected) Emerald else BorderSoft),
        modifier = Modifier.clickable { onClick() }
    ) {
        Text(
            label,
            color = if (selected) Color.White else Ink,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            fontSize = 13.sp,
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 8.dp)
        )
    }
}

@Composable
private fun OecdBadge() {
    Surface(shape = RoundedCornerShape(7.dp), color = Gold, border = BorderStroke(1.dp, GoldDeep)) {
        Text(
            stringResource(R.string.oecd_badge),
            color = Color(0xFF2A1E00),
            fontWeight = FontWeight.ExtraBold,
            fontSize = 9.5.sp,
            letterSpacing = 0.4.sp,
            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
        )
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// SETUP
// ─────────────────────────────────────────────────────────────────────────────

@Composable
fun SetupScreen(
    settings: Settings,
    game: GameData,
    onSettingsChange: (Settings) -> Unit,
    onStart: () -> Unit,
    onResume: () -> Unit
) {
    val inProgress = game.started && game.holes.any { it.completed || it.sticks != null || it.events.isNotEmpty() }
    var showNewConfirm by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = PaperBg,
        topBar = { SetupHeader(settings.lang, inProgress, onResume) { onSettingsChange(settings.copy(lang = it)) } },
        bottomBar = { BannerAdView() }
    ) { inner ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(inner)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Players (saved to SharedPreferences so the regular foursome keeps their names)
            SectionCard {
                SectionTitle(stringResource(R.string.setup_players))
                for (row in 0 until 2) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        for (col in 0 until 2) {
                            val i = row * 2 + col
                            OutlinedTextField(
                                value = settings.names.getOrElse(i) { "" },
                                onValueChange = { v ->
                                    val names = settings.names.toMutableList()
                                    while (names.size < PLAYER_COUNT) names.add("")
                                    names[i] = v.take(14)
                                    onSettingsChange(settings.copy(names = names))
                                },
                                modifier = Modifier.weight(1f),
                                singleLine = true,
                                label = { Text(stringResource(R.string.player_n, i + 1), fontSize = 13.sp) },
                                textStyle = LocalTextStyle.current.copy(fontSize = 14.sp, color = Ink)
                            )
                        }
                    }
                }
            }

            // Money
            SectionCard {
                SectionTitle(stringResource(R.string.setup_money))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.setup_currency), fontSize = 13.sp, color = Muted, modifier = Modifier.weight(1f))
                    SegmentedOption(stringResource(R.string.currency_krw), settings.currency == Currency.KRW) {
                        onSettingsChange(switchCurrency(settings, Currency.KRW))
                    }
                    SegmentedOption(stringResource(R.string.currency_usd), settings.currency == Currency.USD) {
                        onSettingsChange(switchCurrency(settings, Currency.USD))
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MoneyField(settings.buyIn, settings.currency, stringResource(R.string.setup_buy_in), Modifier.weight(1f)) { v ->
                        onSettingsChange(settings.copy(buyIn = v))
                    }
                    MoneyField(settings.stake, settings.currency, stringResource(R.string.setup_stake), Modifier.weight(1f)) { v ->
                        onSettingsChange(settings.copy(stake = v))
                    }
                }
                MoneyField(settings.penaltyAmount, settings.currency, stringResource(R.string.setup_penalty), Modifier.fillMaxWidth()) { v ->
                    onSettingsChange(settings.copy(penaltyAmount = v))
                }
                Text(
                    stringResource(R.string.setup_stake_preview, formatMoney(settings.stake, settings.currency)),
                    fontSize = 12.sp,
                    color = Muted
                )
            }

            // Rules
            SectionCard {
                SectionTitle(stringResource(R.string.setup_rules))
                Text(stringResource(R.string.setup_joker), fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = Ink)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    SegmentedOption(stringResource(R.string.joker_bogey), settings.jokerScore == 1) { onSettingsChange(settings.copy(jokerScore = 1)) }
                    SegmentedOption(stringResource(R.string.joker_par), settings.jokerScore == 0) { onSettingsChange(settings.copy(jokerScore = 0)) }
                    SegmentedOption(stringResource(R.string.joker_birdie), settings.jokerScore == -1) { onSettingsChange(settings.copy(jokerScore = -1)) }
                }
                Text(stringResource(R.string.setup_joker_hint), fontSize = 11.sp, color = Muted)

                HorizontalDivider(color = BorderSoft)

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.setup_oecd), fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = Ink)
                        Text(
                            stringResource(R.string.setup_oecd_desc, formatMoney(settings.buyIn, settings.currency)),
                            fontSize = 11.sp,
                            color = Muted
                        )
                    }
                    Switch(checked = settings.oecdOn, onCheckedChange = { onSettingsChange(settings.copy(oecdOn = it)) })
                }

                HorizontalDivider(color = BorderSoft)

                Text(stringResource(R.string.setup_obba), fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = Ink)
                PresetToggle(stringResource(R.string.preset_samsam), stringResource(R.string.preset_samsam_desc), settings.presetSamsam) {
                    onSettingsChange(settings.copy(presetSamsam = it))
                }
                PresetToggle(stringResource(R.string.preset_isang), stringResource(R.string.preset_isang_desc), settings.presetIsang) {
                    onSettingsChange(settings.copy(presetIsang = it))
                }
                PresetToggle(stringResource(R.string.preset_nado), stringResource(R.string.preset_nado_desc), settings.presetNado) {
                    onSettingsChange(settings.copy(presetNado = it))
                }
                PresetToggle(stringResource(R.string.preset_dingdong), stringResource(R.string.preset_dingdong_desc), settings.presetDingdong) {
                    onSettingsChange(settings.copy(presetDingdong = it))
                }
                Text(stringResource(R.string.setup_penalty_rule), fontSize = 11.sp, color = Muted)
            }

            if (inProgress) {
                Button(
                    onClick = onResume,
                    modifier = Modifier.fillMaxWidth().height(54.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Emerald, contentColor = Color.White)
                ) {
                    Text(stringResource(R.string.setup_resume, game.currentHole + 1), fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)
                }
                OutlinedButton(
                    onClick = { showNewConfirm = true },
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.5.dp, Emerald)
                ) {
                    Text(stringResource(R.string.setup_start), color = Emerald, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                }
            } else {
                Button(
                    onClick = onStart,
                    modifier = Modifier.fillMaxWidth().height(56.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Emerald, contentColor = Color.White),
                    border = BorderStroke(1.5.dp, Gold)
                ) {
                    Text(stringResource(R.string.setup_start), fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, color = Color.White)
                }
            }
            Spacer(Modifier.height(8.dp))
        }
    }

    if (showNewConfirm) {
        AlertDialog(
            onDismissRequest = { showNewConfirm = false },
            title = { Text(stringResource(R.string.setup_new_confirm_title)) },
            text = { Text(stringResource(R.string.setup_new_confirm_msg)) },
            confirmButton = {
                TextButton(onClick = {
                    showNewConfirm = false
                    onStart()
                }) { Text(stringResource(R.string.setup_new_confirm_ok), fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { showNewConfirm = false }) { Text(stringResource(R.string.cancel)) }
            }
        )
    }
}

@Composable
private fun SetupHeader(lang: Lang, canGoBack: Boolean, onBack: () -> Unit, onLangChange: (Lang) -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .background(Emerald)
            .statusBarsPadding()
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (canGoBack) {
                IconButton(onClick = onBack, modifier = Modifier.size(36.dp)) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back), tint = Color.White)
                }
                Spacer(Modifier.width(4.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.app_name), color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 22.sp)
                Text(stringResource(R.string.setup_tagline), color = Gold, fontSize = 11.sp, fontWeight = FontWeight.Medium)
            }
            LangToggle(lang, onLangChange)
        }
    }
}

@Composable
private fun MoneyField(value: Int, currency: Currency, label: String, modifier: Modifier = Modifier, onValue: (Int) -> Unit) {
    var text by remember(currency, value) { mutableStateOf(value.toString()) }
    OutlinedTextField(
        value = text,
        onValueChange = { raw ->
            val digits = raw.filter { it.isDigit() }.take(8)
            text = digits
            val n = digits.toIntOrNull()
            if (n != null && n > 0) onValue(n)
        },
        modifier = modifier,
        singleLine = true,
        label = { Text(label, fontSize = 12.sp) },
        prefix = { Text(currency.symbol(), fontSize = 13.sp, color = Muted) },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        textStyle = LocalTextStyle.current.copy(fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Ink)
    )
}

@Composable
private fun PresetToggle(title: String, desc: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = Ink)
            Text(desc, fontSize = 11.sp, color = Muted)
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// PLAY — 18 holes
// ─────────────────────────────────────────────────────────────────────────────

@Composable
fun PlayScreen(
    settings: Settings,
    game: GameData,
    canUndo: Boolean,
    onUndo: () -> Unit,
    onGameChange: (GameData) -> Unit,
    onNavigate: (GameData) -> Unit,
    onSettingsChange: (Settings) -> Unit,
    onOpenSettlement: () -> Unit,
    onOpenSetup: () -> Unit,
    onReset: () -> Unit
) {
    val ctx = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val view = LocalView.current
    val vibrator = remember(ctx) { ctx.getSystemService(Vibrator::class.java) }
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val holeIndex = game.currentHole.coerceIn(0, HOLE_COUNT - 1)
    val hole = game.holes[holeIndex]
    val multipliers = holeMultipliers(game.holes, settings.jokerScore)
    val mult = multipliers.getOrElse(holeIndex) { 1 }
    val balances = computeBalances(game, settings)
    val result = evaluateHole(hole, settings.jokerScore)
    val names = resolvedNames(settings, ctx)
    val penaltyChips = enabledPenaltyChips(settings)
    val bonusChips = enabledBonusChips(settings)

    var shuffling by remember { mutableStateOf(false) }
    var cycle by remember { mutableStateOf(0) }
    var revealKey by remember { mutableStateOf(0) }
    var showResetConfirm by remember { mutableStateOf(false) }

    fun commitScore(p: Int, newScore: Int) {
        if (shuffling) return
        val clamped = newScore.coerceIn(-2, 4)
        if (hole.scores[p] == clamped) return
        val holes = game.holes.toMutableList()
        val sc = hole.scores.toMutableList()
        sc[p] = clamped
        holes[holeIndex] = hole.copy(scores = sc)
        onGameChange(game.copy(holes = holes))
    }

    fun commitDraw() {
        if (shuffling) return
        val baseGame = game
        val idx = holeIndex
        val finalSticks = drawSticks(Random.Default)
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        vibrate(vibrator, 40L)
        shuffling = true
        scope.launch {
            repeat(10) { k ->
                cycle = k + 1
                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                delay(75L)
            }
            val holes = baseGame.holes.toMutableList()
            holes[idx] = holes[idx].copy(sticks = finalSticks)
            onGameChange(baseGame.copy(holes = holes))
            revealKey += 1
            shuffling = false
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            vibrate(vibrator, 90L)
        }
    }

    fun handleEvent(p: Int, kind: EventKind) {
        if (shuffling) return
        val latestBalances = computeBalances(game, settings)
        val ev = if (kind.isBonus) {
            makeBonusEvent(p, kind, settings.penaltyAmount)
        } else {
            makePenaltyEvent(p, kind, settings.penaltyAmount, latestBalances, settings.buyIn)
        }
        val holes = game.holes.toMutableList()
        holes[holeIndex] = hole.copy(events = hole.events + ev)
        onGameChange(game.copy(holes = holes))
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        val message = buildEventMessage(ctx, ev, names, settings.currency)
        val undoLabel = ctx.getString(R.string.undo)
        scope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            val r = snackbarHostState.showSnackbar(
                message = message,
                actionLabel = undoLabel,
                withDismissAction = false,
                duration = SnackbarDuration.Short
            )
            if (r == SnackbarResult.ActionPerformed) onUndo()
        }
    }

    fun goNext() {
        if (shuffling || hole.sticks == null) return
        val holes = game.holes.toMutableList()
        holes[holeIndex] = hole.copy(completed = true)
        if (holeIndex >= HOLE_COUNT - 1) {
            onGameChange(game.copy(holes = holes))
            onOpenSettlement()
        } else {
            val next = holeIndex + 1
            onGameChange(game.copy(holes = holes, currentHole = next, maxHole = maxOf(game.maxHole, next)))
        }
    }

    fun jumpTo(i: Int) {
        if (shuffling || i == holeIndex || i > game.maxHole) return
        onNavigate(game.copy(currentHole = i))
    }

    Scaffold(
        containerColor = PaperBg,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(Emerald)
                    .statusBarsPadding()
                    .padding(horizontal = 6.dp, vertical = 6.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Text(
                        stringResource(R.string.hole_of, holeIndex + 1),
                        color = Color.White,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 14.sp,
                        maxLines = 1,
                        modifier = Modifier.padding(start = 4.dp).weight(1f)
                    )
                    MultiplierBadge(mult)
                    Spacer(Modifier.width(4.dp))
                    TopBarIcon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.undo), enabled = canUndo && !shuffling) { onUndo() }
                    TopBarIcon(Icons.Default.Refresh, stringResource(R.string.reset), enabled = !shuffling) { showResetConfirm = true }
                    TopBarIcon(Icons.AutoMirrored.Filled.ListIcon, stringResource(R.string.settlement), enabled = !shuffling) { onOpenSettlement() }
                    TopBarIcon(Icons.Default.SettingsIcon, stringResource(R.string.settings), enabled = !shuffling) { onOpenSetup() }
                    Spacer(Modifier.width(2.dp))
                    LangToggle(settings.lang) { onSettingsChange(settings.copy(lang = it)) }
                }
                Spacer(Modifier.height(6.dp))
                HoleStrip(game, settings, holeIndex, shuffling) { i -> jumpTo(i) }
            }
        },
        bottomBar = { BannerAdView() }
    ) { inner ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(inner)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            DrawCard(
                hole = hole,
                settings = settings,
                names = names,
                shuffling = shuffling,
                cycle = cycle,
                revealKey = revealKey,
                canDraw = !shuffling,
                onDraw = { commitDraw() }
            )

            if (result != null && !shuffling) {
                ResultCard(result, hole, settings, names, mult)
            }

            for (row in 0 until 2) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (col in 0 until 2) {
                        val p = row * 2 + col
                        PlayerCard(
                            modifier = Modifier.weight(1f),
                            index = p,
                            name = names[p],
                            balance = balances[p],
                            settings = settings,
                            hole = hole,
                            result = result,
                            isOecd = isOecdQualified(balances[p], settings),
                            penaltyChips = penaltyChips,
                            bonusChips = bonusChips,
                            onScore = { newScore -> commitScore(p, newScore) },
                            onEvent = { kind -> handleEvent(p, kind) }
                        )
                    }
                }
            }

            Button(
                onClick = { goNext() },
                enabled = hole.sticks != null && !shuffling,
                modifier = Modifier.fillMaxWidth().height(54.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Emerald,
                    contentColor = Color.White,
                    disabledContainerColor = Color(0xFFB9C2BA),
                    disabledContentColor = Color.White
                ),
                border = BorderStroke(1.5.dp, Gold)
            ) {
                Text(
                    stringResource(if (holeIndex >= HOLE_COUNT - 1) R.string.finish_settle else R.string.next_hole),
                    fontSize = 17.sp,
                    fontWeight = FontWeight.ExtraBold
                )
            }
            Spacer(Modifier.height(6.dp))
        }
    }

    if (showResetConfirm) {
        AlertDialog(
            onDismissRequest = { showResetConfirm = false },
            title = { Text(stringResource(R.string.reset_title)) },
            text = { Text(stringResource(R.string.reset_msg)) },
            confirmButton = {
                TextButton(onClick = {
                    showResetConfirm = false
                    onReset()
                }) { Text(stringResource(R.string.reset_ok), fontWeight = FontWeight.Bold, color = LoseRed) }
            },
            dismissButton = {
                TextButton(onClick = { showResetConfirm = false }) { Text(stringResource(R.string.cancel)) }
            }
        )
    }
}

private fun vibrate(vibrator: Vibrator?, ms: Long) {
    if (vibrator == null || !vibrator.hasVibrator()) return
    try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            vibrator.vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE))
        } else {
            @Suppress("DEPRECATION")
            vibrator.vibrate(ms)
        }
    } catch (_: Exception) {
        // Haptics are optional; never crash the scorecard.
    }
}

@Composable
private fun TopBarIcon(icon: ImageVector, contentDescription: String, enabled: Boolean, onClick: () -> Unit) {
    // Exact 36dp box (M3 IconButton would force a 48dp layout minimum and overflow the 360dp top bar).
    Box(
        modifier = Modifier
            .size(36.dp)
            .clip(RoundedCornerShape(8.dp))
            .clickable(enabled = enabled) { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Icon(
            icon,
            contentDescription = contentDescription,
            tint = if (enabled) Color.White else Color.White.copy(alpha = 0.32f),
            modifier = Modifier.size(21.dp)
        )
    }
}

@Composable
private fun MultiplierBadge(mult: Int) {
    if (mult > 1) {
        Surface(color = Gold, shape = RoundedCornerShape(8.dp), border = BorderStroke(1.dp, GoldDeep)) {
            Text(
                stringResource(R.string.baepan_badge, mult),
                color = Color(0xFF9A1B1B),
                fontWeight = FontWeight.ExtraBold,
                fontSize = 12.sp,
                maxLines = 1,
                modifier = Modifier.padding(horizontal = 5.dp, vertical = 3.dp)
            )
        }
    } else {
        Surface(color = Color.Transparent, shape = RoundedCornerShape(8.dp), border = BorderStroke(1.dp, Gold.copy(alpha = 0.7f))) {
            Text(
                stringResource(R.string.multiplier_plain, mult),
                color = Gold,
                fontWeight = FontWeight.Bold,
                fontSize = 11.sp,
                maxLines = 1,
                modifier = Modifier.padding(horizontal = 5.dp, vertical = 3.dp)
            )
        }
    }
}

@Composable
private fun HoleStrip(
    game: GameData,
    settings: Settings,
    current: Int,
    shuffling: Boolean,
    onJump: (Int) -> Unit
) {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        for (i in 0 until HOLE_COUNT) {
            val h = game.holes[i]
            val reachable = i <= game.maxHole
            val isCurrent = i == current
            val isDone = h.completed
            val res = evaluateHole(h, settings.jokerScore)
            val isTie = isDone && res != null && res.winner == 0
            val drawnWaiting = !isDone && h.sticks != null && !isCurrent
            val bg = when {
                isCurrent -> Gold
                isDone -> if (isTie) LoseRed else EmeraldLight
                drawnWaiting -> Color.White.copy(alpha = 0.28f)
                else -> Color.Transparent
            }
            val fg = when {
                isCurrent -> Color(0xFF1F1500)
                isDone || drawnWaiting -> Color.White
                reachable -> Color.White.copy(alpha = 0.85f)
                else -> Color.White.copy(alpha = 0.35f)
            }
            Box(
                modifier = Modifier
                    .size(26.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(bg)
                    .border(1.dp, if (isCurrent) Color.White else Color.White.copy(alpha = 0.35f), RoundedCornerShape(8.dp))
                    .clickable(enabled = reachable && !shuffling && !isCurrent) { onJump(i) },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    "${i + 1}",
                    fontSize = 10.5.sp,
                    fontWeight = if (isCurrent || isDone) FontWeight.ExtraBold else FontWeight.Medium,
                    color = fg
                )
            }
        }
    }
}

@Composable
private fun DrawCard(
    hole: HoleEntry,
    settings: Settings,
    names: List<String>,
    shuffling: Boolean,
    cycle: Int,
    revealKey: Int,
    canDraw: Boolean,
    onDraw: () -> Unit
) {
    val sticks = hole.sticks
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = CardWhite,
        border = BorderStroke(1.5.dp, if (sticks != null || shuffling) Gold else BorderSoft),
        shadowElevation = 2.dp
    ) {
        Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (sticks == null && !shuffling) {
                Button(
                    onClick = onDraw,
                    enabled = canDraw,
                    modifier = Modifier.fillMaxWidth().height(68.dp),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Emerald, contentColor = Gold),
                    border = BorderStroke(2.dp, Gold)
                ) {
                    Text(stringResource(R.string.draw_button), fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, color = Gold)
                }
                Text(
                    stringResource(R.string.draw_hint),
                    fontSize = 11.sp,
                    color = Muted,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            } else {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (p in 0 until PLAYER_COUNT) {
                        val stick = if (shuffling) StickPool[(cycle + p) % StickPool.size] else sticks!![p]
                        StickSlot(
                            modifier = Modifier.weight(1f),
                            stick = stick,
                            playerName = names[p],
                            animate = !shuffling,
                            revealKey = revealKey,
                            index = p
                        )
                    }
                }
                if (shuffling) {
                    Text(
                        stringResource(R.string.draw_shuffling),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = Emerald,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            stringResource(R.string.draw_hint),
                            fontSize = 10.sp,
                            color = Muted,
                            maxLines = 2,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(
                            onClick = onDraw,
                            enabled = canDraw,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                            modifier = Modifier.height(30.dp)
                        ) {
                            Text(stringResource(R.string.redraw), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Emerald)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StickSlot(
    modifier: Modifier = Modifier,
    stick: Stick,
    playerName: String,
    animate: Boolean,
    revealKey: Int,
    index: Int
) {
    val scale = remember(revealKey) { Animatable(if (animate) 0.2f else 1f) }
    LaunchedEffect(revealKey, animate) {
        if (animate) {
            scale.snapTo(0.2f)
            delay(index * 110L)
            scale.animateTo(
                1f,
                animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow)
            )
        } else {
            scale.snapTo(1f)
        }
    }
    val v = scale.value
    val emoji: String
    val labelRes: Int
    val ring: Color
    when (stick) {
        Stick.RED -> {
            emoji = "🔴"
            labelRes = R.string.stick_red
            ring = RedTeam
        }
        Stick.GREEN -> {
            emoji = "🟢"
            labelRes = R.string.stick_green
            ring = GreenTeam
        }
        else -> {
            emoji = "⚫"
            labelRes = R.string.stick_joker
            ring = Color(0xFF1B1B1B)
        }
    }
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(playerName, fontSize = 10.sp, color = Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.height(4.dp))
        Box(
            modifier = Modifier
                .size(52.dp)
                .graphicsLayer {
                    scaleX = v
                    scaleY = v
                    alpha = v.coerceIn(0f, 1f)
                    rotationZ = (1f - v.coerceAtMost(1f)) * 25f
                }
                .clip(RoundedCornerShape(12.dp))
                .background(
                    when (stick) {
                        Stick.RED -> RedTint
                        Stick.GREEN -> GreenTint
                        else -> Color(0xFFE4E4E4)
                    }
                )
                .border(2.dp, ring, RoundedCornerShape(12.dp)),
            contentAlignment = Alignment.Center
        ) {
            Text(emoji, fontSize = 24.sp)
        }
        Spacer(Modifier.height(3.dp))
        Text(stringResource(labelRes), fontSize = 11.sp, fontWeight = FontWeight.Bold, color = ring, maxLines = 1)
    }
}

@Composable
private fun ResultCard(result: HoleResult, hole: HoleEntry, settings: Settings, names: List<String>, mult: Int) {
    val sticks = hole.sticks ?: return
    val jokerIdx = sticks.indexOfFirst { it == Stick.JOKER }
    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), color = Emerald) {
        Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            TeamSummaryRow(
                badge = stringResource(R.string.team_red_badge),
                color = Color(0xFFFF8A80),
                members = result.redTeam.joinToString(", ") { names[it] + if (sticks[it] == Stick.JOKER) " ⚫" else "" },
                total = result.redTotal
            )
            TeamSummaryRow(
                badge = stringResource(R.string.team_green_badge),
                color = Color(0xFF9CE5A8),
                members = result.greenTeam.joinToString(", ") { names[it] + if (sticks[it] == Stick.JOKER) " ⚫" else "" },
                total = result.greenTotal
            )
            if (jokerIdx >= 0) {
                Text(
                    "⚫ ${names[jokerIdx]} · " + stringResource(
                        R.string.joker_actual_applied,
                        scoreNum(hole.scores[jokerIdx]),
                        scoreNum(settings.jokerScore)
                    ),
                    color = Gold,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
            HorizontalDivider(color = Gold.copy(alpha = 0.4f))
            val winAmount = formatMoney(settings.stake * mult, settings.currency)
            val resultText = when (result.winner) {
                1 -> stringResource(R.string.result_red_win, winAmount, mult)
                2 -> stringResource(R.string.result_green_win, winAmount, mult)
                else -> stringResource(R.string.result_tie, minOf(mult * 2, MAX_MULTIPLIER))
            }
            Text(
                resultText,
                color = if (result.winner == 0) Color(0xFFFFD54F) else Gold,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 16.sp
            )
        }
    }
}

@Composable
private fun TeamSummaryRow(badge: String, color: Color, members: String, total: Int) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Text(badge, color = color, fontWeight = FontWeight.ExtraBold, fontSize = 13.sp)
        Spacer(Modifier.width(6.dp))
        Text(members, color = Color.White, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        Text(stringResource(R.string.total_label, scoreNum(total)), color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp)
    }
}

@Composable
private fun PlayerCard(
    modifier: Modifier = Modifier,
    index: Int,
    name: String,
    balance: Int,
    settings: Settings,
    hole: HoleEntry,
    result: HoleResult?,
    isOecd: Boolean,
    penaltyChips: List<EventKind>,
    bonusChips: List<EventKind>,
    onScore: (Int) -> Unit,
    onEvent: (EventKind) -> Unit
) {
    val stick = hole.sticks?.get(index)
    val inRed = result?.redTeam?.contains(index) == true
    val inGreen = result?.greenTeam?.contains(index) == true
    val containerColor = when {
        stick == null -> CardWhite
        inRed -> RedTint
        inGreen -> GreenTint
        else -> CardWhite
    }
    val borderColor = when {
        stick == null -> BorderSoft
        inRed -> RedTeam
        inGreen -> GreenTeam
        else -> BorderSoft
    }
    val score = hole.scores[index]

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = containerColor,
        border = BorderStroke(1.5.dp, borderColor),
        shadowElevation = 1.dp
    ) {
        Column(Modifier.fillMaxWidth().padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    name,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 13.sp,
                    color = Ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (isOecd) OecdBadge()
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    formatMoney(balance, settings.currency, signed = true),
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 15.sp,
                    color = when {
                        balance > 0 -> WinGreen
                        balance < 0 -> LoseRed
                        else -> Muted
                    }
                )
                Spacer(Modifier.weight(1f))
                if (stick != null) {
                    StickTag(stick, when { inRed -> true; inGreen -> false; else -> null })
                }
            }
            if (settings.oecdOn && !isOecd) {
                Text(
                    stringResource(R.string.to_buyin, formatMoney(settings.buyIn - balance, settings.currency)),
                    fontSize = 9.sp,
                    color = Muted,
                    maxLines = 1
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                StepButton("−", enabled = score > -2) { onScore(score - 1) }
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(stringResource(scoreLabelRes(score)), fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, color = Ink, maxLines = 1)
                    Text(scoreNum(score), fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = Muted)
                }
                StepButton("+", enabled = score < 4) { onScore(score + 1) }
            }
            if (stick == Stick.JOKER) {
                Text(
                    "⚫ " + stringResource(R.string.joker_actual_applied, scoreNum(score), scoreNum(settings.jokerScore)),
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = Ink,
                    maxLines = 2
                )
            }
            if (isOecd && penaltyChips.isNotEmpty()) {
                ChipWrap(penaltyChips, bonus = false) { kind -> onEvent(kind) }
            }
            if (bonusChips.isNotEmpty()) {
                ChipWrap(bonusChips, bonus = true) { kind -> onEvent(kind) }
            }
        }
    }
}

@Composable
private fun StickTag(stick: Stick, inRedTeam: Boolean?) {
    val emoji: String
    val labelRes: Int
    val color: Color
    when (stick) {
        Stick.RED -> {
            emoji = "🔴"
            labelRes = R.string.stick_red
            color = RedTeam
        }
        Stick.GREEN -> {
            emoji = "🟢"
            labelRes = R.string.stick_green
            color = GreenTeam
        }
        else -> {
            emoji = "⚫"
            labelRes = R.string.stick_joker
            color = Color(0xFF1B1B1B)
        }
    }
    var text = "$emoji ${stringResource(labelRes)}"
    if (stick == Stick.JOKER) {
        when (inRedTeam) {
            true -> text += "→" + stringResource(R.string.team_red)
            false -> text += "→" + stringResource(R.string.team_green)
            null -> {}
        }
    }
    Surface(shape = RoundedCornerShape(8.dp), color = Color.White.copy(alpha = 0.7f), border = BorderStroke(1.dp, color.copy(alpha = 0.6f))) {
        Text(text, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = color, maxLines = 1, modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp))
    }
}

@Composable
private fun StepButton(text: String, enabled: Boolean, onClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = if (enabled) Emerald else Color(0xFFDCD8CB),
        modifier = Modifier.size(36.dp).clickable(enabled = enabled) { onClick() },
        shadowElevation = if (enabled) 1.dp else 0.dp
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(text, color = if (enabled) Color.White else Color(0xFF9A9A93), fontSize = 20.sp, fontWeight = FontWeight.ExtraBold)
        }
    }
}

@Composable
private fun ChipWrap(kinds: List<EventKind>, bonus: Boolean, onTap: (EventKind) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        kinds.chunked(2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                row.forEach { kind ->
                    val bg = if (bonus) Color(0xFFE3F3E6) else Color(0xFFFDE7E7)
                    val border = if (bonus) EmeraldLight else RedTeam.copy(alpha = 0.7f)
                    val fg = if (bonus) Emerald else Color(0xFF8E1B1B)
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = bg,
                        border = BorderStroke(1.dp, border),
                        modifier = Modifier.clickable { onTap(kind) }
                    ) {
                        Text(
                            (if (bonus) "＋" else "") + stringResource(eventLabelRes(kind)),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = fg,
                            maxLines = 1,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)
                        )
                    }
                }
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// SETTLEMENT — 18홀 정산
// ─────────────────────────────────────────────────────────────────────────────

@Composable
fun SettlementScreen(
    settings: Settings,
    game: GameData,
    hostContext: Context,
    onBack: () -> Unit,
    onNewRound: () -> Unit,
    onSettingsChange: (Settings) -> Unit,
    onOpenHole: (Int) -> Unit
) {
    val ctx = LocalContext.current
    val names = resolvedNames(settings, ctx)
    val multipliers = holeMultipliers(game.holes, settings.jokerScore)
    val balances = computeBalances(game, settings)
    val transfers = settlementTransfers(balances)
    val cur = settings.currency
    val anyHistory = game.holes.any { it.sticks != null || it.events.isNotEmpty() }
    val lastRes = evaluateHole(game.holes[HOLE_COUNT - 1], settings.jokerScore)
    val pendingCarry = if (lastRes != null && lastRes.winner == 0) {
        minOf(multipliers[HOLE_COUNT - 1] * 2, MAX_MULTIPLIER)
    } else null

    Scaffold(
        containerColor = PaperBg,
        topBar = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Emerald)
                    .statusBarsPadding()
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack, modifier = Modifier.size(36.dp)) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back), tint = Color.White)
                }
                Text(
                    stringResource(R.string.settlement_title),
                    color = Color.White,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 18.sp,
                    modifier = Modifier.weight(1f).padding(start = 4.dp)
                )
                LangToggle(settings.lang) { onSettingsChange(settings.copy(lang = it)) }
            }
        },
        bottomBar = { BannerAdView() }
    ) { inner ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(inner)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Bank summary & net balances
            SectionCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        stringResource(R.string.settlement_summary),
                        color = Emerald,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 15.sp,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        stringResource(R.string.settlement_buyin, formatMoney(settings.buyIn, cur)),
                        fontSize = 11.sp,
                        color = Muted,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                for (p in 0 until PLAYER_COUNT) {
                    val oecd = isOecdQualified(balances[p], settings)
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    names[p],
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 14.sp,
                                    color = Ink,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                Spacer(Modifier.width(6.dp))
                                if (oecd) {
                                    OecdBadge()
                                } else if (settings.oecdOn) {
                                    Text(stringResource(R.string.settlement_not_oecd), fontSize = 9.5.sp, color = Muted)
                                }
                            }
                            Text(
                                stringResource(R.string.settlement_vs_buyin, formatMoney(balances[p] - settings.buyIn, cur, signed = true)),
                                fontSize = 10.5.sp,
                                color = Muted
                            )
                        }
                        Text(
                            formatMoney(balances[p], cur, signed = true),
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 16.sp,
                            color = when {
                                balances[p] > 0 -> WinGreen
                                balances[p] < 0 -> LoseRed
                                else -> Muted
                            }
                        )
                    }
                    if (p < PLAYER_COUNT - 1) HorizontalDivider(color = BorderSoft.copy(alpha = 0.6f))
                }
            }

            if (pendingCarry != null) {
                Text(
                    stringResource(R.string.settlement_pending_carry, pendingCarry),
                    color = LoseRed,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            // Transfers
            SectionCard {
                Text(stringResource(R.string.settlement_transfers), color = Emerald, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
                if (transfers.isEmpty()) {
                    Text(stringResource(R.string.settlement_no_transfers), fontSize = 13.sp, color = Muted)
                } else {
                    transfers.forEach { t ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "${names[t.from]}  →  ${names[t.to]}",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Ink,
                                modifier = Modifier.weight(1f)
                            )
                            Text(formatMoney(t.amount, cur), fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, color = Ink)
                        }
                    }
                }
            }

            // KakaoTalk share
            Button(
                onClick = {
                    val text = buildShareText(ctx, settings, game)
                    val send = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, text)
                    }
                    val chooser = Intent.createChooser(send, ctx.getString(R.string.settlement_share_chooser))
                    hostContext.startActivity(chooser)
                },
                modifier = Modifier.fillMaxWidth().height(52.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFEE500), contentColor = Color(0xFF191600))
            ) {
                Text(stringResource(R.string.settlement_share), fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)
            }

            OutlinedButton(
                onClick = onNewRound,
                modifier = Modifier.fillMaxWidth().height(46.dp),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.5.dp, Emerald)
            ) {
                Text(stringResource(R.string.settlement_new_round), color = Emerald, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            }

            // Hole by hole history
            SectionCard {
                Text(stringResource(R.string.settlement_history), color = Emerald, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
                if (!anyHistory) {
                    Text(stringResource(R.string.settlement_empty), fontSize = 13.sp, color = Muted)
                } else {
                    HistoryTable(settings, game, names, multipliers, onOpenHole)
                    Text(stringResource(R.string.settlement_legend), fontSize = 10.sp, color = Muted)
                }
            }
            Spacer(Modifier.height(6.dp))
        }
    }
}

@Composable
private fun HistoryTable(
    settings: Settings,
    game: GameData,
    names: List<String>,
    multipliers: List<Int>,
    onOpenHole: (Int) -> Unit
) {
    val ctx = LocalContext.current
    val cur = settings.currency
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Text("", fontSize = 10.sp, modifier = Modifier.width(30.dp))
            for (p in 0 until PLAYER_COUNT) {
                Text(
                    names[p],
                    fontSize = 10.sp,
                    color = Muted,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f)
                )
            }
            Text(
                stringResource(R.string.settlement_col_result),
                fontSize = 10.sp,
                color = Muted,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                modifier = Modifier.width(76.dp)
            )
        }
        game.holes.forEachIndexed { i, hole ->
            val res = evaluateHole(hole, settings.jokerScore)
            if (hole.sticks == null && hole.events.isEmpty()) return@forEachIndexed
            val mult = multipliers.getOrElse(i) { 1 }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xFFF7F4EC))
                    .clickable { onOpenHole(i) }
                    .padding(vertical = 4.dp, horizontal = 2.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.width(30.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("${i + 1}", fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, color = Ink)
                        if (mult > 1) Text("×$mult", fontSize = 9.sp, fontWeight = FontWeight.ExtraBold, color = GoldDeep)
                    }
                    val sticks = hole.sticks
                    for (p in 0 until PLAYER_COUNT) {
                        val inRed = res?.redTeam?.contains(p) == true
                        val inGreen = res?.greenTeam?.contains(p) == true
                        val cellBg = when {
                            sticks == null -> Color.Transparent
                            inRed -> RedTint
                            inGreen -> GreenTint
                            else -> Color.Transparent
                        }
                        val isJoker = sticks?.get(p) == Stick.JOKER
                        val shown = if (sticks != null) appliedScore(sticks, p, hole.scores[p], settings.jokerScore) else hole.scores[p]
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(horizontal = 1.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(cellBg)
                                .padding(vertical = 2.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                (if (isJoker) "⚫" else "") + scoreNum(shown),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = when {
                                    sticks == null -> Muted
                                    inRed -> RedTeam
                                    inGreen -> GreenTeam
                                    else -> Ink
                                }
                            )
                            if (isJoker) {
                                Text(stringResource(R.string.settlement_actual_short, scoreNum(hole.scores[p])), fontSize = 8.sp, color = Muted, maxLines = 1)
                            }
                        }
                    }
                    Box(Modifier.width(76.dp), contentAlignment = Alignment.Center) {
                        when {
                            res == null -> Text("—", fontSize = 11.sp, color = Muted)
                            res.winner == 1 -> Text(
                                stringResource(R.string.settlement_red_win_short, formatMoney(settings.stake * mult, cur)),
                                fontSize = 10.5.sp, fontWeight = FontWeight.ExtraBold, color = RedTeam, maxLines = 1
                            )
                            res.winner == 2 -> Text(
                                stringResource(R.string.settlement_green_win_short, formatMoney(settings.stake * mult, cur)),
                                fontSize = 10.5.sp, fontWeight = FontWeight.ExtraBold, color = GreenTeam, maxLines = 1
                            )
                            else -> Text(
                                stringResource(R.string.settlement_tie),
                                fontSize = 10.5.sp, fontWeight = FontWeight.ExtraBold, color = LoseRed, maxLines = 1
                            )
                        }
                    }
                }
                hole.events.forEach { ev ->
                    Text(
                        "· " + eventLine(ctx, ev, names, cur),
                        fontSize = 9.5.sp,
                        color = Muted,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(start = 30.dp, end = 4.dp)
                    )
                }
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// AdMob banner (test placeholder)
// ─────────────────────────────────────────────────────────────────────────────

@Composable
fun BannerAdView() {
    val host = LocalHostContext.current
    Box(
        modifier = Modifier.fillMaxWidth().background(PaperBg).navigationBarsPadding(),
        contentAlignment = Alignment.Center
    ) {
        AndroidView(
            modifier = Modifier.fillMaxWidth().height(50.dp),
            factory = {
                AdView(host).apply {
                    setAdSize(AdSize.BANNER)
                    // Golf Bbopgi AdMob banner unit "Bottom Banner" (hosungna.cpa@gmail.com / pub-2947983745736162)
                    adUnitId = "ca-app-pub-2947983745736162/2242263648"
                    layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                    loadAd(AdRequest.Builder().build())
                }
            }
        )
    }
}
