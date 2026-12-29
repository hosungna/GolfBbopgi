#!/usr/bin/env python3
"""Python mirror + unit tests for golfbbopgi-repo GameLogic.kt.

Run:  python3 tools/logic_test.py

Every function below mirrors the Kotlin function of the same name in
app/src/main/java/com/hosungna/golfbbopgi/GameLogic.kt so the draw,
team formation, Joker scoring, 배판 carryover, OECD badge, penalty /
bonus split and settlement transfer math can be verified independently.
"""
import itertools
import random
import sys

HOLE_COUNT = 18
PLAYER_COUNT = 4
MAX_MULTIPLIER = 1024
RED, GREEN, JOKER = "R", "G", "J"
STICK_POOL = [RED, RED, GREEN, GREEN, JOKER]


# ── Mirrors of GameLogic.kt ──────────────────────────────────────────────────

def draw_sticks(rng):
    pool = STICK_POOL[:]
    rng.shuffle(pool)
    return pool[:PLAYER_COUNT]


def red_team_indices(sticks):
    reds = [i for i in range(PLAYER_COUNT) if sticks[i] == RED]
    joker = next((i for i in range(PLAYER_COUNT) if sticks[i] == JOKER), None)
    return reds if (len(reds) == 2 or joker is None) else sorted(reds + [joker])


def green_team_indices(sticks):
    red = set(red_team_indices(sticks))
    return [i for i in range(PLAYER_COUNT) if i not in red]


def applied_score(sticks, player, actual, joker_score):
    return joker_score if sticks[player] == JOKER else actual


def evaluate_hole(hole, joker_score):
    sticks = hole.get("sticks")
    if sticks is None:
        return None
    red = red_team_indices(sticks)
    green = green_team_indices(sticks)
    scores = hole["scores"]
    red_total = sum(applied_score(sticks, i, scores[i], joker_score) for i in red)
    green_total = sum(applied_score(sticks, i, scores[i], joker_score) for i in green)
    if red_total < green_total:
        winner = 1
    elif green_total < red_total:
        winner = 2
    else:
        winner = 0
    return {"red_team": red, "green_team": green,
            "red_total": red_total, "green_total": green_total, "winner": winner}


def hole_multipliers(holes, joker_score):
    out = []
    carry = 1
    for h in holes:
        out.append(carry)
        if h.get("completed"):
            res = evaluate_hole(h, joker_score)
            carry = min(carry * 2, MAX_MULTIPLIER) if (res and res["winner"] == 0) else 1
    return out


def hole_balance_deltas(hole, multiplier, joker_score, stake):
    d = [0] * PLAYER_COUNT
    res = evaluate_hole(hole, joker_score)
    if res and res["winner"] != 0:
        amt = stake * multiplier
        for i in res["red_team"]:
            d[i] += amt if res["winner"] == 1 else -amt
        for i in res["green_team"]:
            d[i] += amt if res["winner"] == 2 else -amt
    for ev in hole.get("events", []):
        for p in range(PLAYER_COUNT):
            d[p] += ev["deltas"][p]
    return d


def compute_balances(game, settings):
    mults = hole_multipliers(game["holes"], settings["jokerScore"])
    bal = [0] * PLAYER_COUNT
    for i, h in enumerate(game["holes"]):
        d = hole_balance_deltas(h, mults[i], settings["jokerScore"], settings["stake"])
        for p in range(PLAYER_COUNT):
            bal[p] += d[p]
    return bal


def is_oecd_qualified(balance, settings):
    return settings["oecdOn"] and balance >= settings["buyIn"]


def split_amount(total, count):
    if count <= 0:
        return []
    base, rem = divmod(total, count)
    return [base + (1 if i < rem else 0) for i in range(count)]


def penalty_recipients(player, balances, buy_in):
    others = [i for i in range(PLAYER_COUNT) if i != player]
    non_oecd = [i for i in others if balances[i] < buy_in]
    return non_oecd if non_oecd else others


def make_penalty_event(player, kind, amount, balances, buy_in):
    recipients = penalty_recipients(player, balances, buy_in)
    shares = split_amount(amount, len(recipients))
    d = [0] * PLAYER_COUNT
    d[player] -= amount
    for idx, r in enumerate(recipients):
        d[r] += shares[idx]
    return {"kind": kind, "player": player, "amount": amount, "deltas": d}


def make_bonus_event(player, kind, amount):
    payers = [i for i in range(PLAYER_COUNT) if i != player]
    shares = split_amount(amount, len(payers))
    d = [0] * PLAYER_COUNT
    d[player] += amount
    for idx, p in enumerate(payers):
        d[p] -= shares[idx]
    return {"kind": kind, "player": player, "amount": amount, "deltas": d}


def settlement_transfers(balances):
    rem = list(balances)
    out = []
    while True:
        debtors = [i for i in range(PLAYER_COUNT) if rem[i] < 0]
        creditors = [i for i in range(PLAYER_COUNT) if rem[i] > 0]
        if not debtors or not creditors:
            break
        debtor = min(debtors, key=lambda i: rem[i])
        creditor = max(creditors, key=lambda i: rem[i])
        amount = min(-rem[debtor], rem[creditor])
        out.append((debtor, creditor, amount))
        rem[debtor] += amount
        rem[creditor] -= amount
    return out


def format_money(amount, symbol, signed=False):
    body = f"{abs(amount):,}"
    sign = "+" if (amount > 0 and signed) else ("-" if amount < 0 else "")
    return sign + symbol + body


def _hole(scores=(0, 0, 0, 0), sticks=None, events=None, completed=False):
    return {"scores": list(scores), "sticks": sticks, "events": list(events or []), "completed": completed}


def _game(holes):
    full = list(holes) + [_hole() for _ in range(HOLE_COUNT - len(holes))]
    return {"holes": full[:HOLE_COUNT]}


def _settings(stake=10, buy_in=30, joker=1, penalty=5, oecd_on=True):
    return {"stake": stake, "buyIn": buy_in, "jokerScore": joker,
            "penaltyAmount": penalty, "oecdOn": oecd_on}


PASS = 0


def check(name, cond, detail=""):
    global PASS
    if not cond:
        print(f"FAIL: {name} {detail}")
        sys.exit(1)
    PASS += 1


def test_pool_and_draw():
    check("pool composition", STICK_POOL.count(RED) == 2 and STICK_POOL.count(GREEN) == 2 and STICK_POOL.count(JOKER) == 1)
    rng = random.Random(20261228)
    n = 40000
    missing_joker = missing_red = missing_green = 0
    marg_counts = [[0, 0, 0] for _ in range(PLAYER_COUNT)]
    for _ in range(n):
        d = draw_sticks(rng)
        check("draw length", len(d) == 4)
        check("unique sticks within pool", d.count(RED) <= 2 and d.count(GREEN) <= 2 and d.count(JOKER) <= 1)
        # exactly one pool stick is left out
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
            check("2R2G: reds vs greens", red == reds and green == greens)
        elif (r_cnt, g_cnt, j_cnt) == (2, 1, 1):
            count_by_shape["2R1GJ"] += 1
            check("2R1GJ: reds vs green+joker", red == reds and green == sorted(greens + joker))
        elif (r_cnt, g_cnt, j_cnt) == (1, 2, 1):
            count_by_shape["1R2GJ"] += 1
            check("1R2GJ: red+joker vs greens", red == sorted(reds + joker) and green == greens)
        else:
            check("unexpected shape", False, str(sticks))
    check("all 30 unique ordered sequences covered", sum(count_by_shape.values()) == 30, str(count_by_shape))
    # Multiply back by the labelled realizations (2 reds, 2 greens are distinguishable sticks): 24 / 48 / 48 of 120
    weighted = {"2R2G": count_by_shape["2R2G"] * 4, "2R1GJ": count_by_shape["2R1GJ"] * 4, "1R2GJ": count_by_shape["1R2GJ"] * 4}
    check("shape counts 24/48/48 of 120", count_by_shape == {"2R2G": 6, "2R1GJ": 12, "1R2GJ": 12} and weighted == {"2R2G": 24, "2R1GJ": 48, "1R2GJ": 48}, str(weighted))
    # Explicit examples from the rule sheet
    check("example 2R2G", red_team_indices([RED, GREEN, RED, GREEN]) == [0, 2])
    check("example 2R1GJ", red_team_indices([GREEN, RED, RED, JOKER]) == [1, 2] and green_team_indices([GREEN, RED, RED, JOKER]) == [0, 3])
    check("example 1R2GJ", red_team_indices([GREEN, JOKER, GREEN, RED]) == [1, 3] and green_team_indices([GREEN, JOKER, GREEN, RED]) == [0, 2])
    print(f"  team formation: exhaustive over {sum(count_by_shape.values())} unique ordered draws = 120 labelled draws ({weighted})")


def test_joker_scoring():
    # 1R 1J 2G: player 2 has the Joker → red = {0, 2}, green = {1, 3}
    sticks = [RED, GREEN, JOKER, GREEN]
    hole = _hole(scores=[0, 0, 4, 0], sticks=sticks)
    r_plus = evaluate_hole(hole, 1)
    r_par = evaluate_hole(hole, 0)
    r_minus = evaluate_hole(hole, -1)
    check("joker +1: green wins (red 0+1 vs green 0)", r_plus["red_total"] == 1 and r_plus["green_total"] == 0 and r_plus["winner"] == 2, str(r_plus))
    check("joker 0 ties the hole", r_par["red_total"] == 0 and r_par["green_total"] == 0 and r_par["winner"] == 0, str(r_par))
    check("joker -1: red wins (red 0-1 vs green 0)", r_minus["red_total"] == -1 and r_minus["green_total"] == 0 and r_minus["winner"] == 1, str(r_minus))
    check("joker actual score (4) is ignored", r_plus["red_total"] == 1)
    check("joker actual score is replaced", applied_score(sticks, 2, 4, 1) == 1)
    check("non-joker score is kept", applied_score(sticks, 3, -2, 1) == -2)
    # 2R 1G 1J: Joker joins the single Green → green team
    sticks2 = [RED, JOKER, GREEN, RED]
    check("joker joins single-stick team", red_team_indices(sticks2) == [0, 3] and green_team_indices(sticks2) == [1, 2])
    hole2 = _hole(scores=[-1, 3, 2, 0], sticks=sticks2)
    res2 = evaluate_hole(hole2, 1)
    check("2R1GJ totals", res2["red_total"] == -1 and res2["green_total"] == 2 + 1 and res2["winner"] == 1, str(res2))
    print("  joker scoring: replacement score (+1 / 0 / -1) verified, incl. outcome flips")


def test_multiplier_carryover():
    s = _settings(joker=1)
    # H1 tie, H2 tie, H3 decided, H4 tie, H5 drawn but still in progress
    holes = [
        _hole(scores=[0, 0, 0, 0], sticks=[RED, GREEN, RED, GREEN], completed=True),   # H1 0-0 tie
        _hole(scores=[1, 0, 0, 1], sticks=[RED, RED, GREEN, GREEN], completed=True),   # H2 1-1 tie
        _hole(scores=[0, 0, 0, 1], sticks=[RED, RED, GREEN, GREEN], completed=True),   # H3 red 0 vs green 1 → red
        _hole(scores=[0, 0, 0, 0], sticks=[RED, RED, GREEN, GREEN], completed=True),   # H4 0-0 tie
        _hole(scores=[0, 0, 0, 1], sticks=[RED, RED, GREEN, GREEN], completed=False),  # H5 in progress
    ]
    mults = hole_multipliers(_game(holes)["holes"], s["jokerScore"])[:5]
    check("배판 multipliers 1,2,4,1,2", mults == [1, 2, 4, 1, 2], str(mults))
    # Editing H2 into a decided hole recalculates everything downstream: H3 ×1, H4 ×1, H5 ×2
    holes2 = [dict(h) for h in holes]
    holes2[1] = _hole(scores=[0, 0, 0, 1], sticks=[RED, RED, GREEN, GREEN], completed=True)  # red wins
    mults2 = hole_multipliers(_game(holes2)["holes"], s["jokerScore"])[:5]
    check("editing H2 recalculates downstream", mults2 == [1, 2, 1, 1, 2], str(mults2))
    # An in-progress tied hole does not double the next hole until "Next Hole" (completed)
    in_progress = _hole(scores=[0, 0, 0, 0], sticks=[RED, RED, GREEN, GREEN], completed=False)
    decided = _hole(scores=[0, 0, 0, 1], sticks=[RED, RED, GREEN, GREEN], completed=True)
    mults3 = hole_multipliers(_game([in_progress, decided])["holes"], s["jokerScore"])[:2]
    check("in-progress tie does not carry until completed", mults3 == [1, 1], str(mults3))
    completed_tie = dict(in_progress, completed=True)
    mults4 = hole_multipliers(_game([completed_tie, dict(decided, scores=[0, 0, 0, 0])])["holes"], s["jokerScore"])[:3]
    check("completed ties double consecutively", mults4 == [1, 2, 4], str(mults4))
    # No payout on tied holes
    g = _game([holes[0], holes[1]])
    check("tied holes pay nothing", compute_balances(g, s) == [0, 0, 0, 0])
    # Payout scales with the carryover multiplier: H3 is ×4 → red wins 40 each
    b = compute_balances(_game(holes[:3]), s)
    check("×4 payout on H3", b == [40, 40, -40, -40], str(b))
    print("  배판 carryover: ×1→×2→×4→×1 sequence, cascade on edit, no payout on ties")


def test_full_scenario():
    """Hand-computed 7-hole scenario with Joker, 배판, OECD boundary, penalty and bonus."""
    s = _settings(stake=10, buy_in=30, joker=1, penalty=5)
    h1 = _hole(scores=[0, 1, 1, 1], sticks=[RED, RED, GREEN, GREEN], completed=True)     # red 1 vs green 2 → red +10
    h2 = _hole(scores=[0, 0, 4, 0], sticks=[RED, GREEN, JOKER, RED], completed=True)     # joker p2 → red 0, green 1 → red +10
    h3 = _hole(scores=[1, 1, 0, 4], sticks=[RED, GREEN, GREEN, JOKER], completed=True)   # joker p3 → red 2, green 1 → green +10
    h4 = _hole(scores=[0, 0, 0, 0], sticks=[RED, GREEN, RED, GREEN], completed=True)     # tie → 배판
    h5 = _hole(scores=[0, 1, 1, 0], sticks=[RED, RED, GREEN, GREEN], completed=True)     # ×2, 1-1 tie → 배판 ×4
    h6 = _hole(scores=[0, 0, 0, 1], sticks=[GREEN, RED, RED, GREEN], completed=True)     # ×4, red 0 vs green 1 → red +40 each
    holes = [h1, h2, h3, h4, h5, h6]
    g = _game(holes)
    mults = hole_multipliers(g["holes"], s["jokerScore"])[:7]
    check("scenario multipliers", mults == [1, 1, 1, 1, 2, 4, 1], str(mults))

    b = compute_balances(_game(holes[:1]), s)
    check("after hole 1", b == [10, 10, -10, -10], str(b))
    b = compute_balances(_game(holes[:2]), s)
    check("after hole 2", b == [20, 0, -20, 0], str(b))
    b = compute_balances(_game(holes[:3]), s)
    check("after hole 3", b == [10, 10, -10, -10], str(b))
    b = compute_balances(_game(holes[:4]), s)
    check("after hole 4 (tie)", b == [10, 10, -10, -10], str(b))
    b = compute_balances(_game(holes[:5]), s)
    check("after hole 5 (×2 tie)", b == [10, 10, -10, -10], str(b))
    b = compute_balances(_game(holes[:6]), s)
    check("after hole 6 (×4 red win)", b == [-30, 50, 30, -50], str(b))

    # OECD: buy-in 30 → P1 (50) and P2 (30, exact boundary) qualify; P0 (-30) and P3 (-50) do not
    oecd = [is_oecd_qualified(x, s) for x in b]
    check("OECD flags (boundary 30 >= 30)", oecd == [False, True, True, False], str(oecd))
    check("OECD off disables badge", not is_oecd_qualified(50, _settings(buy_in=30, oecd_on=False)))

    # Hole 7: P1 (OECD) pays a 5 hazard penalty → split among non-OECD P0, P3 → +3 / +2
    ev_pen = make_penalty_event(1, "HAZARD", 5, b, s["buyIn"])
    check("penalty recipients are non-OECD P0,P3", ev_pen["deltas"] == [3, -5, 0, 2], str(ev_pen["deltas"]))
    check("penalty zero-sum", sum(ev_pen["deltas"]) == 0)
    h7 = _hole(scores=[0, 0, 1, 1], sticks=[RED, RED, GREEN, GREEN], events=[ev_pen], completed=True)
    b7 = compute_balances(_game(holes + [h7]), s)
    check("after hole 7 (penalty + red win)", b7 == [-17, 55, 20, -58], str(b7))
    check("P2 lost OECD after dropping to 20", [is_oecd_qualified(x, s) for x in b7] == [False, True, False, False])

    # 딩동댕 bonus: P3 taps nearest → receives +5, other 3 pay 2/2/1
    ev_bon = make_bonus_event(3, "NEAREST", 5)
    check("bonus deltas", ev_bon["deltas"] == [-2, -2, -1, 5], str(ev_bon["deltas"]))
    h7 = dict(h7, events=[ev_pen, ev_bon])
    b8 = compute_balances(_game(holes + [h7]), s)
    check("after bonus", b8 == [-19, 53, 19, -53], str(b8))

    tr = settlement_transfers(b8)
    check("settlement transfers", tr == [(3, 1, 53), (0, 2, 19)], str(tr))
    _assert_transfers_settle(b8, tr)

    # Settlement share text numbers (formatting mirror)
    check("format +$30", format_money(30, "$", True) == "+$30")
    check("format -$20", format_money(-20, "$", True) == "-$20")
    check("format ₩100,000", format_money(100000, "₩") == "₩100,000")
    check("format +₩30,000", format_money(30000, "₩", True) == "+₩30,000")
    check("format $0", format_money(0, "$", True) == "$0")
    print("  full scenario: balances [-19, 53, 19, -53], OECD boundary, penalty/bonus, transfers (3→1 53, 0→2 19)")


def _assert_transfers_settle(balances, transfers):
    settled = list(balances)
    for frm, to, amount in transfers:
        check("transfer amount positive", amount > 0)
        check("payer is in debt", settled[frm] < 0, str(settled))
        check("receiver is in credit", settled[to] > 0, str(settled))
        settled[frm] += amount
        settled[to] -= amount
    check("transfers settle every balance", settled == [0, 0, 0, 0], str(settled))
    check("at most 3 transfers for 4 players", len(transfers) <= 3, str(transfers))


def test_split_and_penalty_rules():
    check("split 5 by 3", split_amount(5, 3) == [2, 2, 1])
    check("split 10 by 3", split_amount(10, 3) == [4, 3, 3])
    check("split 5000 by 3", split_amount(5000, 3) == [1667, 1667, 1666])
    check("split 5000 by 2", split_amount(5000, 2) == [2500, 2500])
    check("split 10000 by 1", split_amount(10000, 1) == [10000])

    buy_in = 100000
    # Only one non-OECD other (P3) → takes the whole 5000
    b = [60000, 120000, 110000, -290000]
    ev = make_penalty_event(0, "OB", 5000, b, buy_in)
    check("single non-OECD recipient takes all", ev["deltas"] == [-5000, 0, 0, 5000], str(ev["deltas"]))
    # Two non-OECD others (P2, P3) → 2500 / 2500
    b_tw = [60000, 120000, -50000, -132000]
    ev_tw = make_penalty_event(0, "BUNKER", 5000, b_tw, buy_in)
    check("two non-OECD recipients split 2500/2500", ev_tw["deltas"] == [-5000, 0, 2500, 2500], str(ev_tw["deltas"]))
    # All other 3 are OECD → split among all 3 others: 1667 / 1667 / 1666
    b2 = [150000, 120000, 110000, 100000]
    ev2 = make_penalty_event(0, "OB", 5000, b2, buy_in)
    check("all-OECD others get 1667/1667/1666", ev2["deltas"] == [-5000, 1667, 1667, 1666], str(ev2["deltas"]))
    check("penalty always zero-sum", sum(ev2["deltas"]) == 0)
    # USD $5 by 3 payers
    ev4 = make_bonus_event(1, "HOLE_IN_ONE", 5)
    check("$5 bonus payers 2/2/1", ev4["deltas"] == [-2, 5, -2, -1], str(ev4["deltas"]))
    ev5 = make_bonus_event(2, "FIRST_GREEN", 10)
    check("$10 bonus to P2", ev5["deltas"] == [-4, -3, 10, -3], str(ev5["deltas"]))
    for ev in (ev4, ev5):
        check("bonus zero-sum", sum(ev["deltas"]) == 0)
    print("  penalty/bonus split: non-OECD targeting, all-OECD fallback, remainder distribution, zero-sum")


def test_transfers_random():
    rng = random.Random(7)
    for _ in range(5000):
        raw = [rng.randint(-40, 40) * 10 for _ in range(3)]
        raw.append(-sum(raw))
        if abs(raw[3]) > 1000:
            continue
        tr = settlement_transfers(raw)
        _assert_transfers_settle(raw, tr)
    check("zero balances need no transfers", settlement_transfers([0, 0, 0, 0]) == [])
    check("single creditor", settlement_transfers([30, -10, -15, -5]) == [(2, 0, 15), (1, 0, 10), (3, 0, 5)])
    print("  transfers: 5000 random zero-sum balances all settle in <= 3 transfers")


def test_random_games():
    rng = random.Random(99)
    games = 400
    total_events = 0
    for _ in range(games):
        cur = rng.choice(["USD", "KRW"])
        if cur == "USD":
            s = _settings(stake=rng.choice([1, 5, 10, 20]), buy_in=rng.choice([10, 30, 100]),
                          joker=rng.choice([-1, 0, 1]), penalty=rng.randint(1, 10), oecd_on=True)
        else:
            s = _settings(stake=rng.choice([1000, 5000, 10000]), buy_in=rng.choice([10000, 100000]),
                          joker=rng.choice([-1, 0, 1]), penalty=rng.choice([1000, 5000]), oecd_on=True)
        hole_count = rng.randint(1, 18)
        holes = []
        for i in range(hole_count):
            sticks = draw_sticks(rng)
            scores = [rng.randint(-2, 4) for _ in range(4)]
            completed = True
            h = _hole(scores=scores, sticks=sticks, completed=completed)
            holes.append(h)
            # Occasionally add events when OECD-qualified (mimics app chip gating)
            bal = compute_balances(_game(holes), s)
            for _ in range(rng.randint(0, 2)):
                p = rng.randint(0, 3)
                if is_oecd_qualified(bal[p], s) and rng.random() < 0.6:
                    kind = rng.choice(["OB", "BUNKER", "TRIPLE_PLUS", "THREE_PUTT", "HAZARD", "DOUBLE_PLUS", "TREE", "CART_PATH"])
                    ev = make_penalty_event(p, kind, s["penaltyAmount"], bal, s["buyIn"])
                    h["events"].append(ev)
                    total_events += 1
                    bal = compute_balances(_game(holes), s)
                    check("penalty from OECD player stays zero-sum", sum(bal) == 0)
                elif rng.random() < 0.4:
                    kind = rng.choice(["FIRST_GREEN", "NEAREST", "HOLE_IN_ONE"])
                    ev = make_bonus_event(p, kind, s["penaltyAmount"])
                    h["events"].append(ev)
                    total_events += 1
                    bal = compute_balances(_game(holes), s)
                    check("bonus stays zero-sum", sum(bal) == 0)
            # Verify payout structure per hole
            res = evaluate_hole(h, s["jokerScore"])
            check("teams 2v2 in random game", len(res["red_team"]) == 2 and len(res["green_team"]) == 2)
            if res["winner"] != 0:
                check("winner has lower total", (res["red_total"] < res["green_total"]) if res["winner"] == 1 else (res["green_total"] < res["red_total"]))

        g = _game(holes)
        bal = compute_balances(g, s)
        check("game balances zero-sum", sum(bal) == 0, str(bal))
        mults = hole_multipliers(g["holes"], s["jokerScore"])
        # Independent re-derivation of balances for the whole game
        expect = [0, 0, 0, 0]
        run = 1
        for i, h in enumerate(g["holes"]):
            check("multiplier matches independent run", mults[i] == run)
            res = evaluate_hole(h, s["jokerScore"])
            if h.get("completed"):
                if res["winner"] == 0:
                    run = min(run * 2, MAX_MULTIPLIER)
                else:
                    amt = s["stake"] * mults[i]
                    for p in res["red_team"]:
                        expect[p] += amt if res["winner"] == 1 else -amt
                    for p in res["green_team"]:
                        expect[p] += amt if res["winner"] == 2 else -amt
                    run = 1
            for ev in h["events"]:
                for p in range(4):
                    expect[p] += ev["deltas"][p]
        check("balances match independent recomputation", expect == bal, f"{expect} vs {bal}")
        tr = settlement_transfers(bal)
        _assert_transfers_settle(bal, tr)
        # OECD flags: qualified implies oecdOn and balance >= buyIn
        for p in range(4):
            q = is_oecd_qualified(bal[p], s)
            check("OECD flag matches rule", q == (s["oecdOn"] and bal[p] >= s["buyIn"]))
            if q:
                check("OECD player really recovered buy-in", bal[p] >= s["buyIn"])
    check("random games exercised events", total_events > 200, str(total_events))
    print(f"  random games: {games} full/partial 18-hole games, {total_events} penalty/bonus events, all invariants hold")


def main():
    print("골프 뽑기 (Golf Bbopgi) logic verification")
    for fn in [test_pool_and_draw, test_team_formation, test_joker_scoring, test_multiplier_carryover,
               test_full_scenario, test_split_and_penalty_rules, test_transfers_random, test_random_games]:
        print(f"- {fn.__name__}")
        fn()
    print(f"\nALL TESTS PASSED ({PASS} assertions)")


if __name__ == "__main__":
    main()
