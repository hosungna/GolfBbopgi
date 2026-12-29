#!/usr/bin/env python3
"""Python mirror + unit tests for golfbbopgi-repo GameLogic.kt (v1.0.1).

Run:  python3 tools/logic_test.py

Every function below mirrors the Kotlin function of the same name in
app/src/main/java/com/hosungna/golfbbopgi/GameLogic.kt so the 5-stick draw,
2v2 team pairing with the Joker joining the solo color, the Joker score
labels/pill, the last-10 history and the settings/history JSON can be
verified independently.
"""
import itertools
import json
import random
import sys

PLAYER_COUNT = 4
HISTORY_MAX = 10
DEFAULT_JOKER_SCORE = 1
RED, GREEN, JOKER = "R", "G", "J"
STICK_POOL = [RED, RED, GREEN, GREEN, JOKER]
JOKER_SCORE_OPTIONS = [-1, 0, 1, 2]

# Mirror of jokerScoreLabelRes() → string resource key
JOKER_LABEL_RES = {-1: "joker_birdie", 0: "joker_par", 1: "joker_bogey", 2: "joker_double"}
JOKER_LABELS_KO = {"joker_birdie": "버디 -1", "joker_par": "파 0", "joker_bogey": "보기 +1", "joker_double": "더블 +2"}
JOKER_LABELS_EN = {"joker_birdie": "Birdie -1", "joker_par": "Par 0", "joker_bogey": "Bogey +1", "joker_double": "Double +2"}


# ── Mirrors of GameLogic.kt ──────────────────────────────────────────────────

def draw_sticks(rng):
    pool = STICK_POOL[:]
    rng.shuffle(pool)
    return pool[:PLAYER_COUNT]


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
    return JOKER_LABEL_RES[-1 if score == -1 else 0 if score == 0 else 1 if score == 1 else 2]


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


def team_side_text(indices, sticks, names, joker_score):
    members = " · ".join((f"⚫ {names[i]}" if sticks[i] == JOKER else names[i]) for i in indices)
    return f"{members} ({score_num(joker_score)})" if has_joker(indices, sticks) else members


def pairing_text(sticks, names, joker_score):
    """The annotated readout minus styling: 🔴 red side   VS   🟢 green side."""
    red = red_team_indices(sticks)
    green = green_team_indices(sticks)
    return f"🔴 {team_side_text(red, sticks, names, joker_score)}   VS   🟢 {team_side_text(green, sticks, names, joker_score)}"


def settings_to_json(names, joker_score, lang):
    return json.dumps({"names": list(names), "jokerScore": joker_score, "lang": lang})


def settings_from_json(text):
    """Mirror of settingsFromJson(): accepts v1.0.1 and v1.0.0 settings JSON, coerces jokerScore to -1..2."""
    try:
        o = json.loads(text)
        names_arr = o.get("names") if isinstance(o.get("names"), list) else None
        names = [str(names_arr[i])[:12] if names_arr and i < len(names_arr) else "" for i in range(PLAYER_COUNT)]
        lang = o.get("lang", "KO")
        if lang not in ("KO", "EN"):
            lang = "KO"
        joker = int(o.get("jokerScore", DEFAULT_JOKER_SCORE))
        joker = max(-1, min(2, joker))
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
                "jokerScore": max(-1, min(2, int(o.get("joker", DEFAULT_JOKER_SCORE)))),
                "timeMillis": int(o.get("t", 0)),
            })
        return out[:HISTORY_MAX]
    except Exception:
        return []


PASS = 0


def check(name, cond, detail=""):
    global PASS
    if not cond:
        print(f"FAIL: {name} {detail}")
        sys.exit(1)
    PASS += 1


def test_pool_and_draw():
    check("pool is exactly [R,R,G,G,J]", STICK_POOL == [RED, RED, GREEN, GREEN, JOKER])
    check("joker score options exactly [-1,0,1,2]", JOKER_SCORE_OPTIONS == [-1, 0, 1, 2])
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
    check("label res mapping", [joker_score_label_res(s) for s in JOKER_SCORE_OPTIONS] == ["joker_birdie", "joker_par", "joker_bogey", "joker_double"])
    check("KO labels", [JOKER_LABELS_KO[joker_score_label_res(s)] for s in JOKER_SCORE_OPTIONS] == ["버디 -1", "파 0", "보기 +1", "더블 +2"])
    check("EN labels", [JOKER_LABELS_EN[joker_score_label_res(s)] for s in JOKER_SCORE_OPTIONS] == ["Birdie -1", "Par 0", "Bogey +1", "Double +2"])
    check("scoreNum(-1)", score_num(-1) == "-1")
    check("scoreNum(0)", score_num(0) == "0")
    check("scoreNum(+1)", score_num(1) == "+1")
    check("scoreNum(+2)", score_num(2) == "+2")

    # Brief example: 🔴 민수 · 철수   VS   🟢 영희 · ⚫ 호성 (+1)
    names = ["민수", "철수", "영희", "호성"]
    sticks = [RED, RED, GREEN, JOKER]
    check("brief example readout", pairing_text(sticks, names, 1) == "🔴 민수 · 철수   VS   🟢 영희 · ⚫ 호성 (+1)", pairing_text(sticks, names, 1))
    # Changing the Joker score after the draw updates the readout suffix immediately
    check("joker +2 updates readout", pairing_text(sticks, names, 2) == "🔴 민수 · 철수   VS   🟢 영희 · ⚫ 호성 (+2)")
    check("joker 0 updates readout", pairing_text(sticks, names, 0) == "🔴 민수 · 철수   VS   🟢 영희 · ⚫ 호성 (0)")
    check("joker -1 updates readout", pairing_text(sticks, names, -1) == "🔴 민수 · 철수   VS   🟢 영희 · ⚫ 호성 (-1)")
    # Joker on the red side (1R 2G 1J)
    check("joker on red side readout", pairing_text([JOKER, GREEN, GREEN, RED], names, 1) == "🔴 ⚫ 민수 · 호성 (+1)   VS   🟢 철수 · 영희", pairing_text([JOKER, GREEN, GREEN, RED], names, 1))
    # 2R 2G: no joker suffix anywhere
    check("no joker readout has no suffix", pairing_text([RED, GREEN, RED, GREEN], names, 1) == "🔴 민수 · 영희   VS   🟢 철수 · 호성")
    # Joker score changes never alter the team split
    for s in JOKER_SCORE_OPTIONS:
        check("split independent of joker score", red_team_indices(sticks) == [0, 1] and green_team_indices(sticks) == [2, 3])
    print("  joker score: 4 chips (버디 -1 / 파 0 / 보기 +1 / 더블 +2), readout (+N) updates on change")


def test_code_roundtrip():
    seen = set()
    for perm in itertools.permutations(STICK_POOL, 4):
        sticks = list(perm)
        code = sticks_to_code(sticks)
        seen.add(code)
        check("roundtrip", sticks_from_code(code) == sticks)
    check("30 unique codes", len(seen) == 30, str(len(seen)))
    check("code is 4 letters", all(len(c) == 4 for c in seen))
    for bad in ["", "RG", "RRRG", "GGGG", "RRJJ", "JJJJ", "RXGG", "rrgg", "RGGR ", None]:
        if bad is None:
            continue
        check(f"invalid code rejected: {bad!r}", sticks_from_code(bad) is None)
    check("RRGG (no joker) is a valid draw", sticks_from_code("RRGG") == [RED, RED, GREEN, GREEN])
    print("  sticks code: 30 valid codes round-trip; malformed/out-of-pool codes rejected")


def test_history():
    h = []
    for i in range(15):
        rec = {"sticks": [RED, RED, GREEN, JOKER] if i % 2 else [GREEN, RED, GREEN, RED],
               "names": ["민수", "철수", "영희", "호성"], "jokerScore": JOKER_SCORE_OPTIONS[i % 4], "timeMillis": 1000 + i}
        h = add_history(h, rec)
    check("history capped at 10", len(h) == 10, str(len(h)))
    check("newest first", [r["timeMillis"] for r in h] == [1014, 1013, 1012, 1011, 1010, 1009, 1008, 1007, 1006, 1005])
    check("history max constant", HISTORY_MAX == 10)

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
    print("  history: newest-first list capped at 10, JSON round-trip, invalid entries skipped")


def test_settings_json():
    text = settings_to_json(["민수", "", "영희", ""], 2, "EN")
    got = settings_from_json(text)
    check("settings roundtrip", got == {"names": ["민수", "", "영희", ""], "jokerScore": 2, "lang": "EN"}, str(got))
    check("default settings json", settings_from_json(settings_to_json(["", "", "", ""], 1, "KO")) == {"names": ["", "", "", ""], "jokerScore": 1, "lang": "KO"})

    # v1.0.0 "settings_v1" JSON has the same names/jokerScore/lang fields plus round stuff → still loads (migration)
    legacy = json.dumps({
        "names": ["A", "B", "C", "D"], "currency": "USD", "buyIn": 100, "stake": 10, "penaltyAmount": 5,
        "jokerScore": -1, "oecdOn": True, "presetSamsam": True, "presetIsang": False,
        "presetNado": False, "presetDingdong": False, "lang": "KO",
    })
    mig = settings_from_json(legacy)
    check("legacy v1.0.0 settings migrate names/lang/joker", mig == {"names": ["A", "B", "C", "D"], "jokerScore": -1, "lang": "KO"}, str(mig))

    # Joker score coercion to -1..2 (e.g. a hand-edited or corrupted value)
    check("jokerScore 99 → 2", settings_from_json(json.dumps({"names": ["", "", "", ""], "jokerScore": 99, "lang": "KO"}))["jokerScore"] == 2)
    check("jokerScore -5 → -1", settings_from_json(json.dumps({"names": ["", "", "", ""], "jokerScore": -5, "lang": "KO"}))["jokerScore"] == -1)
    check("missing jokerScore → default 1", settings_from_json(json.dumps({"names": [], "lang": "EN"}))["jokerScore"] == 1)
    check("unknown lang → KO", settings_from_json(json.dumps({"names": [], "lang": "XX"}))["lang"] == "KO")
    check("names padded to 4", settings_from_json(json.dumps({"names": ["only"], "lang": "KO"}))["names"] == ["only", "", "", ""])
    check("name clipped to 12 chars", settings_from_json(json.dumps({"names": ["1234567890123456"], "lang": "KO"}))["names"][0] == "123456789012")
    check("garbage settings → None (caller falls back to defaults)", settings_from_json("not json") is None)
    print("  settings: JSON round-trip, v1.0.0 settings_v1 migration, jokerScore coerced to -1..2")


def main():
    print("골프 뽑기 (Golf Bbopgi) v1.0.1 logic verification")
    for fn in [test_pool_and_draw, test_team_formation, test_joker_score_and_readout,
               test_code_roundtrip, test_history, test_settings_json]:
        print(f"- {fn.__name__}")
        fn()
    print(f"\nALL TESTS PASSED ({PASS} assertions)")


if __name__ == "__main__":
    main()
