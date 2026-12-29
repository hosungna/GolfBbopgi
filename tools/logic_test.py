#!/usr/bin/env python3
"""Python mirror + unit tests for golfbbopgi-repo GameLogic.kt (v1.0.5).

Run:  python3 tools/logic_test.py

Every function below mirrors the Kotlin function of the same name in
app/src/main/java/com/hosungna/golfbbopgi/GameLogic.kt so the 5-stick draw,
the v1.0.5 interactive "pick your own stick" state machine (5 mystery sticks →
4 players pick in turn → 1 leftover, auto-pick, session code), the 2v2 team
pairing with the Joker joining the solo color, the 7 Joker score options
(Birdie -1 … Quad +4, 양파 +5), the last-10 history and the settings/history
JSON can be verified independently. Static checks also cover the 0.65s
draw-stick cup animation (DrawCupAnimation.kt), the pick UI wiring, the KO/EN
switch plumbing and the release metadata.
"""
import itertools
import json
import os
import random
import re
import sys
import xml.etree.ElementTree as ET

PLAYER_COUNT = 4
STICK_COUNT = 5  # the whole pool is dealt as 5 mystery sticks (4 picked + 1 leftover)
HISTORY_MAX = 10
MIN_JOKER_SCORE = -1
MAX_JOKER_SCORE = 5  # 양파 +5 (Double Par +5)
DOUBLE_PAR_JOKER_SCORE = MAX_JOKER_SCORE
DEFAULT_JOKER_SCORE = 1
RED, GREEN, JOKER = "R", "G", "J"
STICK_POOL = [RED, RED, GREEN, GREEN, JOKER]
JOKER_SCORE_OPTIONS = [-1, 0, 1, 2, 3, 4, 5]

# Mirror of jokerScoreLabelRes() → string resource key (full label: readout + history)
JOKER_LABEL_RES = {
    -1: "joker_birdie", 0: "joker_par", 1: "joker_bogey", 2: "joker_double",
    3: "joker_triple", 4: "joker_quad", 5: "joker_double_par",
}
# Mirror of jokerScoreChipRes() → string resource key (compact: selector chips + player-card pill)
JOKER_CHIP_RES = {
    -1: "joker_birdie", 0: "joker_par", 1: "joker_bogey", 2: "joker_double",
    3: "joker_triple", 4: "joker_quad", 5: "joker_double_par_short",
}
JOKER_LABELS_KO = {
    "joker_birdie": "버디 -1", "joker_par": "파 0", "joker_bogey": "보기 +1", "joker_double": "더블 +2",
    "joker_triple": "트리플 +3", "joker_quad": "쿼드 +4",
    "joker_double_par": "양파 +5", "joker_double_par_short": "양파 +5",
}
JOKER_LABELS_EN = {
    "joker_birdie": "Birdie -1", "joker_par": "Par 0", "joker_bogey": "Bogey +1", "joker_double": "Double +2",
    "joker_triple": "Triple +3", "joker_quad": "Quad +4",
    "joker_double_par": "Double Par +5", "joker_double_par_short": "Max +5",
}


# ── Mirrors of GameLogic.kt ──────────────────────────────────────────────────

def draw_sticks(rng):
    pool = STICK_POOL[:]
    rng.shuffle(pool)
    return pool[:PLAYER_COUNT]


# ── v1.0.5 interactive "pick your own stick" mirrors ────────────────────────

def shuffled_deck(rng):
    """Kotlin: shuffledDeck() — the exact 5-stick pool in slot order 0..4."""
    deck = STICK_POOL[:]
    rng.shuffle(deck)
    return deck


def is_valid_deck(deck):
    """Kotlin: isValidDeck() — exactly 2 Red, 2 Green, 1 Joker in 5 slots."""
    return (len(deck) == STICK_COUNT and deck.count(RED) == 2
            and deck.count(GREEN) == 2 and deck.count(JOKER) == 1)


class PickSession:
    """Mirror of data class PickSession(deck, picks) in GameLogic.kt."""

    def __init__(self, deck, picks=None):
        self.deck = list(deck)
        self.picks = list(picks) if picks else []

    @property
    def turn(self):
        return len(self.picks)

    @property
    def is_complete(self):
        return len(self.picks) >= PLAYER_COUNT

    @property
    def remaining_slots(self):
        return [i for i in range(len(self.deck)) if i not in self.picks]

    @property
    def leftover(self):
        if not self.is_complete:
            return None
        rem = self.remaining_slots
        return self.deck[rem[0]] if len(rem) == 1 else None

    def is_taken(self, slot):
        return slot in self.picks

    def slot_of(self, player):
        return self.picks[player] if 0 <= player < len(self.picks) else None

    def stick_of(self, player):
        return self.deck[self.picks[player]] if 0 <= player < len(self.picks) else None


def pick_slot(session, slot):
    """Kotlin: pickSlot() — invalid / duplicate / post-complete picks return the SAME session."""
    if session.is_complete or not (0 <= slot < len(session.deck)) or session.is_taken(slot):
        return session
    return PickSession(session.deck, session.picks + [slot])


def auto_pick_remaining(session):
    """Kotlin: autoPickRemaining() — waiting players take the lowest free slot in turn order."""
    s = session
    guard = 0
    while not s.is_complete and guard < 16:
        rem = s.remaining_slots
        if not rem:
            break
        s = pick_slot(s, rem[0])
        guard += 1
    return s


def sticks_from_session(session):
    """Kotlin: sticksFromSession() — the 4 sticks per player 0..3, or None while picking."""
    if not session.is_complete:
        return None
    return [session.deck[i] for i in session.picks]


def leftover_for_sticks(sticks):
    """Kotlin: leftoverForSticks() — pool minus the 4 dealt sticks (None if impossible)."""
    left = STICK_POOL[:]
    for s in sticks:
        if s not in left:
            return None
        left.remove(s)
    return left[0] if len(left) == 1 else None


def session_to_code(session):
    """Kotlin: sessionToCode() — "RGGRJ" or "RGGRJ:2,0,4"."""
    deck_code = "".join(session.deck)
    return deck_code if not session.picks else deck_code + ":" + ",".join(str(p) for p in session.picks)


def session_from_code(code):
    """Kotlin: sessionFromCode() — parses the code back, None for anything invalid."""
    if not code:
        return None
    parts = code.split(":", 1)
    deck_str = parts[0]
    if len(deck_str) != STICK_COUNT:
        return None
    deck = []
    for ch in deck_str:
        if ch not in (RED, GREEN, JOKER):
            return None
        deck.append(ch)
    if not is_valid_deck(deck):
        return None
    picks = []
    if len(parts) == 2 and parts[1] != "":
        for part in parts[1].split(","):
            body = part[1:] if part[:1] in ("+", "-") else part
            if not body.isdigit():
                return None
            slot = int(part)
            if slot < 0 or slot >= len(deck) or slot in picks or len(picks) >= PLAYER_COUNT:
                return None
            picks.append(slot)
    return PickSession(deck, picks)


def red_team_indices(sticks):
    reds = [i for i in range(PLAYER_COUNT) if i < len(sticks) and sticks[i] == RED]
    joker = next((i for i in range(PLAYER_COUNT) if i < len(sticks) and sticks[i] == JOKER), None)
    return reds if (len(reds) == 2 or joker is None) else sorted(reds + [joker])


def green_team_indices(sticks):
    red = set(red_team_indices(sticks))
    return [i for i in range(PLAYER_COUNT) if i not in red]


def joker_index_of(sticks):
    return next((i for i in range(PLAYER_COUNT) if i < len(sticks) and sticks[i] == JOKER), -1)


def has_joker(indices, sticks):
    return any(i < len(sticks) and sticks[i] == JOKER for i in indices)


def score_num(score):
    return f"+{score}" if score > 0 else f"{score}"


def joker_score_label_res(score):
    """Kotlin: when (-1, 0, 1, 2, 3, 4) else joker_double_par."""
    return JOKER_LABEL_RES.get(score, "joker_double_par")


def joker_score_chip_res(score):
    """Kotlin: when (DOUBLE_PAR_JOKER_SCORE) joker_double_par_short else jokerScoreLabelRes."""
    if score == DOUBLE_PAR_JOKER_SCORE:
        return "joker_double_par_short"
    return joker_score_label_res(score)


def joker_score_suffix(score, double_par_label):
    """Kotlin: if (score >= DOUBLE_PAR_JOKER_SCORE) doubleParLabel else scoreNum(score)."""
    return double_par_label if score >= DOUBLE_PAR_JOKER_SCORE else score_num(score)


def sticks_to_code(sticks):
    return "".join(sticks)


def sticks_from_code(code):
    if len(code) != PLAYER_COUNT:
        return None
    out = []
    for ch in code:
        if ch in (RED, GREEN, JOKER):
            out.append(ch)
        else:
            return None
    valid = out.count(RED) <= 2 and out.count(GREEN) <= 2 and out.count(JOKER) <= 1
    return out if valid else None


def add_history(history, record):
    return ([record] + list(history))[:HISTORY_MAX]


def team_side_text(indices, sticks, names, joker_suffix):
    members = " · ".join((f"⚫ {names[i]}" if sticks[i] == JOKER else names[i]) for i in indices)
    return f"{members} ({joker_suffix})" if has_joker(indices, sticks) else members


def pairing_text(sticks, names, joker_suffix):
    """The annotated readout minus styling: 🔴 red side   VS   🟢 green side."""
    red = red_team_indices(sticks)
    green = green_team_indices(sticks)
    return f"🔴 {team_side_text(red, sticks, names, joker_suffix)}   VS   🟢 {team_side_text(green, sticks, names, joker_suffix)}"


def settings_to_json(names, joker_score, lang):
    return json.dumps({"names": list(names), "jokerScore": joker_score, "lang": lang})


def settings_from_json(text):
    """Mirror of settingsFromJson(): accepts v1.0.2/v1.0.1/v1.0.0 settings JSON, coerces jokerScore to -1..5."""
    try:
        o = json.loads(text)
        names_arr = o.get("names") if isinstance(o.get("names"), list) else None
        names = [str(names_arr[i])[:12] if names_arr and i < len(names_arr) else "" for i in range(PLAYER_COUNT)]
        lang = o.get("lang", "KO")
        if lang not in ("KO", "EN"):
            lang = "KO"
        joker = int(o.get("jokerScore", DEFAULT_JOKER_SCORE))
        joker = max(MIN_JOKER_SCORE, min(MAX_JOKER_SCORE, joker))
        return {"names": names, "jokerScore": joker, "lang": lang}
    except Exception:
        return None


def history_to_json(records):
    return json.dumps([
        {"sticks": sticks_to_code(r["sticks"]), "names": list(r["names"]), "joker": r["jokerScore"], "t": r["timeMillis"]}
        for r in records
    ], ensure_ascii=False)


def history_from_json(text):
    try:
        arr = json.loads(text)
        out = []
        for o in arr:
            sticks = sticks_from_code(o.get("sticks", ""))
            if sticks is None:
                continue
            n = o.get("names") if isinstance(o.get("names"), list) else []
            names = [str(n[p]) if p < len(n) else "" for p in range(PLAYER_COUNT)]
            out.append({
                "sticks": sticks,
                "names": names,
                "jokerScore": max(MIN_JOKER_SCORE, min(MAX_JOKER_SCORE, int(o.get("joker", DEFAULT_JOKER_SCORE)))),
                "timeMillis": int(o.get("t", 0)),
            })
        return out[:HISTORY_MAX]
    except Exception:
        return []


REPO_ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))

PASS = 0


def check(name, cond, detail=""):
    global PASS
    if not cond:
        print(f"FAIL: {name} {detail}")
        sys.exit(1)
    PASS += 1


def test_pool_and_draw():
    check("pool is exactly [R,R,G,G,J]", STICK_POOL == [RED, RED, GREEN, GREEN, JOKER])
    check("joker score options exactly [-1..5] (7 chips)", JOKER_SCORE_OPTIONS == [-1, 0, 1, 2, 3, 4, 5])
    check("default joker score is Bogey +1", DEFAULT_JOKER_SCORE == 1)
    rng = random.Random(20261229)
    n = 40000
    missing_joker = missing_red = missing_green = 0
    marg_counts = [[0, 0, 0] for _ in range(PLAYER_COUNT)]
    for _ in range(n):
        d = draw_sticks(rng)
        check("draw length", len(d) == 4)
        check("unique sticks within pool", d.count(RED) <= 2 and d.count(GREEN) <= 2 and d.count(JOKER) <= 1)
        left = STICK_POOL[:]
        for s in d:
            left.remove(s)
        check("exactly one stick left out", len(left) == 1)
        if left[0] == JOKER:
            missing_joker += 1
            check("no joker subset is 2R2G", d.count(RED) == 2 and d.count(GREEN) == 2)
        elif left[0] == RED:
            missing_red += 1
            check("missing red subset is 1R2GJ", d.count(RED) == 1 and d.count(GREEN) == 2 and d.count(JOKER) == 1)
        else:
            missing_green += 1
            check("missing green subset is 2R1GJ", d.count(RED) == 2 and d.count(GREEN) == 1 and d.count(JOKER) == 1)
        for p in range(PLAYER_COUNT):
            marg_counts[p][[RED, GREEN, JOKER].index(d[p])] += 1
    check("P(no joker)=20% ±1%", abs(missing_joker / n - 0.20) < 0.01, f"{missing_joker/n:.4f}")
    check("P(missing red)=40% ±1%", abs(missing_red / n - 0.40) < 0.01, f"{missing_red/n:.4f}")
    check("P(missing green)=40% ±1%", abs(missing_green / n - 0.40) < 0.01, f"{missing_green/n:.4f}")
    for p in range(PLAYER_COUNT):
        check(f"player {p} P(red)=0.4", abs(marg_counts[p][0] / n - 0.4) < 0.01, f"{marg_counts[p][0]/n:.4f}")
        check(f"player {p} P(green)=0.4", abs(marg_counts[p][1] / n - 0.4) < 0.01)
        check(f"player {p} P(joker)=0.2", abs(marg_counts[p][2] / n - 0.2) < 0.01)
    print(f"  draw: {n} simulated draws — no-joker {missing_joker/n:.3f}, missing-red {missing_red/n:.3f}, missing-green {missing_green/n:.3f}")


def test_team_formation():
    count_by_shape = {"2R2G": 0, "2R1GJ": 0, "1R2GJ": 0}
    joker_draws = 0
    for perm in set(itertools.permutations(STICK_POOL, 4)):
        sticks = list(perm)
        red = red_team_indices(sticks)
        green = green_team_indices(sticks)
        check("teams are 2 vs 2", len(red) == 2 and len(green) == 2 and set(red) | set(green) == {0, 1, 2, 3})
        r_cnt, g_cnt, j_cnt = sticks.count(RED), sticks.count(GREEN), sticks.count(JOKER)
        reds = [i for i in range(4) if sticks[i] == RED]
        greens = [i for i in range(4) if sticks[i] == GREEN]
        joker = [i for i in range(4) if sticks[i] == JOKER]
        if (r_cnt, g_cnt, j_cnt) == (2, 2, 0):
            count_by_shape["2R2G"] += 1
            check("2R2G: reds vs greens, no joker", red == reds and green == greens and joker_index_of(sticks) == -1)
        elif (r_cnt, g_cnt, j_cnt) == (2, 1, 1):
            count_by_shape["2R1GJ"] += 1
            joker_draws += 1
            check("2R1GJ: reds vs green+joker", red == reds and green == sorted(greens + joker))
            check("joker joins the single green (green team)", has_joker(green, sticks) and not has_joker(red, sticks))
        elif (r_cnt, g_cnt, j_cnt) == (1, 2, 1):
            count_by_shape["1R2GJ"] += 1
            joker_draws += 1
            check("1R2GJ: red+joker vs greens", red == sorted(reds + joker) and green == greens)
            check("joker joins the single red (red team)", has_joker(red, sticks) and not has_joker(green, sticks))
        else:
            check("unexpected shape", False, str(sticks))
        check("joker index agrees with team lists", (joker_index_of(sticks) in red or joker_index_of(sticks) in green) if j_cnt else joker_index_of(sticks) == -1)
    check("all 30 unique ordered sequences covered", sum(count_by_shape.values()) == 30, str(count_by_shape))
    weighted = {k: v * 4 for k, v in count_by_shape.items()}
    check("shape counts 6/12/12 of 30 (24/48/48 of 120 labelled)", count_by_shape == {"2R2G": 6, "2R1GJ": 12, "1R2GJ": 12} and weighted == {"2R2G": 24, "2R1GJ": 48, "1R2GJ": 48}, str(weighted))
    check("joker appears in 80% of labelled draws", joker_draws == 24)
    # Explicit examples from the brief
    check("example 2R2G", red_team_indices([RED, GREEN, RED, GREEN]) == [0, 2] and green_team_indices([RED, GREEN, RED, GREEN]) == [1, 3])
    check("example 2R1GJ", red_team_indices([GREEN, RED, RED, JOKER]) == [1, 2] and green_team_indices([GREEN, RED, RED, JOKER]) == [0, 3])
    check("example 1R2GJ", red_team_indices([GREEN, JOKER, GREEN, RED]) == [1, 3] and green_team_indices([GREEN, JOKER, GREEN, RED]) == [0, 2])
    print(f"  team formation: exhaustive over {sum(count_by_shape.values())} unique ordered draws = 120 labelled draws ({weighted})")


def test_joker_score_and_readout():
    # Label mapping for every chip / pill
    check("label res mapping (7)", [joker_score_label_res(s) for s in JOKER_SCORE_OPTIONS] == [
        "joker_birdie", "joker_par", "joker_bogey", "joker_double",
        "joker_triple", "joker_quad", "joker_double_par",
    ])
    check("chip res mapping (7, +5 short)", [joker_score_chip_res(s) for s in JOKER_SCORE_OPTIONS] == [
        "joker_birdie", "joker_par", "joker_bogey", "joker_double",
        "joker_triple", "joker_quad", "joker_double_par_short",
    ])
    check("KO labels (7)", [JOKER_LABELS_KO[joker_score_label_res(s)] for s in JOKER_SCORE_OPTIONS] == [
        "버디 -1", "파 0", "보기 +1", "더블 +2", "트리플 +3", "쿼드 +4", "양파 +5",
    ])
    check("EN labels (7)", [JOKER_LABELS_EN[joker_score_label_res(s)] for s in JOKER_SCORE_OPTIONS] == [
        "Birdie -1", "Par 0", "Bogey +1", "Double +2", "Triple +3", "Quad +4", "Double Par +5",
    ])
    check("KO chip labels (7)", [JOKER_LABELS_KO[joker_score_chip_res(s)] for s in JOKER_SCORE_OPTIONS] == [
        "버디 -1", "파 0", "보기 +1", "더블 +2", "트리플 +3", "쿼드 +4", "양파 +5",
    ])
    check("EN chip labels (7, +5 → Max +5)", [JOKER_LABELS_EN[joker_score_chip_res(s)] for s in JOKER_SCORE_OPTIONS] == [
        "Birdie -1", "Par 0", "Bogey +1", "Double +2", "Triple +3", "Quad +4", "Max +5",
    ])
    # 2-row layout: row 1 = -1, 0, +1, +2 (4 chips), row 2 = +3, +4, +5 (3 chips)
    check("chip rows are 4 + 3", JOKER_SCORE_OPTIONS[:4] == [-1, 0, 1, 2] and JOKER_SCORE_OPTIONS[4:] == [3, 4, 5])
    check("scoreNum -1..+5", [score_num(s) for s in JOKER_SCORE_OPTIONS] == ["-1", "0", "+1", "+2", "+3", "+4", "+5"])

    # Brief example: 🔴 민수 · 철수   VS   🟢 영희 · ⚫ 호성 (+1)
    names = ["민수", "철수", "영희", "호성"]
    sticks = [RED, RED, GREEN, JOKER]
    ko5, en5 = JOKER_LABELS_KO["joker_double_par"], JOKER_LABELS_EN["joker_double_par"]
    check("brief example readout", pairing_text(sticks, names, joker_score_suffix(1, ko5)) == "🔴 민수 · 철수   VS   🟢 영희 · ⚫ 호성 (+1)", pairing_text(sticks, names, joker_score_suffix(1, ko5)))
    # Changing the Joker score after the draw updates the readout suffix immediately
    for s, expect in [(2, "+2"), (0, "0"), (-1, "-1"), (3, "+3"), (4, "+4")]:
        got = pairing_text(sticks, names, joker_score_suffix(s, ko5))
        check(f"joker {s} updates readout ({expect})", got == f"🔴 민수 · 철수   VS   🟢 영희 · ⚫ 호성 ({expect})", got)
    # +5 shows the named label in KO and EN
    check("joker +5 KO readout shows 양파 +5", pairing_text(sticks, names, joker_score_suffix(5, ko5)) == "🔴 민수 · 철수   VS   🟢 영희 · ⚫ 호성 (양파 +5)", pairing_text(sticks, names, joker_score_suffix(5, ko5)))
    check("joker +5 EN readout shows Double Par +5", pairing_text(sticks, names, joker_score_suffix(5, en5)) == "🔴 민수 · 철수   VS   🟢 영희 · ⚫ 호성 (Double Par +5)", pairing_text(sticks, names, joker_score_suffix(5, en5)))
    # Joker on the red side (1R 2G 1J)
    check("joker on red side readout", pairing_text([JOKER, GREEN, GREEN, RED], names, joker_score_suffix(1, ko5)) == "🔴 ⚫ 민수 · 호성 (+1)   VS   🟢 철수 · 영희", pairing_text([JOKER, GREEN, GREEN, RED], names, joker_score_suffix(1, ko5)))
    check("joker +5 on red side readout", pairing_text([JOKER, GREEN, GREEN, RED], names, joker_score_suffix(5, ko5)) == "🔴 ⚫ 민수 · 호성 (양파 +5)   VS   🟢 철수 · 영희", pairing_text([JOKER, GREEN, GREEN, RED], names, joker_score_suffix(5, ko5)))
    # 2R 2G: no joker suffix anywhere
    check("no joker readout has no suffix", pairing_text([RED, GREEN, RED, GREEN], names, joker_score_suffix(1, ko5)) == "🔴 민수 · 영희   VS   🟢 철수 · 호성")
    check("no joker readout has no suffix at +5", pairing_text([RED, GREEN, RED, GREEN], names, joker_score_suffix(5, ko5)) == "🔴 민수 · 영희   VS   🟢 철수 · 호성")
    # Joker score changes never alter the team split
    for s in JOKER_SCORE_OPTIONS:
        check("split independent of joker score", red_team_indices(sticks) == [0, 1] and green_team_indices(sticks) == [2, 3])
    print("  joker score: 7 chips (버디 -1 / 파 0 / 보기 +1 / 더블 +2 / 트리플 +3 / 쿼드 +4 / 양파 +5) in 2 rows (4 + 3); +5 readout shows 양파 +5")


def test_code_roundtrip():
    seen = set()
    for perm in itertools.permutations(STICK_POOL, 4):
        sticks = list(perm)
        code = sticks_to_code(sticks)
        seen.add(code)
        check("roundtrip", sticks_from_code(code) == sticks)
    check("30 unique codes", len(seen) == 30, str(len(seen)))
    check("code is 4 letters", all(len(c) == 4 for c in seen))
    for bad in ["", "RG", "RRRG", "GGGG", "RRJJ", "JJJJ", "RXGG", "rrgg", "RGGR "]:
        check(f"invalid code rejected: {bad!r}", sticks_from_code(bad) is None)
    check("RRGG (no joker) is a valid draw", sticks_from_code("RRGG") == [RED, RED, GREEN, GREEN])
    print("  sticks code: 30 valid codes round-trip; malformed/out-of-pool codes rejected")


def test_history():
    ko5 = JOKER_LABELS_KO["joker_double_par"]
    h = []
    for i in range(15):
        rec = {"sticks": [RED, RED, GREEN, JOKER] if i % 2 else [GREEN, RED, GREEN, RED],
               "names": ["민수", "철수", "영희", "호성"], "jokerScore": JOKER_SCORE_OPTIONS[i % 7], "timeMillis": 1000 + i}
        h = add_history(h, rec)
    check("history capped at 10", len(h) == 10, str(len(h)))
    check("newest first", [r["timeMillis"] for r in h] == [1014, 1013, 1012, 1011, 1010, 1009, 1008, 1007, 1006, 1005])
    check("history max constant", HISTORY_MAX == 10)
    check("history covers all 7 joker scores", sorted({r["jokerScore"] for r in h}) == JOKER_SCORE_OPTIONS, str({r["jokerScore"] for r in h}))

    # JSON round trip (same schema as historyToJson/historyFromJson)
    text = history_to_json(h)
    back = history_from_json(text)
    check("json roundtrip length", len(back) == 10)
    check("json roundtrip equal", back == h, str(back[:1]))
    check("json keeps joker score per record", [r["jokerScore"] for r in back] == [r["jokerScore"] for r in h])
    check("json uses sticks/names/joker/t keys", set(json.loads(text)[0].keys()) == {"sticks", "names", "joker", "t"})
    check("empty json → empty", history_from_json("") == [])
    check("garbage json → empty", history_from_json("not json") == [])
    # Invalid entries skipped
    mixed = json.dumps([
        {"sticks": "RRGJ", "names": ["a", "b", "c", "d"], "joker": 1, "t": 5},
        {"sticks": "RRRR", "names": ["a", "b", "c", "d"], "joker": 1, "t": 6},
        {"sticks": "GGGR", "names": ["a", "b", "c", "d"], "joker": 1, "t": 7},
    ])
    got = history_from_json(mixed)
    check("invalid history entries skipped", len(got) == 1 and got[0]["timeMillis"] == 5, str(got))
    # More than 10 in JSON is clipped to 10
    big = json.dumps([{"sticks": "RRGG", "names": ["a", "b", "c", "d"], "joker": 1, "t": i} for i in range(20)])
    check("json clipped at 10", len(history_from_json(big)) == 10)

    # +5 record: stored, round-tripped, and shown as 양파 +5 in the history row text
    rec5 = {"sticks": [RED, RED, GREEN, JOKER], "names": ["민수", "철수", "영희", "호성"], "jokerScore": 5, "timeMillis": 2000}
    h5 = add_history(h, rec5)
    check("history keeps +5 record newest", h5[0]["jokerScore"] == 5 and h5[0]["timeMillis"] == 2000)
    back5 = history_from_json(history_to_json(h5))
    check("history +5 round trips", back5[0]["jokerScore"] == 5 and back5[0] == rec5, str(back5[0]))
    check("history +5 row text shows 양파 +5", pairing_text(back5[0]["sticks"], back5[0]["names"], joker_score_suffix(back5[0]["jokerScore"], ko5)) == "🔴 민수 · 철수   VS   🟢 영희 · ⚫ 호성 (양파 +5)")
    # Out-of-range stored joker clamps to -1..5 (e.g. hand-edited 9 → 5, -9 → -1)
    clamped = history_from_json(json.dumps([
        {"sticks": "RRGJ", "names": ["a", "b", "c", "d"], "joker": 9, "t": 1},
        {"sticks": "RRGJ", "names": ["a", "b", "c", "d"], "joker": -9, "t": 2},
        {"sticks": "RRGJ", "names": ["a", "b", "c", "d"], "t": 3},
    ]))
    check("history joker clamped to -1..5", [r["jokerScore"] for r in clamped] == [5, -1, 1], str(clamped))
    print("  history: newest-first list capped at 10, JSON round-trip, +5 kept as 양파 +5, invalid entries skipped")


def test_settings_json():
    text = settings_to_json(["민수", "", "영희", ""], 2, "EN")
    got = settings_from_json(text)
    check("settings roundtrip", got == {"names": ["민수", "", "영희", ""], "jokerScore": 2, "lang": "EN"}, str(got))
    check("default settings json", settings_from_json(settings_to_json(["", "", "", ""], 1, "KO")) == {"names": ["", "", "", ""], "jokerScore": 1, "lang": "KO"})
    # Every Joker option round-trips, including the new 3, 4, 5
    for s in JOKER_SCORE_OPTIONS:
        check(f"settings roundtrip jokerScore {s}", settings_from_json(settings_to_json(["", "", "", ""], s, "KO"))["jokerScore"] == s)

    # v1.0.0 "settings_v1" JSON has the same names/jokerScore/lang fields plus round stuff → still loads (migration)
    legacy = json.dumps({
        "names": ["A", "B", "C", "D"], "currency": "USD", "buyIn": 100, "stake": 10, "penaltyAmount": 5,
        "jokerScore": -1, "oecdOn": True, "presetSamsam": True, "presetIsang": False,
        "presetNado": False, "presetDingdong": False, "lang": "KO",
    })
    mig = settings_from_json(legacy)
    check("legacy v1.0.0 settings migrate names/lang/joker", mig == {"names": ["A", "B", "C", "D"], "jokerScore": -1, "lang": "KO"}, str(mig))

    # v1.0.1 saved values (-1..2) stay valid as-is (backwards compatible)
    for s in [-1, 0, 1, 2]:
        old = json.dumps({"names": ["A", "", "", ""], "jokerScore": s, "lang": "KO"})
        check(f"v1.0.1 saved jokerScore {s} unchanged", settings_from_json(old)["jokerScore"] == s)
    # Old default (missing jokerScore) → 1
    check("missing jokerScore → default 1", settings_from_json(json.dumps({"names": [], "lang": "EN"}))["jokerScore"] == 1)

    # Joker score coercion to -1..5 (e.g. a hand-edited or corrupted value)
    check("jokerScore 99 → 5", settings_from_json(json.dumps({"names": ["", "", "", ""], "jokerScore": 99, "lang": "KO"}))["jokerScore"] == 5)
    check("jokerScore -5 → -1", settings_from_json(json.dumps({"names": ["", "", "", ""], "jokerScore": -5, "lang": "KO"}))["jokerScore"] == -1)
    check("jokerScore 5 accepted", settings_from_json(json.dumps({"names": ["", "", "", ""], "jokerScore": 5, "lang": "KO"}))["jokerScore"] == 5)
    check("unknown lang → KO", settings_from_json(json.dumps({"names": [], "lang": "XX"}))["lang"] == "KO")
    check("names padded to 4", settings_from_json(json.dumps({"names": ["only"], "lang": "KO"}))["names"] == ["only", "", "", ""])
    check("name clipped to 12 chars", settings_from_json(json.dumps({"names": ["1234567890123456"], "lang": "KO"}))["names"][0] == "123456789012")
    check("garbage settings → None (caller falls back to defaults)", settings_from_json("not json") is None)
    print("  settings: JSON round-trip (all 7 options), v1.0.1 values kept, v1.0.0 migration, jokerScore coerced to -1..5")


def test_interactive_pick():
    """v1.0.5: 5 shuffled mystery sticks, players 0..3 tap one in turn, 1 leftover stick."""
    check("STICK_COUNT is 5", STICK_COUNT == 5)
    check("shuffled deck is always the full pool", all(is_valid_deck(shuffled_deck(random.Random(s))) for s in range(200)))
    # Exhaustive: every distinct deck order (5!/(2!2!) = 30) × every ordered 4-slot pick sequence (5P4 = 120) = 3,600 sessions
    deck_perms = sorted(set(itertools.permutations(STICK_POOL, STICK_COUNT)))
    check("30 distinct 5-stick deck orders", len(deck_perms) == 30, str(len(deck_perms)))
    complete_sessions = 0
    for deck_perm in deck_perms:
        deck = list(deck_perm)
        check("deck has exactly 2R 2G 1J", is_valid_deck(deck))
        for pick_order in itertools.permutations(range(STICK_COUNT), PLAYER_COUNT):
            s = PickSession(deck)
            check("fresh session has no picks", s.picks == [] and s.turn == 0 and not s.is_complete)
            check("fresh session has all 5 slots free", s.remaining_slots == [0, 1, 2, 3, 4])
            for step, slot in enumerate(pick_order):
                check("turn equals picks made", s.turn == step)
                check("not complete before 4 picks", not s.is_complete and s.leftover is None)
                check("remaining = 5 - picked, in slot order",
                      s.remaining_slots == [i for i in range(STICK_COUNT) if i not in s.picks]
                      and len(s.remaining_slots) == STICK_COUNT - step)
                check("sticks_from_session is None while picking", sticks_from_session(s) is None)
                # duplicate pick of an already-taken slot is ignored (no duplicate sticks)
                if step > 0:
                    check("duplicate pick ignored", pick_slot(s, pick_order[step - 1]) is s and s.picks == list(pick_order[:step]))
                # out-of-range slots are ignored
                check("slot 5 ignored", pick_slot(s, STICK_COUNT) is s)
                check("slot -1 ignored", pick_slot(s, -1) is s)
                check("slot 99 ignored", pick_slot(s, 99) is s)
                # a valid pick advances exactly one player and records its stick
                s = pick_slot(s, slot)
                check("pick applied to the right player", s.picks == list(pick_order[:step + 1]) and s.turn == step + 1)
                check("no duplicate slots ever picked", len(set(s.picks)) == len(s.picks) and len(s.picks) == step + 1)
                check("picked slot is now taken", s.is_taken(slot) and slot not in s.remaining_slots)
                check("stick_of / slot_of record the deck stick", s.stick_of(step) == deck[slot] and s.slot_of(step) == slot)
                check("unpicked players have no stick yet", s.stick_of(step + 1) is None and s.slot_of(step + 1) is None)
                # an in-progress session code round-trips exactly
                back = session_from_code(session_to_code(s))
                check("partial session code roundtrip",
                      back is not None and back.deck == s.deck and back.picks == s.picks)
            complete_sessions += 1
            # after the 4th pick the draw is complete: 1 leftover stick, pairing from picked sticks
            check("session complete after 4 picks", s.is_complete and s.turn == PLAYER_COUNT)
            check("exactly 1 leftover slot", len(s.remaining_slots) == 1)
            leftover_slot = s.remaining_slots[0]
            check("leftover stick = the single unpicked deck slot", s.leftover == deck[leftover_slot])
            final = sticks_from_session(s)
            check("sticks_from_session = deck at picked slots, in player order", final == [deck[i] for i in pick_order])
            check("4 sticks dealt + 1 leftover = the exact pool", sorted(final + [s.leftover]) == sorted(STICK_POOL))
            check("leftover_for_sticks agrees with the session", leftover_for_sticks(final) == s.leftover)
            red = red_team_indices(final)
            green = green_team_indices(final)
            check("pairing from picked sticks is 2 vs 2",
                  len(red) == 2 and len(green) == 2 and sorted(red + green) == [0, 1, 2, 3])
            check("pairing uses each player's own picked stick",
                  all(final[p] == deck[s.picks[p]] for p in range(PLAYER_COUNT)))
            # a completed session ignores further picks, and auto-pick is a no-op
            check("pick after completion ignored", pick_slot(s, leftover_slot) is s)
            check("auto-pick on a complete session is a no-op", auto_pick_remaining(s) is s)
            back = session_from_code(session_to_code(s))
            check("complete session code roundtrip",
                  back is not None and back.deck == s.deck and back.picks == s.picks and back.leftover == s.leftover)
    check("3,600 complete interactive sessions covered (30 decks × 120 pick orders)",
          complete_sessions == 30 * 120, str(complete_sessions))

    # Random play: random taps (incl. invalid ones) + Auto-pick rest / Quick Draw
    rng = random.Random(20261229)
    for _ in range(3000):
        deck = shuffled_deck(rng)
        check("random deck valid", is_valid_deck(deck))
        s = PickSession(deck)
        k = rng.randrange(0, PLAYER_COUNT)
        for _ in range(k):
            slot = rng.choice(s.remaining_slots)
            s = pick_slot(s, slot)
            # stray taps: out-of-range slots or an already-taken slot must never change the session
            bad_choices = [-2, -1, STICK_COUNT, 7] + s.picks
            s = pick_slot(s, rng.choice(bad_choices))
        check("random partial picks are all distinct", len(set(s.picks)) == len(s.picks) == k)
        before = list(s.picks)
        before_free = list(s.remaining_slots)
        auto = auto_pick_remaining(s)
        check("auto-pick completes the draw", auto.is_complete and auto.turn == PLAYER_COUNT)
        check("auto-pick keeps the earlier picks", auto.picks[:len(before)] == before)
        check("auto-pick takes the free slots in order", auto.picks[len(before):] == before_free[:PLAYER_COUNT - len(before)])
        check("auto-pick leaves 1 leftover (the last free slot)",
              auto.remaining_slots == [before_free[-1]] and auto.leftover == deck[before_free[-1]])
        final = sticks_from_session(auto)
        check("auto-pick deals 4 valid sticks", final is not None and len(final) == PLAYER_COUNT and leftover_for_sticks(final) == auto.leftover)
        check("auto-pick is idempotent", auto_pick_remaining(auto) is auto)
    # Quick Draw = auto-pick from a fresh deck: slots 0,1,2,3 go to players 0..3, slot 4 is left over
    for _ in range(1000):
        deck = shuffled_deck(rng)
        q = auto_pick_remaining(PickSession(deck))
        check("quick draw takes slots 0..3 in turn order", q.picks == [0, 1, 2, 3])
        check("quick draw leftover is slot 4", q.leftover == deck[4] and q.remaining_slots == [4])
        check("quick draw deals deck 0..3", sticks_from_session(q) == deck[:4] and leftover_for_sticks(deck[:4]) == deck[4])
    # Quick Draw from a fresh shuffled deck has the same distribution as draw_sticks
    check("quick draw head = drawSticks()", shuffled_deck(random.Random(7))[:4] == draw_sticks(random.Random(7)))

    # leftover_for_sticks on explicit shapes
    check("leftover [R,R,G,J] → G", leftover_for_sticks([RED, RED, GREEN, JOKER]) == GREEN)
    check("leftover [R,G,G,J] → R", leftover_for_sticks([RED, GREEN, GREEN, JOKER]) == RED)
    check("leftover [R,R,G,G] → J", leftover_for_sticks([RED, RED, GREEN, GREEN]) == JOKER)
    check("leftover invalid [R,R,R,G] → None", leftover_for_sticks([RED, RED, RED, GREEN]) is None)
    check("leftover [R,R,R,R] → None", leftover_for_sticks([RED, RED, RED, RED]) is None)
    check("leftover short list → None", leftover_for_sticks([RED, RED, GREEN]) is None)

    # Session code parsing (persisted across rotation / process death)
    check("empty code → None", session_from_code("") is None)
    check("4-letter deck rejected", session_from_code("RGGR") is None)
    check("6-letter deck rejected", session_from_code("RGGRJG") is None)
    check("bare deck code parses with no picks",
          (lambda s: s is not None and s.deck == [RED, GREEN, GREEN, RED, JOKER] and s.picks == [])(session_from_code("RGGRJ")))
    check("partial code parses",
          (lambda s: s is not None and s.deck == [GREEN, RED, JOKER, GREEN, RED] and s.picks == [4, 1])(session_from_code("GRJGR:4,1")))
    for bad in ["RRRRJ", "RRRJJ", "GGGGJ", "RGGRX", "jggrr", "RGGRJ:0,0", "RGGRJ:5", "RGGRJ:-1", "RGGRJ:a",
                "RGGRJ:0,1,2,3,4", "RGGRJ:0,", " RRGRJ", "RGGRJ :0"]:
        check(f"bad session code rejected: {bad!r}", session_from_code(bad) is None)
    print("  interactive pick: 3,600 exhaustive sessions (30 decks × 120 pick orders) + 3,000 random partial/auto-pick runs")
    print("    5 sticks → 4 unique picks → 1 leftover; duplicate/invalid taps ignored; auto-pick completes in slot order")


def _load_strings(rel_path):
    root = ET.parse(os.path.join(REPO_ROOT, rel_path)).getroot()
    return {el.attrib["name"]: (el.text or "") for el in root.findall("string")}


def _read(rel_path):
    with open(os.path.join(REPO_ROOT, rel_path), encoding="utf-8") as f:
        return f.read()


def test_string_resources():
    en = _load_strings("app/src/main/res/values/strings.xml")
    ko = _load_strings("app/src/main/res/values-ko/strings.xml")
    check("EN/KO string keys match", set(en.keys()) == set(ko.keys()), f"{set(en) ^ set(ko)}")
    for key in ["joker_birdie", "joker_par", "joker_bogey", "joker_double", "joker_triple", "joker_quad", "joker_double_par", "joker_double_par_short"]:
        check(f"KO string {key} exists", key in ko, str(sorted(ko.keys())))
        check(f"EN string {key} exists", key in en, str(sorted(en.keys())))
    for key in JOKER_LABELS_KO:
        check(f"KO {key} text", ko.get(key) == JOKER_LABELS_KO[key], f"{ko.get(key)!r} != {JOKER_LABELS_KO[key]!r}")
        check(f"EN {key} text", en.get(key) == JOKER_LABELS_EN[key], f"{en.get(key)!r} != {JOKER_LABELS_EN[key]!r}")
    # Every R.string.* referenced in Kotlin exists in both files
    refs = set()
    for rel in ["app/src/main/java/com/hosungna/golfbbopgi/GameLogic.kt", "app/src/main/java/com/hosungna/golfbbopgi/MainActivity.kt", "app/src/main/java/com/hosungna/golfbbopgi/DrawCupAnimation.kt"]:
        refs |= set(re.findall(r"R\.string\.([a-zA-Z0-9_]+)", _read(rel)))
    missing = sorted(r for r in refs if r not in en or r not in ko)
    check("all R.string.* refs exist in EN and KO", not missing, str(missing))
    # One-look check: the Korean chip labels the user asked for
    ko_chip = [ko[joker_score_chip_res(s)] for s in JOKER_SCORE_OPTIONS]
    check("KO selector chip labels", ko_chip == ["버디 -1", "파 0", "보기 +1", "더블 +2", "트리플 +3", "쿼드 +4", "양파 +5"], str(ko_chip))
    print(f"  strings: {len(en)} EN == {len(ko)} KO keys, 7 Joker labels + short 양파 +5/Max +5 verified, {len(refs)} R.string refs all defined")


def test_release_metadata():
    gradle = _read("app/build.gradle.kts")
    check("versionCode = 6", re.search(r"versionCode\s*=\s*6\b", gradle) is not None)
    check("versionName = 1.0.5", re.search(r'versionName\s*=\s*"1\.0\.5"', gradle) is not None)
    check("applicationId unchanged", 'applicationId = "com.hosungna.golfbbopgi"' in gradle)
    # Play App Bundle must keep values-ko/ on English phones too (language split disabled)
    check("bundle language enableSplit = false", re.search(r"bundle\s*\{[^}]*language\s*\{[^}]*enableSplit\s*=\s*false", gradle) is not None, gradle[gradle.find("bundle"):gradle.find("bundle") + 200])
    manifest = _read("app/src/main/AndroidManifest.xml")
    check("AdMob App ID intact", "ca-app-pub-2947983745736162~9782530676" in manifest)
    main_kt = _read("app/src/main/java/com/hosungna/golfbbopgi/MainActivity.kt")
    check("AdMob banner unit intact", "ca-app-pub-2947983745736162/2242263648" in main_kt)
    check("no AdMob test IDs", "ca-app-pub-3940256099942544" not in manifest and "ca-app-pub-3940256099942544" not in main_kt)
    # No stale 4-chip iteration left in the Joker selector (rows must use take(4)/drop(4))
    check("Joker selector uses take(4)/drop(4) rows", "JokerScoreOptions.take(4)" in main_kt and "JokerScoreOptions.drop(4)" in main_kt)
    check("Joker selector no longer single Row over all options", "JokerScoreOptions.forEach" not in main_kt)
    check("pill uses compact chip label", "str(jokerScoreChipRes(jokerScore))" in main_kt)
    # Balanced braces/parens in the two Kotlin files (rough syntax sanity)
    for rel in ["app/src/main/java/com/hosungna/golfbbopgi/GameLogic.kt", "app/src/main/java/com/hosungna/golfbbopgi/MainActivity.kt"]:
        src = _read(rel)
        check(f"{os.path.basename(rel)} braces balanced", src.count("{") == src.count("}"), f"{src.count('{')} vs {src.count('}')}")
        check(f"{os.path.basename(rel)} parens balanced", src.count("(") == src.count(")"), f"{src.count('(')} vs {src.count(')')}")
    print("  release metadata: versionCode 6 / versionName 1.0.5, bundle language split disabled, package + real AdMob IDs intact, 2-row selector wired")


def test_locale_switch():
    """v1.0.3 KO | EN live switch: no Compose stringResource cache, both locals provided, key(lang)."""
    main_kt = _read("app/src/main/java/com/hosungna/golfbbopgi/MainActivity.kt")
    check("no stringResource() left in MainActivity.kt", "stringResource(" not in main_kt)
    check("no host ctx.getString left in MainActivity.kt", "ctx.getString" not in main_kt)
    check("no Locale.getDefault() left in MainActivity.kt", "Locale.getDefault()" not in main_kt)
    check("LocalStrings wrapper defined", "class LocalizedStrings" in main_kt and "val LocalStrings" in main_kt)
    check("str() reads LocalStrings", "LocalStrings.current.get(id, *args)" in main_kt)
    check("LocalContext provides localized", "LocalContext provides localized" in main_kt)
    check("LocalConfiguration provides config", "LocalConfiguration provides config" in main_kt)
    check("LocalStrings provides strings", "LocalStrings provides strings" in main_kt)
    check("config.setLocale(locale)", "setLocale(locale)" in main_kt)
    check("config.setLocales(LocaleList(locale))", "setLocales(LocaleList(locale))" in main_kt)
    check("Locale.KOREAN / Locale.ENGLISH chosen by Lang", "Locale.KOREAN else Locale.ENGLISH" in main_kt)
    check("createConfigurationContext(config)", "createConfigurationContext(config)" in main_kt)
    check("key(lang) resets composition on language change", "key(lang) { content() }" in main_kt)
    check("localized host context used", "val hostContext = LocalHostContext.current" in main_kt)
    # Every label call goes through str(...) — 25 call sites (incl. 2 dynamic res-id chips)
    calls = re.findall(r"\bstr\(", main_kt)
    check("str() call sites present (>= 25)", len(calls) >= 25, str(len(calls)))
    # key/steps all inside the key(lang) block: both strings files have every label
    en = _load_strings("app/src/main/res/values/strings.xml")
    ko = _load_strings("app/src/main/res/values-ko/strings.xml")
    check("all KO/EN labels differ where expected (app_name)", en["app_name"] == "Golf Bbopgi" and ko["app_name"] == "골프 뽑기")
    print("  locale switch: LocalContext + LocalConfiguration + LocalStrings + key(lang), 0 stringResource calls")


def test_cup_animation():
    """v1.0.4 draw-stick cup (뽑기 통) animation: Canvas-drawn, zero new deps, wired into the draw flow."""
    anim_kt = _read("app/src/main/java/com/hosungna/golfbbopgi/DrawCupAnimation.kt")
    main_kt = _read("app/src/main/java/com/hosungna/golfbbopgi/MainActivity.kt")
    gradle = _read("app/build.gradle.kts")
    # Canvas + Animatable only: no image / Lottie / extra dependencies
    check("DrawCupAnimation.kt uses Compose Canvas", "Canvas(" in anim_kt and "androidx.compose.foundation.Canvas" in anim_kt)
    check("no Lottie / image deps added", "lottie" not in gradle.lower() and "lottie" not in main_kt.lower() and "lottie" not in anim_kt.lower())
    check("no image/R.drawable cup artwork", "R.drawable" not in anim_kt)
    dep_lines = [l.strip() for l in gradle.splitlines() if l.strip().startswith("implementation(") or l.strip().startswith("debugImplementation(")]
    check("dependency list unchanged (9 implementation + 1 debug)", len(dep_lines) == 10, str(len(dep_lines)))
    # ~0.65s quick animation (v1.0.5)
    m = re.search(r"const val DRAW_CUP_DURATION_MS\s*=\s*(\d+)", anim_kt)
    check("DRAW_CUP_DURATION_MS defined", m is not None)
    ms = int(m.group(1)) if m else 0
    check("cup animation 0.6–0.7s (~0.65s)", 600 <= ms <= 700, str(ms))
    # Cup artwork: 5 sticks with the exact brief colors (2 red, 2 green, 1 black joker + gold star)
    check("cup red #C83E37", "0xFFC83E37" in anim_kt)
    check("cup green #2E9A59", "0xFF2E9A59" in anim_kt)
    check("cup joker #1C1C1E", "0xFF1C1C1E" in anim_kt)
    check("cup gold #D8B86A", "0xFFD8B86A" in anim_kt)
    check("5 sticks drawn (2 red, 2 green, 1 joker)", anim_kt.count("StickArt(CupRed") == 2 and anim_kt.count("StickArt(CupGreen") == 2 and anim_kt.count("StickArt(CupJoker") == 1)
    check("tiny gold star on joker stick", "starPath(" in anim_kt and "color = CupGold" in anim_kt)
    # Wobble ±14°, jitter, stick pop, haptic ticks, reveal LongPress
    check("±14° decaying wobble", "14f * sin(" in anim_kt)
    check("horizontal jitter", "jitterFraction" in anim_kt and "translationX = jitterFraction * size.width" in anim_kt)
    check("stick pop bounce", "stickPop" in anim_kt)
    check("light tick haptics (TextHandleMove)", "HapticFeedbackType.TextHandleMove" in anim_kt)
    check("reveal LongPress haptic kept", "HapticFeedbackType.LongPress" in main_kt)
    # Reduced motion respected
    check("reduced motion reads ANIMATOR_DURATION_SCALE", "ANIMATOR_DURATION_SCALE" in anim_kt and "fun prefersReducedMotion" in anim_kt)
    check("startDraw skips cup when reduced motion on", "if (prefersReducedMotion(ctx))" in main_kt)
    # Wired into the draw flow: AnimatedContent swaps cards <-> cup, double-tap guarded
    check("AnimatedContent stage wired", "AnimatedContent(" in main_kt and "DrawCupStage(" in main_kt)
    check("cup replaces the 2x2 grid at StageHeight", "height(StageHeight)" in main_kt and "StageHeight = 173.dp" in main_kt)
    check("idle shows resting cup", "DrawCup(modifier = Modifier.size(width = 58.dp, height = 62.dp))" in main_kt)
    check("double-tap guard in startDraw", "fun startDraw(quick: Boolean) {\n        if (shaking) return" in main_kt)
    check("Draw button disabled while shaking / picking", "enabled = phase == DrawPhase.IDLE || phase == DrawPhase.COMPLETE" in main_kt)
    check("old 8-frame shuffle loop removed", "shuffleFrames" not in main_kt and "frameIdx" not in main_kt and "frames.getOrNull" not in main_kt)
    check("finishDraw lands the pre-chosen draw", "fun completeSession(final: PickSession)" in main_kt and "onDrawComplete(finalSticks, names)" in main_kt)
    check("cup stage progress 0→1 with Animatable", "Animatable(0f)" in anim_kt and "progress.animateTo(" in anim_kt)
    # All three Kotlin files: zero stringResource(, balanced braces/parens, no host ctx.getString / Locale.getDefault
    for rel in ["app/src/main/java/com/hosungna/golfbbopgi/GameLogic.kt",
                "app/src/main/java/com/hosungna/golfbbopgi/MainActivity.kt",
                "app/src/main/java/com/hosungna/golfbbopgi/DrawCupAnimation.kt"]:
        src = _read(rel)
        name = os.path.basename(rel)
        check(f"{name} zero stringResource(", "stringResource(" not in src)
        check(f"{name} zero ctx.getString", "ctx.getString" not in src)
        check(f"{name} zero Locale.getDefault()", "Locale.getDefault()" not in src)
        check(f"{name} braces balanced", src.count("{") == src.count("}"), f"{src.count('{')} vs {src.count('}')}")
        check(f"{name} parens balanced", src.count("(") == src.count(")"), f"{src.count('(')} vs {src.count(')')}")
    check("navigationBarsPadding kept", "navigationBarsPadding()" in main_kt)
    print(f"  cup animation: Canvas+Animatable 뽑기 통 {ms}ms (±14° wobble, jitter, stick pop, ticks), 2R+2G+1J sticks, AnimatedContent reveal, reduced-motion respected, 0 stringResource")


def test_interactive_ui():
    """v1.0.5 static wiring: 5 fanned mystery sticks, per-player tap reveal, Quick Draw / Auto-pick rest, reset."""
    main_kt = _read("app/src/main/java/com/hosungna/golfbbopgi/MainActivity.kt")
    logic_kt = _read("app/src/main/java/com/hosungna/golfbbopgi/GameLogic.kt")
    en = _load_strings("app/src/main/res/values/strings.xml")
    ko = _load_strings("app/src/main/res/values-ko/strings.xml")

    # Pure pick state machine lives in GameLogic.kt
    for token in ["const val STICK_COUNT = 5", "fun shuffledDeck(", "fun isValidDeck(", "data class PickSession(",
                  "fun pickSlot(", "fun autoPickRemaining(", "fun sticksFromSession(", "fun leftoverForSticks(",
                  "fun sessionToCode(", "fun sessionFromCode("]:
        check(f"GameLogic has {token.strip()}", token in logic_kt)

    # DrawScreen wiring: start → 0.65s cup → 5 sticks → pick → auto-advance → complete
    check("session hoisted for rotation + KO/EN switch (rememberSaveable)",
          "var sessionCode by rememberSaveable" in main_kt and "sessionFromCode(sessionCode)" in main_kt
          and "sessionToCode(it)" in main_kt)
    check("DrawScreen takes session + onSessionChange", "session: PickSession?," in main_kt and "onSessionChange: (PickSession?) -> Unit," in main_kt)
    check("startDraw shuffles all 5 sticks into a fresh session",
          "val fresh = PickSession(shuffledDeck(Random.Default))" in main_kt and "onSessionChange(fresh)" in main_kt)
    check("four phases wired", all(p in main_kt for p in ["DrawPhase.IDLE", "DrawPhase.SHAKING", "DrawPhase.PICKING", "DrawPhase.COMPLETE"]))
    check("three stage modes wired", all(p in main_kt for p in ["StageMode.CUP", "StageMode.PICK", "StageMode.GRID"]))
    check("cup hands off to the pick row", "onAnimationEnd = { onShakeEnd() }" in main_kt and "StageMode.PICK ->" in main_kt)
    check("PickRowStage drawn for the pick mode", "PickRowStage(" in main_kt and "private fun PickRowStage(" in main_kt)
    check("5 slots looped over the deck (STICK_COUNT)", "for (slot in session.deck.indices)" in main_kt and "(STICK_COUNT - 1) / 2f" in main_kt)
    check("fanned row (±7° per slot around bottom pivot)", "(slot - center) * 3.5f" in main_kt and "rotationZ = rot" in main_kt and "TransformOrigin(0.5f, 0.92f)" in main_kt)
    check("touch target >= 48dp", "heightIn(min = 48.dp)" in main_kt and "weight(1f)" in main_kt)
    check("mystery back is wooden/gold and numbered",
          "private fun MysteryStickBack(" in main_kt and "WoodLight, WoodMid, WoodDark" in main_kt and 'Text("$number"' in main_kt and 'Text("?", color = Gold' in main_kt)
    check("revealed stick turns over in its color with a spring",
          "private fun RevealedStick(" in main_kt and "Animatable(0.72f)" in main_kt and "DampingRatioMediumBouncy" in main_kt
          and "Stick.JOKER -> JokerDark" in main_kt and "Stick.JOKER -> \"★\"" in main_kt)
    check("pick records the stick + haptic pop + reveal flash",
          "val next = pickSlot(s, slot)" in main_kt and "onSessionChange(next)" in main_kt
          and "revealingSlot = slot" in main_kt and "HapticFeedbackConstants.CLOCK_TICK" in main_kt)
    check("reveal flash clears automatically (~0.45s)", "delay(450)" in main_kt and "revealingSlot = null" in main_kt)
    check("taken sticks fade with the player's initial + check mark",
          "ownerInitial = names.getOrElse(owner) { \"\" }.take(1)" in main_kt and "dim = true" in main_kt and 'Text("✓"' in main_kt)
    check("last pick completes the session automatically", "if (next.isComplete) completeSession(next)" in main_kt)
    check("completion records draw + history once via onDrawComplete",
          "val finalSticks = sticksFromSession(final) ?: return" in main_kt and "onDrawComplete(finalSticks, names)" in main_kt)
    check("2×2 grid sits below the pick row while picking", "if (picking && session != null)" in main_kt and "List(PLAYER_COUNT) { p -> session.stickOf(p) }" in main_kt)
    check("current player's card is highlighted with a pick hint", "highlightPlayer = session.turn" in main_kt and "highlighted -> str(R.string.pick_turn_hint)" in main_kt)
    check("prompt banner shows '{name} 차례 · 막대를 고르세요' via pick_prompt", "str(R.string.pick_prompt, names.getOrElse(session.turn) { \"\" })" in main_kt)
    check("progress + leftover surfaced in PairingCard",
          "str(R.string.pick_progress, session?.picks?.size ?: 0, PLAYER_COUNT)" in main_kt and "leftoverForSticks(sticks)?.let" in main_kt
          and "str(R.string.pick_leftover, stickPlainLabel(leftover))" in main_kt)
    check("primary button labels: Start Draw / Picking... / Draw again / Drawing...",
          all(x in main_kt for x in ["DrawPhase.SHAKING -> R.string.draw_shuffling", "DrawPhase.PICKING -> R.string.draw_picking",
                                      "DrawPhase.IDLE -> R.string.draw_button", "DrawPhase.COMPLETE -> R.string.draw_again"]))
    check("secondary text button: Quick Draw ↔ Auto-pick rest",
          "if (phase != DrawPhase.SHAKING) {" in main_kt and "if (phase == DrawPhase.PICKING) autoPickRest() else startDraw(quick = true)" in main_kt
          and "str(if (phase == DrawPhase.PICKING) R.string.auto_pick_rest else R.string.quick_draw)" in main_kt)
    check("Quick Draw deals all 4 automatically after the shake",
          "if (quickAfterShake) completeSession(autoPickRemaining(s))" in main_kt and "if (quick) completeSession(autoPickRemaining(fresh))" in main_kt)
    check("Auto-pick rest completes remaining picks", "fun autoPickRest()" in main_kt and "completeSession(autoPickRemaining(s))" in main_kt)
    check("reset clears picks + colors → resting cup",
          "fun resetAll()" in main_kt and "onSessionChange(null)\n        onSticksChange(null)" in main_kt)
    check("reset shown during picking too", "if (sticks != null || session != null) {" in main_kt)
    check("reduced motion skips the 0.65s shake (straight to picking / quick deal)", "if (prefersReducedMotion(ctx)) {" in main_kt)

    # Exact strings required by the brief (KO + EN text parity)
    check("KO pick_prompt exact", ko.get("pick_prompt") == "%1$s 차례 · 막대를 고르세요", repr(ko.get("pick_prompt")))
    check("EN pick_prompt exact", en.get("pick_prompt") == "%1$s\\'s turn · Pick a stick", repr(en.get("pick_prompt")))
    check("KO draw_button = 뽑기 시작", ko.get("draw_button") == "뽑기 시작", repr(ko.get("draw_button")))
    check("EN draw_button = Start Draw", en.get("draw_button") == "Start Draw", repr(en.get("draw_button")))
    check("KO quick_draw = 한번에 뽑기", ko.get("quick_draw") == "한번에 뽑기", repr(ko.get("quick_draw")))
    check("EN quick_draw = Quick Draw", en.get("quick_draw") == "Quick Draw", repr(en.get("quick_draw")))
    check("KO auto_pick_rest = 나머지 자동 뽑기", ko.get("auto_pick_rest") == "나머지 자동 뽑기", repr(ko.get("auto_pick_rest")))
    check("EN auto_pick_rest = Auto-pick rest", en.get("auto_pick_rest") == "Auto-pick rest", repr(en.get("auto_pick_rest")))
    check("KO pick_progress format args", ko.get("pick_progress") == "%1$d / %2$d 선택됨", repr(ko.get("pick_progress")))
    check("EN pick_progress format args", en.get("pick_progress") == "%1$d of %2$d picked", repr(en.get("pick_progress")))
    check("KO pick_leftover format arg", ko.get("pick_leftover") == "남은 막대: %1$s", repr(ko.get("pick_leftover")))
    check("EN pick_leftover format arg", en.get("pick_leftover") == "Leftover: %1$s", repr(en.get("pick_leftover")))
    for key in ["pick_prompt", "pick_done", "pick_progress", "pick_leftover", "pick_turn_hint", "pick_wait",
                "draw_picking", "quick_draw", "auto_pick_rest"]:
        check(f"new string {key} in both EN and KO", key in en and key in ko and en[key] != "" and ko[key] != "")
    # Every new string is read through str() (dynamic resources included) — zero stringResource
    check("zero stringResource in all Kotlin", all("stringResource(" not in _read(f"app/src/main/java/com/hosungna/golfbbopgi/{n}") for n in ["GameLogic.kt", "MainActivity.kt", "DrawCupAnimation.kt"]))
    print("  interactive UI: 5-slot fanned row, per-pick spring reveal + haptic, auto-advance, prompt banner, Quick Draw / Auto-pick rest, reset, KO+EN strings")


def main():
    print("골프 뽑기 (Golf Bbopgi) v1.0.5 logic verification")
    for fn in [test_pool_and_draw, test_team_formation, test_joker_score_and_readout,
               test_code_roundtrip, test_history, test_settings_json,
               test_interactive_pick, test_string_resources, test_release_metadata,
               test_locale_switch, test_cup_animation, test_interactive_ui]:
        print(f"- {fn.__name__}")
        fn()
    print(f"\nALL TESTS PASSED ({PASS} assertions)")


if __name__ == "__main__":
    main()
