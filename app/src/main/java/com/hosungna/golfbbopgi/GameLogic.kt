package com.hosungna.golfbbopgi

import org.json.JSONArray
import org.json.JSONObject
import kotlin.random.Random

// ─────────────────────────────────────────────────────────────────────────────
// 골프 뽑기 (Golf Bbopgi) v1.0.5 — pure one-screen color-draw logic.
// No Android UI dependencies here so the rules stay transparent and mirror the
// Python test script in tools/.
// ─────────────────────────────────────────────────────────────────────────────

const val PLAYER_COUNT = 4
const val STICK_COUNT = 5 // the whole pool is dealt as 5 mystery sticks (4 picked + 1 leftover)
const val HISTORY_MAX = 10
const val MIN_JOKER_SCORE = -1
const val MAX_JOKER_SCORE = 5 // 양파 +5 (Double Par +5)
const val DOUBLE_PAR_JOKER_SCORE = MAX_JOKER_SCORE
const val DEFAULT_JOKER_SCORE = 1 // 보기 +1

enum class Lang(val code: String) { KO("ko"), EN("en") }

enum class Stick { RED, GREEN, JOKER }

// The exact 5-stick pool that is shuffled for every draw.
val StickPool: List<Stick> = listOf(Stick.RED, Stick.RED, Stick.GREEN, Stick.GREEN, Stick.JOKER)

// Joker score chips: Birdie -1, Par 0, Bogey +1 (default), Double +2, Triple +3, Quad +4, 양파 +5.
val JokerScoreOptions: List<Int> = listOf(-1, 0, 1, 2, 3, 4, 5)

data class AppSettings(
    val names: List<String> = listOf("", "", "", ""), // blank → localized "Player N" default
    val jokerScore: Int = DEFAULT_JOKER_SCORE,
    val lang: Lang = Lang.KO
)

data class DrawRecord(
    val sticks: List<Stick>,
    val names: List<String>,
    val jokerScore: Int,
    val timeMillis: Long
)

// ── Draw ─────────────────────────────────────────────────────────────────────

/** Shuffles the exact 5-stick pool [Red, Red, Green, Green, Black Joker] and deals 4 unique sticks to players 0..3. */
fun drawSticks(random: Random = Random.Default): List<Stick> {
    val pool = StickPool.toMutableList()
    pool.shuffle(random)
    return pool.take(PLAYER_COUNT)
}

// ── Interactive "pick your own stick" (v1.0.5) ──────────────────────────────

/** The 5-stick deck in slot order (slots 0..4), shuffled from the exact pool [R, R, G, G, J]. */
fun shuffledDeck(random: Random = Random.Default): List<Stick> =
    StickPool.toMutableList().also { it.shuffle(random) }

/** True when [deck] is exactly the 5-stick pool in some order (2 Red, 2 Green, 1 Joker). */
fun isValidDeck(deck: List<Stick>): Boolean =
    deck.size == STICK_COUNT &&
        deck.count { it == Stick.RED } == 2 &&
        deck.count { it == Stick.GREEN } == 2 &&
        deck.count { it == Stick.JOKER } == 1

/**
 * One interactive draw in progress: the 5 shuffled mystery sticks in slot order plus the
 * slot each player tapped so far — `picks[p]` is the slot player p took (players 0..3 pick
 * in turn). Nobody can take a slot twice and the last free slot is the leftover stick.
 */
data class PickSession(
    val deck: List<Stick>,
    val picks: List<Int> = emptyList()
) {
    /** The player whose turn it is (0..3), or [PLAYER_COUNT] once everyone has picked. */
    val turn: Int get() = picks.size

    val isComplete: Boolean get() = picks.size >= PLAYER_COUNT

    /** Slots that are still face-down and pickable, in slot order. */
    val remainingSlots: List<Int> get() = deck.indices.filter { it !in picks }

    /** The single stick nobody picked — only once all 4 players have picked. */
    val leftover: Stick? get() = if (isComplete) remainingSlots.singleOrNull()?.let { deck[it] } else null

    fun isTaken(slot: Int): Boolean = slot in picks

    /** The slot player [player] picked, or null if that player has not picked yet. */
    fun slotOf(player: Int): Int? = picks.getOrNull(player)

    /** The stick player [player] picked, or null if that player has not picked yet. */
    fun stickOf(player: Int): Stick? = picks.getOrNull(player)?.let { deck.getOrNull(it) }
}

/**
 * Applies one player's tap on [slot]. Returns the same session untouched when the pick is
 * invalid (slot out of range, already taken, or the draw is already complete).
 */
fun pickSlot(session: PickSession, slot: Int): PickSession =
    if (session.isComplete || slot !in session.deck.indices || session.isTaken(slot)) session
    else session.copy(picks = session.picks + slot)

/**
 * Auto-pick ("나머지 자동 뽑기" / Quick Draw): each player still waiting takes the lowest
 * free slot in turn order. The last free slot stays as the leftover stick.
 */
fun autoPickRemaining(session: PickSession): PickSession {
    var s = session
    while (!s.isComplete) {
        val slot = s.remainingSlots.firstOrNull() ?: break
        s = pickSlot(s, slot)
    }
    return s
}

/** The 4 sticks per player (0..3) once everyone has picked; null while picking is still in progress. */
fun sticksFromSession(session: PickSession): List<Stick>? =
    if (!session.isComplete) null else session.picks.map { session.deck[it] }

/** The single stick left out of a 4-stick draw, derived from the pool minus [sticks] (null if invalid). */
fun leftoverForSticks(sticks: List<Stick>): Stick? {
    val left = StickPool.toMutableList()
    for (s in sticks) {
        if (!left.remove(s)) return null
    }
    return left.singleOrNull()
}

/** Compact persistence code for an in-progress session: "RGGRJ" or "RGGRJ:2,0,4" (deck + picked slots). */
fun sessionToCode(session: PickSession): String {
    val deckCode = sticksToCode(session.deck)
    return if (session.picks.isEmpty()) deckCode else deckCode + ":" + session.picks.joinToString(",")
}

/** Parses [sessionToCode]'s output back; returns null for anything that is not a valid deck + picks. */
fun sessionFromCode(code: String): PickSession? {
    if (code.isEmpty()) return null
    val parts = code.split(":", limit = 2)
    val deckStr = parts[0]
    if (deckStr.length != STICK_COUNT) return null
    val deck = mutableListOf<Stick>()
    for (ch in deckStr) {
        deck += when (ch) {
            'R' -> Stick.RED
            'G' -> Stick.GREEN
            'J' -> Stick.JOKER
            else -> return null
        }
    }
    if (!isValidDeck(deck)) return null
    val picks = mutableListOf<Int>()
    if (parts.size == 2 && parts[1].isNotEmpty()) {
        for (part in parts[1].split(",")) {
            val slot = part.toIntOrNull() ?: return null
            if (slot !in deck.indices || slot in picks || picks.size >= PLAYER_COUNT) return null
            picks += slot
        }
    }
    return PickSession(deck, picks)
}

// ── Team pairing ─────────────────────────────────────────────────────────────

/**
 * Team rule (always 2 vs 2):
 *  - 2 Red + 2 Green            → Red team vs Green team
 *  - 2 Red + 1 Green + Joker    → Red team vs (Green + Joker) team
 *  - 1 Red + 2 Green + Joker    → (Red + Joker) team vs Green team
 */
fun redTeamIndices(sticks: List<Stick>): List<Int> {
    val reds = (0 until PLAYER_COUNT).filter { sticks.getOrNull(it) == Stick.RED }
    val joker = (0 until PLAYER_COUNT).firstOrNull { sticks.getOrNull(it) == Stick.JOKER }
    return if (reds.size == 2 || joker == null) reds else (reds + joker).sorted()
}

fun greenTeamIndices(sticks: List<Stick>): List<Int> {
    val red = redTeamIndices(sticks).toSet()
    return (0 until PLAYER_COUNT).filter { it !in red }
}

fun jokerIndexOf(sticks: List<Stick>): Int =
    (0 until PLAYER_COUNT).firstOrNull { sticks.getOrNull(it) == Stick.JOKER } ?: -1

fun hasJoker(indices: List<Int>, sticks: List<Stick>): Boolean =
    indices.any { sticks.getOrNull(it) == Stick.JOKER }

// ── Formatting ───────────────────────────────────────────────────────────────

/** "+1", "0", "-1", "+2" … "+5" */
fun scoreNum(score: Int): String = if (score > 0) "+$score" else "$score"

/** Full label for the team readout and history: "버디 -1" … "쿼드 +4", "양파 +5" / "Double Par +5". */
fun jokerScoreLabelRes(score: Int): Int = when (score) {
    -1 -> R.string.joker_birdie
    0 -> R.string.joker_par
    1 -> R.string.joker_bogey
    2 -> R.string.joker_double
    3 -> R.string.joker_triple
    4 -> R.string.joker_quad
    else -> R.string.joker_double_par
}

/** Compact label for the selector chips and the player-card Joker pill: +5 is "양파 +5" / "Max +5". */
fun jokerScoreChipRes(score: Int): Int = when (score) {
    DOUBLE_PAR_JOKER_SCORE -> R.string.joker_double_par_short
    else -> jokerScoreLabelRes(score)
}

/** Suffix after the Joker team in the pairing readout and history: "+1", "0", "-1" … and the named "양파 +5" for +5. */
fun jokerScoreSuffix(score: Int, doubleParLabel: String): String =
    if (score >= DOUBLE_PAR_JOKER_SCORE) doubleParLabel else scoreNum(score)

fun sticksToCode(sticks: List<Stick>): String = sticks.joinToString("") {
    when (it) {
        Stick.RED -> "R"
        Stick.GREEN -> "G"
        Stick.JOKER -> "J"
    }
}

/** Parses a 4-letter code ("RGGR"); returns null when the length or pool bounds are invalid. */
fun sticksFromCode(code: String): List<Stick>? {
    if (code.length != PLAYER_COUNT) return null
    val out = mutableListOf<Stick>()
    for (ch in code) {
        out += when (ch) {
            'R' -> Stick.RED
            'G' -> Stick.GREEN
            'J' -> Stick.JOKER
            else -> return null
        }
    }
    val valid = out.count { it == Stick.RED } <= 2 &&
        out.count { it == Stick.GREEN } <= 2 &&
        out.count { it == Stick.JOKER } <= 1
    return if (valid) out else null
}

// ── History helpers (newest first, capped at HISTORY_MAX) ────────────────────

fun addHistory(history: List<DrawRecord>, record: DrawRecord): List<DrawRecord> =
    (listOf(record) + history).take(HISTORY_MAX)

// ── Persistence (SharedPreferences + org.json, zero extra dependencies) ──────

fun settingsToJson(s: AppSettings): String {
    val o = JSONObject()
    val arr = JSONArray()
    s.names.forEach { arr.put(it) }
    o.put("names", arr)
    o.put("jokerScore", s.jokerScore)
    o.put("lang", s.lang.name)
    return o.toString()
}

/** Reads the v1.0.2 settings JSON; v1.0.1/v1.0.0 values (-1..2) stay valid and anything out of range is clamped to -1..5. */
fun settingsFromJson(json: String): AppSettings? = try {
    val o = JSONObject(json)
    val namesArr = o.optJSONArray("names")
    val names = (0 until PLAYER_COUNT).map { i ->
        if (namesArr != null && i < namesArr.length()) namesArr.optString(i, "").take(12) else ""
    }
    val lang = runCatching { Lang.valueOf(o.optString("lang", "KO")) }.getOrDefault(Lang.KO)
    AppSettings(
        names = names,
        jokerScore = o.optInt("jokerScore", DEFAULT_JOKER_SCORE).coerceIn(MIN_JOKER_SCORE, MAX_JOKER_SCORE),
        lang = lang
    )
} catch (_: Exception) {
    null
}

fun historyToJson(list: List<DrawRecord>): String {
    val arr = JSONArray()
    list.forEach { r ->
        val namesArr = JSONArray()
        r.names.forEach { namesArr.put(it) }
        arr.put(
            JSONObject()
                .put("sticks", sticksToCode(r.sticks))
                .put("names", namesArr)
                .put("joker", r.jokerScore)
                .put("t", r.timeMillis)
        )
    }
    return arr.toString()
}

fun historyFromJson(json: String): List<DrawRecord> = try {
    val arr = JSONArray(json)
    val out = mutableListOf<DrawRecord>()
    for (i in 0 until arr.length()) {
        val o = arr.optJSONObject(i) ?: continue
        val sticks = sticksFromCode(o.optString("sticks", "")) ?: continue
        val nArr = o.optJSONArray("names")
        val names = (0 until PLAYER_COUNT).map { p ->
            if (nArr != null && p < nArr.length()) nArr.optString(p, "") else ""
        }
        out.add(
            DrawRecord(
                sticks = sticks,
                names = names,
                jokerScore = o.optInt("joker", DEFAULT_JOKER_SCORE).coerceIn(MIN_JOKER_SCORE, MAX_JOKER_SCORE),
                timeMillis = o.optLong("t", 0L)
            )
        )
    }
    out.take(HISTORY_MAX)
} catch (_: Exception) {
    emptyList()
}
