package com.hosungna.golfbbopgi

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import kotlin.random.Random

// ─────────────────────────────────────────────────────────────────────────────
// 골프 뽑기 (Golf Bbopgi) — pure game logic. No Android UI dependencies here so
// the rules stay transparent and mirror the Python test script in tools/.
// ─────────────────────────────────────────────────────────────────────────────

const val HOLE_COUNT = 18
const val PLAYER_COUNT = 4
const val MAX_MULTIPLIER = 1024

enum class Lang(val code: String) { KO("ko"), EN("en") }

enum class Currency(val defaultBuyIn: Int, val defaultStake: Int, val defaultPenalty: Int) {
    KRW(100000, 10000, 5000),
    USD(100, 10, 5)
}

fun Currency.symbol(): String = if (this == Currency.KRW) "₩" else "\$"

enum class Stick { RED, GREEN, JOKER }

// The exact 5-stick pool that is shuffled for every hole.
val StickPool: List<Stick> = listOf(Stick.RED, Stick.RED, Stick.GREEN, Stick.GREEN, Stick.JOKER)

enum class EventKind(val isBonus: Boolean) {
    OB(false),
    BUNKER(false),
    TRIPLE_PLUS(false),
    THREE_PUTT(false),
    HAZARD(false),
    DOUBLE_PLUS(false),
    TREE(false),
    CART_PATH(false),
    FIRST_GREEN(true),
    NEAREST(true),
    HOLE_IN_ONE(true)
}

data class HoleEvent(
    val kind: EventKind,
    val player: Int,
    val amount: Int,
    val deltas: List<Int> // per-player balance delta, always zero-sum
)

data class HoleEntry(
    val scores: List<Int> = listOf(0, 0, 0, 0), // actual entered scores (-2..+4)
    val sticks: List<Stick>? = null,            // assigned stick per player, null until drawn
    val events: List<HoleEvent> = emptyList(),  // 오빠시리즈 penalties / 딩동댕 bonuses
    val completed: Boolean = false              // "다음 홀로" pressed on this hole
)

data class GameData(
    val holes: List<HoleEntry> = List(HOLE_COUNT) { HoleEntry() },
    val currentHole: Int = 0,
    val maxHole: Int = 0, // furthest hole the foursome has reached
    val started: Boolean = false
)

data class Settings(
    val names: List<String> = listOf("", "", "", ""),
    val currency: Currency = Currency.USD,
    val buyIn: Int = 100,
    val stake: Int = 10,
    val penaltyAmount: Int = 5,
    val jokerScore: Int = 1, // +1 보기 (default), 0 파, -1 버디
    val oecdOn: Boolean = true,
    val presetSamsam: Boolean = true,
    val presetIsang: Boolean = false,
    val presetNado: Boolean = false,
    val presetDingdong: Boolean = false,
    val lang: Lang = Lang.KO
)

data class HoleResult(
    val redTeam: List<Int>,
    val greenTeam: List<Int>,
    val redTotal: Int,
    val greenTotal: Int,
    val winner: Int // 0 = tie, 1 = red team, 2 = green team
)

data class Transfer(val from: Int, val to: Int, val amount: Int)

// ── Draw ─────────────────────────────────────────────────────────────────────

/** Shuffles the exact 5-stick pool [Red, Red, Green, Green, Black Joker] and deals 4 unique sticks to players 0..3. */
fun drawSticks(random: Random = Random.Default): List<Stick> {
    val pool = StickPool.toMutableList()
    pool.shuffle(random)
    return pool.take(PLAYER_COUNT)
}

// ── Team formation & scoring ─────────────────────────────────────────────────

/**
 * Team rule:
 *  - 2 Red + 2 Green            → Red team vs Green team
 *  - 2 Red + 1 Green + Joker    → Red team vs (Green + Joker) team
 *  - 1 Red + 2 Green + Joker    → (Red + Joker) team vs Green team
 */
fun redTeamIndices(sticks: List<Stick>): List<Int> {
    val reds = (0 until PLAYER_COUNT).filter { sticks[it] == Stick.RED }
    val joker = (0 until PLAYER_COUNT).firstOrNull { sticks[it] == Stick.JOKER }
    return if (reds.size == 2 || joker == null) reds else (reds + joker).sorted()
}

fun greenTeamIndices(sticks: List<Stick>): List<Int> {
    val red = redTeamIndices(sticks).toSet()
    return (0 until PLAYER_COUNT).filter { it !in red }
}

/** The score that actually counts toward the team total (Joker uses the selected joker score). */
fun appliedScore(sticks: List<Stick>, player: Int, actual: Int, jokerScore: Int): Int =
    if (sticks[player] == Stick.JOKER) jokerScore else actual

/** Returns null until the sticks have been drawn for this hole. */
fun evaluateHole(hole: HoleEntry, jokerScore: Int): HoleResult? {
    val sticks = hole.sticks ?: return null
    val red = redTeamIndices(sticks)
    val green = greenTeamIndices(sticks)
    val redTotal = red.sumOf { appliedScore(sticks, it, hole.scores[it], jokerScore) }
    val greenTotal = green.sumOf { appliedScore(sticks, it, hole.scores[it], jokerScore) }
    val winner = when {
        redTotal < greenTotal -> 1
        greenTotal < redTotal -> 2
        else -> 0
    }
    return HoleResult(red, green, redTotal, greenTotal, winner)
}

/**
 * 배판 carryover multiplier per hole: a tied (completed) hole doubles the next hole's
 * multiplier (×2, ×4, …); a decided hole resets it to ×1.
 */
fun holeMultipliers(holes: List<HoleEntry>, jokerScore: Int): List<Int> {
    val out = IntArray(holes.size)
    var carry = 1
    for (i in holes.indices) {
        out[i] = carry
        val h = holes[i]
        if (h.completed) {
            val res = evaluateHole(h, jokerScore)
            carry = if (res != null && res.winner == 0) minOf(carry * 2, MAX_MULTIPLIER) else 1
        }
    }
    return out.toList()
}

/**
 * Net balance change produced by one hole:
 *  - winning 2 players each earn stake × multiplier, losing 2 players each pay it
 *  - tied holes pay nothing (only the next hole's multiplier doubles)
 *  - recorded penalty / bonus events are always applied
 */
fun holeBalanceDeltas(hole: HoleEntry, multiplier: Int, jokerScore: Int, stake: Int): List<Int> {
    val d = IntArray(PLAYER_COUNT)
    val res = evaluateHole(hole, jokerScore)
    if (res != null && res.winner != 0) {
        val amount = stake * multiplier
        res.redTeam.forEach { d[it] += if (res.winner == 1) amount else -amount }
        res.greenTeam.forEach { d[it] += if (res.winner == 2) amount else -amount }
    }
    hole.events.forEach { ev -> for (p in 0 until PLAYER_COUNT) d[p] += ev.deltas[p] }
    return d.toList()
}

/** Live net profit/loss per player across all drawn holes + all recorded events (zero-sum). */
fun computeBalances(game: GameData, settings: Settings): List<Int> {
    val mults = holeMultipliers(game.holes, settings.jokerScore)
    val bal = IntArray(PLAYER_COUNT)
    game.holes.forEachIndexed { i, hole ->
        val d = holeBalanceDeltas(hole, mults[i], settings.jokerScore, settings.stake)
        for (p in 0 until PLAYER_COUNT) bal[p] += d[p]
    }
    return bal.toList()
}

/** OECD badge: net profit has recovered the full buy-in (net balance after starting pot >= 0). */
fun isOecdQualified(balance: Int, settings: Settings): Boolean = settings.oecdOn && balance >= settings.buyIn

// ── 오빠시리즈 penalties & 딩동댕 bonuses ─────────────────────────────────────

/** Splits [total] into [count] integer shares; the first `total % count` shares get +1 so the sum is exact. */
fun splitAmount(total: Int, count: Int): List<Int> {
    if (count <= 0) return emptyList()
    val base = total / count
    val rem = total % count
    return (0 until count).map { base + if (it < rem) 1 else 0 }
}

/** Penalty recipients: non-OECD players among the other 3; if none, the other 3 players. */
fun penaltyRecipients(player: Int, balances: List<Int>, buyIn: Int): List<Int> {
    val others = (0 until PLAYER_COUNT).filter { it != player }
    val nonOecd = others.filter { balances[it] < buyIn }
    return if (nonOecd.isNotEmpty()) nonOecd else others
}

/** Penalty: OECD player pays [amount]; it is split among non-OECD players (or the other 3). */
fun makePenaltyEvent(player: Int, kind: EventKind, amount: Int, balances: List<Int>, buyIn: Int): HoleEvent {
    val recipients = penaltyRecipients(player, balances, buyIn)
    val shares = splitAmount(amount, recipients.size)
    val d = IntArray(PLAYER_COUNT)
    d[player] -= amount
    recipients.forEachIndexed { idx, r -> d[r] += shares[idx] }
    return HoleEvent(kind = kind, player = player, amount = amount, deltas = d.toList())
}

/** 딩동댕 bonus: player receives [amount]; the other 3 players split the payment. */
fun makeBonusEvent(player: Int, kind: EventKind, amount: Int): HoleEvent {
    val payers = (0 until PLAYER_COUNT).filter { it != player }
    val shares = splitAmount(amount, payers.size)
    val d = IntArray(PLAYER_COUNT)
    d[player] += amount
    payers.forEachIndexed { idx, p -> d[p] -= shares[idx] }
    return HoleEvent(kind = kind, player = player, amount = amount, deltas = d.toList())
}

/** Penalty chip kinds enabled by the 오빠시리즈 preset toggles. */
fun enabledPenaltyChips(s: Settings): List<EventKind> {
    val out = LinkedHashSet<EventKind>()
    if (s.presetSamsam) out += listOf(EventKind.OB, EventKind.BUNKER, EventKind.TRIPLE_PLUS, EventKind.THREE_PUTT, EventKind.HAZARD)
    if (s.presetIsang) out += listOf(EventKind.OB, EventKind.BUNKER, EventKind.DOUBLE_PLUS, EventKind.THREE_PUTT, EventKind.HAZARD)
    if (s.presetNado) out += listOf(EventKind.TREE, EventKind.CART_PATH)
    return out.toList()
}

/** 딩동댕 bonus kinds (shown for every player when the preset is on). */
fun enabledBonusChips(s: Settings): List<EventKind> =
    if (s.presetDingdong) listOf(EventKind.FIRST_GREEN, EventKind.NEAREST, EventKind.HOLE_IN_ONE) else emptyList()

// ── Settlement transfers ─────────────────────────────────────────────────────

/** Greedy settlement: pairs the biggest debtor with the biggest creditor; at most 3 transfers for 4 players. */
fun settlementTransfers(balances: List<Int>): List<Transfer> {
    val rem = balances.toMutableList()
    val out = mutableListOf<Transfer>()
    while (true) {
        val debtor = rem.indices.filter { rem[it] < 0 }.minByOrNull { rem[it] } ?: break
        val creditor = rem.indices.filter { rem[it] > 0 }.maxByOrNull { rem[it] } ?: break
        val amount = minOf(-rem[debtor], rem[creditor])
        out += Transfer(debtor, creditor, amount)
        rem[debtor] += amount
        rem[creditor] -= amount
    }
    return out
}

// ── Formatting ───────────────────────────────────────────────────────────────

fun formatMoney(amount: Int, currency: Currency, signed: Boolean = false): String {
    val body = String.format(Locale.US, "%,d", kotlin.math.abs(amount))
    val sign = when {
        amount > 0 && signed -> "+"
        amount < 0 -> "-"
        else -> ""
    }
    return sign + currency.symbol() + body
}

fun scoreNum(score: Int): String = if (score > 0) "+$score" else "$score"

fun scoreLabelRes(score: Int): Int = when {
    score <= -2 -> R.string.score_eagle
    score == -1 -> R.string.score_birdie
    score == 0 -> R.string.score_par
    score == 1 -> R.string.score_bogey
    score == 2 -> R.string.score_double
    score == 3 -> R.string.score_triple
    else -> R.string.score_quad
}

fun jokerOptionLabelRes(jokerScore: Int): Int = when (jokerScore) {
    1 -> R.string.joker_bogey
    -1 -> R.string.joker_birdie
    else -> R.string.joker_par
}

fun eventLabelRes(kind: EventKind): Int = when (kind) {
    EventKind.OB -> R.string.ev_ob
    EventKind.BUNKER -> R.string.ev_bunker
    EventKind.TRIPLE_PLUS -> R.string.ev_triple
    EventKind.DOUBLE_PLUS -> R.string.ev_double
    EventKind.THREE_PUTT -> R.string.ev_three_putt
    EventKind.HAZARD -> R.string.ev_hazard
    EventKind.TREE -> R.string.ev_tree
    EventKind.CART_PATH -> R.string.ev_cart_path
    EventKind.FIRST_GREEN -> R.string.ev_first_green
    EventKind.NEAREST -> R.string.ev_nearest
    EventKind.HOLE_IN_ONE -> R.string.ev_hole_in_one
}

/** Localized player names: falls back to 플레이어 N / Player N when the field is blank. */
fun resolvedNames(settings: Settings, context: Context): List<String> =
    (0 until PLAYER_COUNT).map { i ->
        settings.names.getOrNull(i)?.takeIf { it.isNotBlank() } ?: context.getString(R.string.player_n, i + 1)
    }

/** Currency toggle: swaps untouched default amounts ($100/$10/$5 ↔ ₩100,000/₩10,000/₩5,000). */
fun switchCurrency(s: Settings, newCurrency: Currency): Settings {
    if (s.currency == newCurrency) return s
    val old = s.currency
    return s.copy(
        currency = newCurrency,
        buyIn = if (s.buyIn == old.defaultBuyIn) newCurrency.defaultBuyIn else s.buyIn,
        stake = if (s.stake == old.defaultStake) newCurrency.defaultStake else s.stake,
        penaltyAmount = if (s.penaltyAmount == old.defaultPenalty) newCurrency.defaultPenalty else s.penaltyAmount
    )
}

fun buildEventMessage(context: Context, ev: HoleEvent, names: List<String>, currency: Currency): String {
    val label = context.getString(eventLabelRes(ev.kind))
    return if (ev.kind.isBonus) {
        val payers = (0 until PLAYER_COUNT).filter { ev.deltas[it] < 0 }
            .joinToString(", ") { "${names[it]} ${formatMoney(ev.deltas[it], currency, signed = true)}" }
        context.getString(R.string.snackbar_bonus, label, formatMoney(ev.amount, currency, signed = true), payers)
    } else {
        val receivers = (0 until PLAYER_COUNT).filter { ev.deltas[it] > 0 }
            .joinToString(", ") { "${names[it]} ${formatMoney(ev.deltas[it], currency, signed = true)}" }
        context.getString(R.string.snackbar_penalty, label, formatMoney(-ev.amount, currency, signed = true), receivers)
    }
}

/** One line of an event, e.g. "오비 벌금 -$5 → P3 +$3, P4 +$2" or "니어 보너스 +$5 ← P1 -$2, P3 -$2, P4 -$1". */
fun eventLine(context: Context, ev: HoleEvent, names: List<String>, currency: Currency): String =
    buildEventMessage(context, ev, names, currency)

/** Plain-text settlement for KakaoTalk group chat / SMS (Intent.ACTION_SEND). */
fun buildShareText(context: Context, settings: Settings, game: GameData): String {
    val names = resolvedNames(settings, context)
    val mults = holeMultipliers(game.holes, settings.jokerScore)
    val balances = computeBalances(game, settings)
    val transfers = settlementTransfers(balances)
    val cur = settings.currency
    val sb = StringBuilder()
    sb.append(context.getString(R.string.share_header)).append("\n")
    sb.append(
        context.getString(
            R.string.share_config,
            formatMoney(settings.buyIn, cur),
            formatMoney(settings.stake, cur),
            formatMoney(settings.penaltyAmount, cur),
            "${context.getString(jokerOptionLabelRes(settings.jokerScore))} (${scoreNum(settings.jokerScore)})"
        )
    ).append("\n")

    var wroteHole = false
    game.holes.forEachIndexed { i, hole ->
        val res = evaluateHole(hole, settings.jokerScore)
        if (hole.sticks == null && hole.events.isEmpty()) return@forEachIndexed
        wroteHole = true
        val mult = mults[i]
        val line = StringBuilder()
        line.append(context.getString(R.string.share_hole, i + 1)).append(" ×").append(mult)
        if (res != null) {
            val sticks = hole.sticks!!
            fun playerToken(p: Int): String {
                val actual = scoreNum(hole.scores[p])
                return if (sticks[p] == Stick.JOKER) {
                    "${names[p]} $actual${context.getString(R.string.share_joker, scoreNum(settings.jokerScore))}"
                } else {
                    "${names[p]} $actual"
                }
            }
            line.append(" | 🔴 ").append(res.redTeam.joinToString(" ") { playerToken(it) }).append(" = ").append(scoreNum(res.redTotal))
            line.append(" | 🟢 ").append(res.greenTeam.joinToString(" ") { playerToken(it) }).append(" = ").append(scoreNum(res.greenTotal))
            line.append(" | ")
            val amount = formatMoney(settings.stake * mult, cur)
            line.append(
                when (res.winner) {
                    1 -> context.getString(R.string.share_win_red, amount)
                    2 -> context.getString(R.string.share_win_green, amount)
                    else -> context.getString(R.string.share_tie)
                }
            )
        }
        sb.append(line).append("\n")
        hole.events.forEach { ev ->
            sb.append("  · ").append(eventLine(context, ev, names, cur)).append("\n")
        }
    }
    if (!wroteHole) sb.append(context.getString(R.string.settlement_empty)).append("\n")

    sb.append("\n")
    sb.append(context.getString(R.string.share_final, formatMoney(settings.buyIn, cur))).append("\n")
    for (p in 0 until PLAYER_COUNT) {
        val line = StringBuilder()
        line.append(names[p]).append("  ").append(formatMoney(balances[p], cur, signed = true))
        if (isOecdQualified(balances[p], settings)) line.append("  ").append(context.getString(R.string.oecd_badge)).append(" ✓")
        sb.append(line).append("\n")
    }
    if (transfers.isNotEmpty()) {
        sb.append("\n").append(context.getString(R.string.share_transfers)).append("\n")
        transfers.forEach { t ->
            sb.append(context.getString(R.string.share_transfer, names[t.from], names[t.to], formatMoney(t.amount, cur))).append("\n")
        }
    }
    return sb.toString().trimEnd()
}

// ── Persistence (SharedPreferences + org.json, zero extra dependencies) ──────

fun settingsToJson(s: Settings): String {
    val o = JSONObject()
    val arr = JSONArray()
    s.names.forEach { arr.put(it) }
    o.put("names", arr)
    o.put("currency", s.currency.name)
    o.put("buyIn", s.buyIn)
    o.put("stake", s.stake)
    o.put("penaltyAmount", s.penaltyAmount)
    o.put("jokerScore", s.jokerScore)
    o.put("oecdOn", s.oecdOn)
    o.put("presetSamsam", s.presetSamsam)
    o.put("presetIsang", s.presetIsang)
    o.put("presetNado", s.presetNado)
    o.put("presetDingdong", s.presetDingdong)
    o.put("lang", s.lang.name)
    return o.toString()
}

fun settingsFromJson(json: String): Settings = try {
    val o = JSONObject(json)
    val namesArr = o.optJSONArray("names")
    val names = (0 until PLAYER_COUNT).map { i ->
        if (namesArr != null && i < namesArr.length()) namesArr.optString(i, "") else ""
    }
    val currency = runCatching { Currency.valueOf(o.optString("currency", "USD")) }.getOrDefault(Currency.USD)
    val lang = runCatching { Lang.valueOf(o.optString("lang", "KO")) }.getOrDefault(Lang.KO)
    Settings(
        names = names,
        currency = currency,
        buyIn = o.optInt("buyIn", currency.defaultBuyIn).coerceAtLeast(1),
        stake = o.optInt("stake", currency.defaultStake).coerceAtLeast(1),
        penaltyAmount = o.optInt("penaltyAmount", currency.defaultPenalty).coerceAtLeast(1),
        jokerScore = o.optInt("jokerScore", 1).coerceIn(-1, 1),
        oecdOn = o.optBoolean("oecdOn", true),
        presetSamsam = o.optBoolean("presetSamsam", true),
        presetIsang = o.optBoolean("presetIsang", false),
        presetNado = o.optBoolean("presetNado", false),
        presetDingdong = o.optBoolean("presetDingdong", false),
        lang = lang
    )
} catch (_: Exception) {
    Settings()
}

fun gameToJson(g: GameData): String {
    val root = JSONObject()
    root.put("currentHole", g.currentHole)
    root.put("maxHole", g.maxHole)
    root.put("started", g.started)
    val holesArr = JSONArray()
    g.holes.forEach { h ->
        val ho = JSONObject()
        val sc = JSONArray()
        h.scores.forEach { sc.put(it) }
        ho.put("scores", sc)
        h.sticks?.let { sticks -> ho.put("sticks", sticks.joinToString("") { it.name.substring(0, 1) }) }
        ho.put("completed", h.completed)
        val evArr = JSONArray()
        h.events.forEach { e ->
            val dArr = JSONArray()
            e.deltas.forEach { dArr.put(it) }
            evArr.put(
                JSONObject()
                    .put("kind", e.kind.name)
                    .put("player", e.player)
                    .put("amount", e.amount)
                    .put("deltas", dArr)
            )
        }
        ho.put("events", evArr)
        holesArr.put(ho)
    }
    root.put("holes", holesArr)
    return root.toString()
}

fun gameFromJson(json: String): GameData = try {
    val root = JSONObject(json)
    val holesArr = root.optJSONArray("holes")
    val holes = (0 until HOLE_COUNT).map { i ->
        val ho = holesArr?.optJSONObject(i) ?: return@map HoleEntry()
        val scoresArr = ho.optJSONArray("scores")
        val scores = (0 until PLAYER_COUNT).map { p -> (scoresArr?.optInt(p, 0) ?: 0).coerceIn(-2, 4) }
        val stickStr = ho.optString("sticks", "")
        val sticks: List<Stick>? = if (stickStr.length == PLAYER_COUNT) {
            stickStr.map { ch ->
                when (ch) {
                    'R' -> Stick.RED
                    'G' -> Stick.GREEN
                    else -> Stick.JOKER
                }
            }
        } else null
        val events = mutableListOf<HoleEvent>()
        val evArr = ho.optJSONArray("events")
        if (evArr != null) {
            for (k in 0 until evArr.length()) {
                val eo = evArr.optJSONObject(k) ?: continue
                val kind = runCatching { EventKind.valueOf(eo.optString("kind")) }.getOrNull() ?: continue
                val dArr = eo.optJSONArray("deltas")
                val deltas = (0 until PLAYER_COUNT).map { p -> dArr?.optInt(p, 0) ?: 0 }
                events.add(
                    HoleEvent(
                        kind = kind,
                        player = eo.optInt("player", 0).coerceIn(0, PLAYER_COUNT - 1),
                        amount = eo.optInt("amount", 0),
                        deltas = deltas
                    )
                )
            }
        }
        HoleEntry(
            scores = scores,
            sticks = sticks,
            events = events,
            completed = ho.optBoolean("completed", false)
        )
    }
    GameData(
        holes = holes,
        currentHole = root.optInt("currentHole", 0).coerceIn(0, HOLE_COUNT - 1),
        maxHole = root.optInt("maxHole", 0).coerceIn(0, HOLE_COUNT - 1),
        started = root.optBoolean("started", false)
    )
} catch (_: Exception) {
    GameData()
}
