package com.hosungna.golfbbopgi

import android.content.Context
import android.content.SharedPreferences
import android.content.res.Configuration
import android.content.res.Resources
import android.os.Build
import android.os.Bundle
import android.os.LocaleList
import android.os.VibrationEffect
import android.os.Vibrator
import android.view.HapticFeedbackConstants
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List as ListIcon
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.lightColorScheme
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.AdSize
import com.google.android.gms.ads.AdView
import com.google.android.gms.ads.MobileAds
import java.text.DateFormat
import java.util.Date
import java.util.Locale
import kotlin.random.Random
import kotlinx.coroutines.delay

private const val PREFS_NAME = "golfbbopgi_prefs"
private const val KEY_SETTINGS = "settings_v2"
private const val KEY_SETTINGS_LEGACY = "settings_v1" // v1.0.0 — read once for name/lang/joker migration
private const val KEY_CURRENT = "current_v1"
private const val KEY_HISTORY = "history_v1"

// Masters Emerald & Brushed Gold
private val Emerald = Color(0xFF0B4D31)
private val EmeraldLight = Color(0xFF17724B)
private val Gold = Color(0xFFD8B86A)
private val PaperBg = Color(0xFFF3F0E7)
private val CardWhite = Color(0xFFFFFFFF)
private val Ink = Color(0xFF1E2A24)
private val Muted = Color(0xFF6B7168)
private val BorderSoft = Color(0xFFDDD7C6)

// Height of the 2×2 player-card grid (2 × 82dp cards + 9dp gap) — the cup stage matches it.
private val StageHeight = 173.dp

// Stick colors
private val RedStick = Color(0xFFC63D2F)
private val GreenStick = Color(0xFF1E8449)
private val JokerDark = Color(0xFF1C1C1C)

// Mystery stick (face-down) wood + stage colors
private val WoodLight = Color(0xFFE3B373)
private val WoodMid = Color(0xFFA46E3B)
private val WoodDark = Color(0xFF5B3A1D)
private val EmeraldDeep = Color(0xFF052A1A)
private val HighlightBg = Color(0xFFFFF8E6)

/** Host (Activity) context, kept outside the in-app localized context override. */
val LocalHostContext = staticCompositionLocalOf<Context> { error("Host context not provided") }

/**
 * Every visible label is read through this wrapper, built from a Context resolved for the
 * chosen in-app language (KO/EN) — never through Compose's stringResource resource cache.
 */
class LocalizedStrings(private val res: Resources) {
    fun get(id: Int, vararg args: Any): String =
        if (args.isEmpty()) res.getString(id) else res.getString(id, *args)
}

val LocalStrings = staticCompositionLocalOf<LocalizedStrings> { error("Localized strings not provided") }

/** Composable shorthand: the string for the active in-app language (KO or EN). */
@Composable
@ReadOnlyComposable
fun str(id: Int, vararg args: Any): String = LocalStrings.current.get(id, *args)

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
    var sticks by remember { mutableStateOf(loadCurrent(prefs)) }
    var history by remember { mutableStateOf(loadHistory(prefs)) }
    // In-progress interactive pick (5 mystery sticks + who picked which slot). Kept here so it
    // survives rotation (rememberSaveable) and the live KO | EN switch (outside key(lang)).
    var sessionCode by rememberSaveable { mutableStateOf("") }
    val session = remember(sessionCode) { sessionFromCode(sessionCode) }

    fun saveSettings(s: AppSettings) {
        settings = s
        prefs.edit().putString(KEY_SETTINGS, settingsToJson(s)).apply()
    }

    fun saveSticks(s: List<Stick>?) {
        sticks = s
        prefs.edit().putString(KEY_CURRENT, s?.let { sticksToCode(it) } ?: "").apply()
    }

    fun recordDraw(finalSticks: List<Stick>, names: List<String>) {
        val rec = DrawRecord(finalSticks, names, settings.jokerScore, System.currentTimeMillis())
        val next = addHistory(history, rec)
        history = next
        sticks = finalSticks
        prefs.edit()
            .putString(KEY_CURRENT, sticksToCode(finalSticks))
            .putString(KEY_HISTORY, historyToJson(next))
            .apply()
    }

    fun clearHistory() {
        history = emptyList()
        prefs.edit().remove(KEY_HISTORY).apply()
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
                DrawScreen(
                    settings = settings,
                    sticks = sticks,
                    history = history,
                    session = session,
                    onSettingsChange = { saveSettings(it) },
                    onSticksChange = { saveSticks(it) },
                    onSessionChange = { s -> sessionCode = s?.let { sessionToCode(it) } ?: "" },
                    onDrawComplete = { finalSticks, names -> recordDraw(finalSticks, names) },
                    onClearHistory = { clearHistory() }
                )
            }
        }
    }
}

/**
 * Wraps the UI in the chosen in-app language (KO or EN) so it switches live on every phone:
 *  - the Configuration carries the explicit Locale AND LocaleList and is provided via both
 *    LocalConfiguration and LocalContext (the stringResource helper reads LocalConfiguration),
 *  - every label goes through LocalStrings (Resources.getString on the localized context),
 *  - key(lang) discards the previous language's composition so no remembered text survives.
 */
@Composable
fun LocalizedContent(lang: Lang, content: @Composable () -> Unit) {
    val hostContext = LocalHostContext.current
    val config = remember(lang, hostContext) {
        val locale = if (lang == Lang.KO) Locale.KOREAN else Locale.ENGLISH
        Configuration(hostContext.resources.configuration).apply {
            setLocale(locale)
            setLocales(LocaleList(locale))
        }
    }
    val localized = remember(lang, hostContext, config) {
        hostContext.createConfigurationContext(config)
    }
    val strings = remember(localized) { LocalizedStrings(localized.resources) }
    CompositionLocalProvider(
        LocalContext provides localized,
        LocalConfiguration provides config,
        LocalStrings provides strings
    ) {
        key(lang) { content() }
    }
}

private fun loadSettings(prefs: SharedPreferences): AppSettings {
    prefs.getString(KEY_SETTINGS, null)?.let { json -> settingsFromJson(json)?.let { return it } }
    prefs.getString(KEY_SETTINGS_LEGACY, null)?.let { legacy -> settingsFromJson(legacy)?.let { return it } }
    return AppSettings()
}

private fun loadCurrent(prefs: SharedPreferences): List<Stick>? =
    prefs.getString(KEY_CURRENT, null)?.let { sticksFromCode(it) }

private fun loadHistory(prefs: SharedPreferences): List<DrawRecord> =
    historyFromJson(prefs.getString(KEY_HISTORY, null) ?: "")

// ─────────────────────────────────────────────────────────────────────────────
// ONE-SCREEN DRAW
// ─────────────────────────────────────────────────────────────────────────────

/** Screen phase of one draw: idle → shaking cup → picking 5 mystery sticks → complete. */
private enum class DrawPhase { IDLE, SHAKING, PICKING, COMPLETE }

/** What the top stage shows: the shaking cup, the 5 mystery sticks, or the 2×2 player grid. */
private enum class StageMode { CUP, PICK, GRID }

@Composable
fun DrawScreen(
    settings: AppSettings,
    sticks: List<Stick>?,
    history: List<DrawRecord>,
    session: PickSession?,
    onSettingsChange: (AppSettings) -> Unit,
    onSticksChange: (List<Stick>?) -> Unit,
    onSessionChange: (PickSession?) -> Unit,
    onDrawComplete: (List<Stick>, List<String>) -> Unit,
    onClearHistory: () -> Unit
) {
    val ctx = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val view = LocalView.current
    val vibrator = remember(ctx) { ctx.getSystemService(Vibrator::class.java) }

    val names = (0 until PLAYER_COUNT).map { i ->
        settings.names.getOrNull(i)?.takeIf { it.isNotBlank() } ?: str(R.string.player_n, i + 1)
    }

    var shaking by remember { mutableStateOf(false) }
    var quickAfterShake by remember { mutableStateOf(false) }
    var drawToken by remember { mutableStateOf(0) }
    var revealKey by remember { mutableStateOf(0) }
    var revealingSlot by remember { mutableStateOf<Int?>(null) }
    var revealNonce by remember { mutableStateOf(0) }
    var showHistory by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<Int?>(null) }

    val picking = !shaking && session != null && !session.isComplete
    val phase = when {
        shaking -> DrawPhase.SHAKING
        picking -> DrawPhase.PICKING
        sticks != null -> DrawPhase.COMPLETE
        else -> DrawPhase.IDLE
    }
    val stageMode = when (phase) {
        DrawPhase.SHAKING -> StageMode.CUP
        DrawPhase.PICKING -> StageMode.PICK
        else -> StageMode.GRID
    }

    // The just-picked stick flashes its color for ~0.45s, then settles into a masked taken back.
    LaunchedEffect(revealNonce) {
        if (revealNonce > 0) {
            delay(450)
            revealingSlot = null
        }
    }

    // Lands a finished session: saves the 4 picked sticks (+ history), pops the cards, reveal haptic.
    fun completeSession(final: PickSession) {
        val finalSticks = sticksFromSession(final) ?: return
        onDrawComplete(finalSticks, names)
        revealKey += 1
        shaking = false
        quickAfterShake = false
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        vibrate(vibrator, 90L)
    }

    fun startDraw(quick: Boolean) {
        if (shaking) return
        val fresh = PickSession(shuffledDeck(Random.Default))
        onSessionChange(fresh)
        revealingSlot = null
        quickAfterShake = quick
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        vibrate(vibrator, 35L)
        if (prefersReducedMotion(ctx)) {
            // System "Remove animations" is on: skip the cup shake — pick right away, or deal all.
            if (quick) completeSession(autoPickRemaining(fresh))
        } else {
            drawToken += 1
            shaking = true
        }
    }

    fun onShakeEnd() {
        shaking = false
        val s = session ?: return
        if (quickAfterShake) completeSession(autoPickRemaining(s))
    }

    fun pickStick(slot: Int) {
        val s = session ?: return
        if (shaking || s.isComplete || s.isTaken(slot) || slot !in s.deck.indices) return
        val next = pickSlot(s, slot)
        onSessionChange(next)
        revealingSlot = slot
        revealNonce += 1
        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK) // subtle pop
        vibrate(vibrator, 18L)
        if (next.isComplete) completeSession(next)
    }

    fun autoPickRest() {
        val s = session ?: return
        if (shaking || s.isComplete) return
        completeSession(autoPickRemaining(s))
    }

    fun resetAll() {
        if (shaking) return
        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        revealingSlot = null
        onSessionChange(null)
        onSticksChange(null)
    }

    Scaffold(
        containerColor = PaperBg,
        topBar = {
            TopBar(
                lang = settings.lang,
                onLangChange = { onSettingsChange(settings.copy(lang = it)) },
                onHistoryClick = { showHistory = true }
            )
        },
        bottomBar = { BannerAdView() }
    ) { inner ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(inner)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            // Stage: the shaking draw cup, the 5 fanned mystery sticks while picking, or the 2×2 grid
            AnimatedContent(
                targetState = stageMode,
                modifier = Modifier.fillMaxWidth(),
                transitionSpec = {
                    if (targetState == StageMode.CUP) {
                        // Grid → shaking cup: quick, snappy swap
                        (fadeIn(tween(110)) + scaleIn(initialScale = 0.86f, animationSpec = tween(150))) togetherWith
                            (fadeOut(tween(100)) + scaleOut(targetScale = 0.94f, animationSpec = tween(100)))
                    } else {
                        // Cup → sticks / drawn cards: springy reveal
                        (fadeIn(tween(180)) + scaleIn(
                            initialScale = 0.84f,
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioMediumBouncy,
                                stiffness = Spring.StiffnessMediumLow
                            )
                        )) togetherWith
                            (fadeOut(tween(160)) + scaleOut(targetScale = 1.06f, animationSpec = tween(160)))
                    }
                },
                label = "drawStage"
            ) { mode ->
                when (mode) {
                    StageMode.CUP -> DrawCupStage(
                        drawToken = drawToken,
                        onAnimationEnd = { onShakeEnd() },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(StageHeight)
                    )
                    StageMode.PICK -> {
                        val s = session
                        if (s != null) {
                            PickRowStage(
                                session = s,
                                names = names,
                                revealingSlot = revealingSlot,
                                onPick = { slot -> pickStick(slot) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(StageHeight)
                            )
                        } else {
                            Spacer(Modifier.fillMaxWidth().height(StageHeight))
                        }
                    }
                    StageMode.GRID -> PlayerGrid(
                        sticks = sticks,
                        names = names,
                        jokerScore = settings.jokerScore,
                        popSignal = if (picking) 0 else revealKey,
                        editEnabled = phase == DrawPhase.IDLE || phase == DrawPhase.COMPLETE,
                        onEdit = { editing = it }
                    )
                }
            }

            // While picking, each pick lands on the player's card in the 2×2 grid right below the row
            if (picking && session != null) {
                val partial: List<Stick?> = List(PLAYER_COUNT) { p -> session.stickOf(p) }
                PlayerGrid(
                    sticks = partial,
                    names = names,
                    jokerScore = settings.jokerScore,
                    popSignal = 0,
                    editEnabled = false,
                    highlightPlayer = session.turn,
                    waiting = true,
                    onEdit = {}
                )
            }

            // Team pairing readout: progress while picking, pairing + leftover once complete
            PairingCard(
                phase = phase,
                sticks = sticks,
                session = session,
                names = names,
                jokerScore = settings.jokerScore
            )

            // Joker score selector — 7 chips in 2 rows (4 + 3), always visible, change anytime
            JokerScoreCard(
                selected = settings.jokerScore,
                onSelect = { score -> onSettingsChange(settings.copy(jokerScore = score)) }
            )

            // Big tactile Draw button
            Button(
                onClick = { startDraw(quick = false) },
                enabled = phase == DrawPhase.IDLE || phase == DrawPhase.COMPLETE,
                modifier = Modifier.fillMaxWidth().height(72.dp),
                shape = RoundedCornerShape(20.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Emerald,
                    contentColor = Gold,
                    disabledContainerColor = EmeraldLight,
                    disabledContentColor = Gold.copy(alpha = 0.85f)
                ),
                border = BorderStroke(2.5.dp, Gold),
                elevation = ButtonDefaults.buttonElevation(defaultElevation = 4.dp, pressedElevation = 1.dp)
            ) {
                Text(
                    str(
                        when (phase) {
                            DrawPhase.SHAKING -> R.string.draw_shuffling
                            DrawPhase.PICKING -> R.string.draw_picking
                            DrawPhase.IDLE -> R.string.draw_button
                            DrawPhase.COMPLETE -> R.string.draw_again
                        }
                    ),
                    fontSize = 24.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 1.sp,
                    maxLines = 1
                )
            }

            // Small secondary action: Quick Draw when idle/done, Auto-pick rest while picking
            if (phase != DrawPhase.SHAKING) {
                TextButton(
                    onClick = { if (phase == DrawPhase.PICKING) autoPickRest() else startDraw(quick = true) },
                    modifier = Modifier.fillMaxWidth().height(40.dp),
                    contentPadding = PaddingValues(0.dp)
                ) {
                    Text(
                        str(if (phase == DrawPhase.PICKING) R.string.auto_pick_rest else R.string.quick_draw),
                        color = Emerald,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            // Optional 1-tap hide/reset (clears picks + colors, back to the resting cup)
            if (sticks != null || session != null) {
                OutlinedButton(
                    onClick = { resetAll() },
                    enabled = !shaking,
                    modifier = Modifier.fillMaxWidth().height(42.dp),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.5.dp, Emerald.copy(alpha = if (shaking) 0.35f else 0.75f)),
                    contentPadding = PaddingValues(0.dp)
                ) {
                    Text(
                        str(R.string.reset_hide),
                        color = Emerald.copy(alpha = if (shaking) 0.4f else 1f),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
            Spacer(Modifier.height(2.dp))
        }
    }

    if (showHistory) {
        HistorySheet(
            history = history,
            onClear = onClearHistory,
            onDismiss = { showHistory = false }
        )
    }

    editing?.let { idx ->
        EditNameDialog(
            initial = settings.names.getOrElse(idx) { "" },
            defaultLabel = str(R.string.player_n, idx + 1),
            onSave = { newName ->
                val list = settings.names.toMutableList()
                while (list.size < PLAYER_COUNT) list.add("")
                list[idx] = newName
                onSettingsChange(settings.copy(names = list))
            },
            onDismiss = { editing = null }
        )
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// Interactive pick: 5 fanned mystery sticks inside the emerald & gold stage
// ─────────────────────────────────────────────────────────────────────────────

@Composable
private fun PickRowStage(
    session: PickSession,
    names: List<String>,
    revealingSlot: Int?,
    onPick: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val prompt = if (session.isComplete) {
        str(R.string.pick_done)
    } else {
        str(R.string.pick_prompt, names.getOrElse(session.turn) { "" })
    }
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(20.dp))
            .background(Brush.verticalGradient(listOf(Emerald, EmeraldDeep)))
            .border(2.dp, Gold, RoundedCornerShape(20.dp))
            .padding(horizontal = 14.dp, vertical = 7.dp)
    ) {
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(
                prompt,
                color = Gold,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 14.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
            Row(
                modifier = Modifier.fillMaxWidth().weight(1f),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.Bottom
            ) {
                val center = (STICK_COUNT - 1) / 2f
                for (slot in session.deck.indices) {
                    val owner = session.picks.indexOf(slot) // player index, or -1 while still pickable
                    val taken = owner >= 0
                    val isRevealing = taken && revealingSlot == slot
                    val rot = (slot - center) * 3.5f // gentle fan: -7°, -3.5°, 0°, +3.5°, +7°
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .graphicsLayer {
                                rotationZ = rot
                                transformOrigin = TransformOrigin(0.5f, 0.92f)
                            },
                        contentAlignment = Alignment.BottomCenter
                    ) {
                        when {
                            isRevealing -> RevealedStick(
                                stick = session.deck[slot],
                                number = slot + 1,
                                modifier = Modifier.fillMaxWidth().height(112.dp)
                            )
                            taken -> MysteryStickBack(
                                number = slot + 1,
                                ownerInitial = names.getOrElse(owner) { "" }.take(1),
                                dim = true,
                                modifier = Modifier.fillMaxWidth().height(112.dp)
                            )
                            session.isComplete -> MysteryStickBack(
                                number = slot + 1,
                                ownerInitial = null,
                                dim = true,
                                modifier = Modifier.fillMaxWidth().height(112.dp)
                            )
                            else -> MysteryStickBack(
                                number = slot + 1,
                                ownerInitial = null,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(112.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable { onPick(slot) }
                            )
                        }
                    }
                }
            }
        }
    }
}

/** Face-down wooden mystery stick: gold-rimmed back with its slot number (1..5) and a big gold ?. */
@Composable
private fun MysteryStickBack(
    number: Int,
    ownerInitial: String?,
    modifier: Modifier = Modifier,
    dim: Boolean = false
) {
    Box(
        modifier = modifier
            .graphicsLayer { alpha = if (dim) 0.42f else 1f }
            .clip(RoundedCornerShape(14.dp))
            .background(
                Brush.verticalGradient(listOf(WoodLight, WoodMid, WoodDark)),
                RoundedCornerShape(14.dp)
            )
            .border(2.dp, Gold, RoundedCornerShape(14.dp)),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Box(
                Modifier.size(19.dp).clip(CircleShape).background(Gold),
                contentAlignment = Alignment.Center
            ) {
                Text("$number", color = Color(0xFF231A00), fontSize = 10.5.sp, fontWeight = FontWeight.ExtraBold)
            }
            if (ownerInitial == null) {
                Text("?", color = Gold, fontSize = 23.sp, fontWeight = FontWeight.ExtraBold)
            } else {
                Box(
                    Modifier.size(23.dp).clip(CircleShape).border(1.5.dp, Gold, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Text(ownerInitial, color = Color.White, fontSize = 11.5.sp, fontWeight = FontWeight.ExtraBold)
                }
                Text("✓", color = Gold, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
            }
        }
    }
}

/** The brief spring reveal: the picked stick turns over in its color (Red / Green / Black Joker ★). */
@Composable
private fun RevealedStick(
    stick: Stick,
    number: Int,
    modifier: Modifier = Modifier
) {
    val bg = when (stick) {
        Stick.RED -> RedStick
        Stick.GREEN -> GreenStick
        Stick.JOKER -> JokerDark
    }
    val fg = if (stick == Stick.JOKER) Gold else Color.White
    val glyph = when (stick) {
        Stick.RED -> "🔴"
        Stick.GREEN -> "🟢"
        Stick.JOKER -> "★"
    }
    val labelRes = when (stick) {
        Stick.RED -> R.string.stick_red
        Stick.GREEN -> R.string.stick_green
        Stick.JOKER -> R.string.stick_joker
    }
    val scale = remember { Animatable(0.72f) }
    LaunchedEffect(Unit) {
        scale.animateTo(
            targetValue = 1f,
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioMediumBouncy,
                stiffness = Spring.StiffnessMediumLow
            )
        )
    }
    Box(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale.value
                scaleY = scale.value
            }
            .clip(RoundedCornerShape(14.dp))
            .background(bg, RoundedCornerShape(14.dp))
            .border(2.5.dp, Gold, RoundedCornerShape(14.dp)),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Box(
                Modifier.size(19.dp).clip(CircleShape).background(Gold),
                contentAlignment = Alignment.Center
            ) {
                Text("$number", color = Color(0xFF231A00), fontSize = 10.5.sp, fontWeight = FontWeight.ExtraBold)
            }
            Text(glyph, color = fg, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold)
            Text(
                str(labelRes),
                color = fg,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1
            )
        }
    }
}

/** The 2×2 player card grid (top stage when idle/complete, or below the row while picking). */
@Composable
private fun PlayerGrid(
    sticks: List<Stick?>?,
    names: List<String>,
    jokerScore: Int,
    popSignal: Int,
    editEnabled: Boolean,
    onEdit: (Int) -> Unit,
    highlightPlayer: Int? = null,
    waiting: Boolean = false
) {
    Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
        for (row in 0 until 2) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                for (col in 0 until 2) {
                    val p = row * 2 + col
                    PlayerCard(
                        modifier = Modifier.weight(1f),
                        name = names.getOrElse(p) { "" },
                        stick = sticks?.getOrNull(p),
                        jokerScore = jokerScore,
                        popSignal = popSignal,
                        editEnabled = editEnabled,
                        highlighted = highlightPlayer == p,
                        waiting = waiting,
                        onEdit = { onEdit(p) }
                    )
                }
            }
        }
    }
}


// ─────────────────────────────────────────────────────────────────────────────
// Top bar
// ─────────────────────────────────────────────────────────────────────────────

@Composable
private fun TopBar(lang: Lang, onLangChange: (Lang) -> Unit, onHistoryClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(Emerald)
            .statusBarsPadding()
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                str(R.string.app_name),
                color = Color.White,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 21.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                str(R.string.tagline),
                color = Gold,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1
            )
        }
        TopBarIcon(Icons.AutoMirrored.Filled.ListIcon, str(R.string.history_title), enabled = true) { onHistoryClick() }
        Spacer(Modifier.width(4.dp))
        LangToggle(lang, onLangChange)
    }
}

@Composable
private fun TopBarIcon(icon: ImageVector, contentDescription: String, enabled: Boolean, onClick: () -> Unit) {
    // Exact 38dp box (M3 IconButton forces a 48dp minimum and crowds the compact top bar).
    Box(
        modifier = Modifier
            .size(38.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(Color.White.copy(alpha = 0.12f))
            .clickable(enabled = enabled) { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Icon(
            icon,
            contentDescription = contentDescription,
            tint = if (enabled) Gold else Color.White.copy(alpha = 0.32f),
            modifier = Modifier.size(21.dp)
        )
    }
}

@Composable
private fun LangToggle(lang: Lang, onChange: (Lang) -> Unit) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(13.dp))
            .border(1.dp, Gold.copy(alpha = 0.9f), RoundedCornerShape(13.dp)),
        verticalAlignment = Alignment.CenterVertically
    ) {
        listOf(Lang.KO, Lang.EN).forEach { option ->
            val selected = lang == option
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(13.dp))
                    .background(if (selected) Gold else Color.Transparent)
                    .clickable(enabled = !selected) { onChange(option) }
                    .padding(horizontal = 7.dp, vertical = 6.dp)
            ) {
                Text(
                    text = str(if (option == Lang.KO) R.string.lang_ko else R.string.lang_en),
                    color = if (selected) Color(0xFF1B1300) else Color.White,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 11.sp
                )
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// Player cards (2×2)
// ─────────────────────────────────────────────────────────────────────────────

@Composable
private fun PlayerCard(
    modifier: Modifier = Modifier,
    name: String,
    stick: Stick?,
    jokerScore: Int,
    popSignal: Int,
    editEnabled: Boolean,
    highlighted: Boolean = false,
    waiting: Boolean = false,
    onEdit: () -> Unit
) {
    val bg: Color = when (stick) {
        null -> if (highlighted) HighlightBg else CardWhite
        Stick.RED -> RedStick
        Stick.GREEN -> GreenStick
        Stick.JOKER -> JokerDark
    }
    val borderColor: Color = when {
        stick == Stick.RED -> RedStick
        stick == Stick.GREEN -> GreenStick
        stick == Stick.JOKER -> Gold
        highlighted -> Gold
        else -> BorderSoft
    }
    val fg: Color = if (stick == null) Ink else Color.White
    val borderWidth = if (stick == Stick.JOKER || highlighted) 2.5.dp else 1.5.dp

    // Scale pop when a draw lands (popSignal increments once per completed draw; 0 = no pop).
    val scale = remember { Animatable(1f) }
    LaunchedEffect(popSignal) {
        if (popSignal > 0) {
            scale.snapTo(0.84f)
            scale.animateTo(
                targetValue = 1f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMediumLow
                )
            )
        }
    }

    Surface(
        modifier = modifier
            .heightIn(min = 82.dp)
            .graphicsLayer {
                scaleX = scale.value
                scaleY = scale.value
            }
            .clip(RoundedCornerShape(18.dp))
            .clickable(enabled = editEnabled) { onEdit() },
        shape = RoundedCornerShape(18.dp),
        color = bg,
        border = BorderStroke(borderWidth, borderColor),
        shadowElevation = if (stick == null && !highlighted) 1.dp else 2.dp
    ) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    name,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 16.sp,
                    color = fg,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Icon(
                    Icons.Default.Edit,
                    contentDescription = str(R.string.edit_name_title),
                    tint = fg.copy(alpha = 0.7f),
                    modifier = Modifier.size(15.dp)
                )
            }
            if (stick == null) {
                val hint = when {
                    highlighted -> str(R.string.pick_turn_hint)
                    waiting -> str(R.string.pick_wait)
                    else -> str(R.string.tap_to_edit)
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(20.dp)
                            .clip(CircleShape)
                            .border(1.5.dp, if (highlighted) Gold else BorderSoft, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            "?",
                            color = if (highlighted) Emerald else Muted,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Text(
                        hint,
                        color = if (highlighted) Emerald else Muted,
                        fontSize = 10.5.sp,
                        fontWeight = if (highlighted) FontWeight.Bold else FontWeight.Normal,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            } else {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    StickBadge(stick)
                    if (stick == Stick.JOKER) JokerScorePill(jokerScore)
                }
            }
        }
    }
}


@Composable
private fun StickBadge(stick: Stick) {
    val label: String
    val bg: Color
    val border: Color
    val fg: Color
    when (stick) {
        Stick.RED -> {
            label = "🔴 " + str(R.string.stick_red)
            bg = Color.White.copy(alpha = 0.18f)
            border = Color.White.copy(alpha = 0.55f)
            fg = Color.White
        }
        Stick.GREEN -> {
            label = "🟢 " + str(R.string.stick_green)
            bg = Color.White.copy(alpha = 0.18f)
            border = Color.White.copy(alpha = 0.55f)
            fg = Color.White
        }
        else -> {
            label = "⭐ " + str(R.string.stick_joker)
            bg = Gold
            border = Gold
            fg = Color(0xFF231A00)
        }
    }
    Surface(shape = RoundedCornerShape(9.dp), color = bg, border = BorderStroke(1.dp, border)) {
        Text(
            label,
            fontSize = 11.sp,
            fontWeight = FontWeight.ExtraBold,
            color = fg,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 5.dp, vertical = 3.dp)
        )
    }
}

@Composable
private fun JokerScorePill(jokerScore: Int) {
    Surface(shape = RoundedCornerShape(9.dp), color = Color(0xFF2A2A2A), border = BorderStroke(1.2.dp, Gold)) {
        Text(
            // +5 uses the compact label ("양파 +5" / "Max +5") so badge + pill always fit a half-width card.
            str(jokerScoreChipRes(jokerScore)),
            fontSize = 11.sp,
            fontWeight = FontWeight.ExtraBold,
            color = Gold,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 5.dp, vertical = 3.dp)
        )
    }
}

/** Suffix shown in parentheses after the Joker team: "+1", "0" … and the named "양파 +5" / "Double Par +5" for +5. */
@Composable
private fun jokerSuffixText(score: Int): String {
    val doubleParLabel = str(R.string.joker_double_par)
    return jokerScoreSuffix(score, doubleParLabel)
}

// ─────────────────────────────────────────────────────────────────────────────
// Team pairing readout
// ─────────────────────────────────────────────────────────────────────────────

@Composable
private fun PairingCard(
    phase: DrawPhase,
    sticks: List<Stick>?,
    session: PickSession?,
    names: List<String>,
    jokerScore: Int
) {
    val hasResult = phase == DrawPhase.COMPLETE && sticks != null
    val jokerSuffix = jokerSuffixText(jokerScore)
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = CardWhite,
        border = BorderStroke(1.5.dp, if (hasResult) Gold else BorderSoft),
        shadowElevation = if (hasResult) 2.dp else 1.dp
    ) {
        Box(
            modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 12.dp, vertical = 9.dp),
            contentAlignment = Alignment.Center
        ) {
            when {
                phase == DrawPhase.SHAKING -> Text(
                    str(R.string.draw_shuffling),
                    color = Emerald,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 16.sp,
                    textAlign = TextAlign.Center
                )
                phase == DrawPhase.PICKING -> Text(
                    str(R.string.pick_progress, session?.picks?.size ?: 0, PLAYER_COUNT),
                    color = Emerald,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 15.sp,
                    textAlign = TextAlign.Center
                )
                sticks == null -> Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // Calm resting 뽑기 통 with its 5 sticks peeking out
                    DrawCup(modifier = Modifier.size(width = 58.dp, height = 62.dp))
                    Text(
                        str(R.string.draw_prompt),
                        color = Muted,
                        fontSize = 13.sp,
                        textAlign = TextAlign.Start,
                        lineHeight = 18.sp
                    )
                }
                else -> Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    val red = redTeamIndices(sticks)
                    val green = greenTeamIndices(sticks)
                    val annotated = buildAnnotatedString {
                        withStyle(SpanStyle(color = RedStick)) {
                            append("🔴 " + teamSideText(red, sticks, names, jokerSuffix))
                        }
                        withStyle(SpanStyle(color = Muted)) { append("   VS   ") }
                        withStyle(SpanStyle(color = GreenStick)) {
                            append("🟢 " + teamSideText(green, sticks, names, jokerSuffix))
                        }
                    }
                    Text(
                        text = annotated,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.ExtraBold,
                        textAlign = TextAlign.Center,
                        lineHeight = 21.sp
                    )
                    leftoverForSticks(sticks)?.let { leftover ->
                        Text(
                            str(R.string.pick_leftover, stickPlainLabel(leftover)),
                            color = Muted,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        }
    }
}

/** "🔴 빨강" / "🟢 초록" / "★ 조커" — plain label for the leftover stick line. */
@Composable
private fun stickPlainLabel(stick: Stick): String = when (stick) {
    Stick.RED -> "🔴 " + str(R.string.stick_red)
    Stick.GREEN -> "🟢 " + str(R.string.stick_green)
    Stick.JOKER -> "★ " + str(R.string.stick_joker)
}


/** e.g. "민수 · 🔴 ..." — names joined by dots, Joker prefixed with ⚫ and its team suffixed with the Joker score e.g. (+1) or (양파 +5). */
private fun teamSideText(indices: List<Int>, sticks: List<Stick>, names: List<String>, jokerSuffix: String): String {
    val members = indices.joinToString(" · ") { i ->
        val n = names.getOrElse(i) { "" }
        if (sticks.getOrNull(i) == Stick.JOKER) "⚫ $n" else n
    }
    return if (hasJoker(indices, sticks)) "$members ($jokerSuffix)" else members
}

// ─────────────────────────────────────────────────────────────────────────────
// Joker score selector
// ─────────────────────────────────────────────────────────────────────────────

@Composable
private fun JokerScoreCard(selected: Int, onSelect: (Int) -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = CardWhite,
        border = BorderStroke(1.dp, BorderSoft),
        shadowElevation = 1.dp
    ) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 9.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            Text(
                str(R.string.joker_score_label),
                color = Emerald,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 13.sp
            )
            // Row 1: 버디 -1 | 파 0 | 보기 +1 | 더블 +2  (4 equal chips)
            JokerScoreRow(JokerScoreOptions.take(4), selected, onSelect)
            // Row 2: 트리플 +3 | 쿼드 +4 | 양파 +5  (3 slightly wider chips)
            JokerScoreRow(JokerScoreOptions.drop(4), selected, onSelect)
        }
    }
}

@Composable
private fun JokerScoreRow(scores: List<Int>, selected: Int, onSelect: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        scores.forEach { score ->
            val isSelected = score == selected
            Surface(
                modifier = Modifier
                    .weight(1f)
                    .height(38.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .clickable { onSelect(score) },
                shape = RoundedCornerShape(11.dp),
                color = if (isSelected) Emerald else PaperBg,
                border = BorderStroke(if (isSelected) 1.5.dp else 1.dp, if (isSelected) Gold else BorderSoft)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        str(jokerScoreChipRes(score)),
                        color = if (isSelected) Color.White else Ink,
                        fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.SemiBold,
                        fontSize = 11.5.sp,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// Name edit dialog
// ─────────────────────────────────────────────────────────────────────────────

@Composable
private fun EditNameDialog(
    initial: String,
    defaultLabel: String,
    onSave: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var text by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CardWhite,
        title = {
            Text(
                str(R.string.edit_name_title),
                color = Emerald,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 17.sp
            )
        },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it.take(12) },
                singleLine = true,
                placeholder = { Text(defaultLabel, color = Muted, fontSize = 14.sp) },
                textStyle = LocalTextStyle.current.copy(fontSize = 16.sp, color = Ink, fontWeight = FontWeight.Bold)
            )
        },
        confirmButton = {
            TextButton(onClick = {
                onSave(text.trim().take(12))
                onDismiss()
            }) {
                Text(str(R.string.save), color = Emerald, fontWeight = FontWeight.ExtraBold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(str(R.string.cancel), color = Muted)
            }
        }
    )
}

// ─────────────────────────────────────────────────────────────────────────────
// History modal sheet (last 10 draws + clear)
// ─────────────────────────────────────────────────────────────────────────────

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HistorySheet(history: List<DrawRecord>, onClear: () -> Unit, onDismiss: () -> Unit) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = CardWhite,
        contentColor = Ink,
        shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp)
    ) {
        Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    str(R.string.history_title),
                    color = Emerald,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 17.sp,
                    modifier = Modifier.weight(1f)
                )
                if (history.isNotEmpty()) {
                    TextButton(onClick = onClear) {
                        Text(str(R.string.history_clear), color = RedStick, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    }
                }
            }
            if (history.isEmpty()) {
                Text(
                    str(R.string.history_empty),
                    color = Muted,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(vertical = 22.dp)
                )
            } else {
                history.take(HISTORY_MAX).forEachIndexed { i, rec ->
                    if (i > 0) HorizontalDivider(color = BorderSoft.copy(alpha = 0.6f))
                    HistoryRow(rec)
                }
            }
        }
    }
}

@Composable
private fun HistoryRow(rec: DrawRecord) {
    val red = redTeamIndices(rec.sticks)
    val green = greenTeamIndices(rec.sticks)
    val jokerSuffix = jokerSuffixText(rec.jokerScore)
    Column(Modifier.fillMaxWidth().padding(vertical = 9.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(
            formatTime(rec.timeMillis, LocalConfiguration.current.locales[0]),
            fontSize = 10.5.sp,
            color = Muted,
            fontWeight = FontWeight.Medium
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                "🔴 " + teamSideText(red, rec.sticks, rec.names, jokerSuffix),
                color = RedStick,
                fontSize = 13.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Text(
                "🟢 " + teamSideText(green, rec.sticks, rec.names, jokerSuffix),
                color = GreenStick,
                fontSize = 13.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

private fun formatTime(millis: Long, locale: Locale): String {
    if (millis <= 0L) return ""
    return try {
        DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT, locale).format(Date(millis))
    } catch (_: Exception) {
        ""
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// Haptics
// ─────────────────────────────────────────────────────────────────────────────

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
        // Haptics are optional; never crash the draw.
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// AdMob banner (real Golf Bbopgi banner unit)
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
