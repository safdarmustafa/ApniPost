#!/usr/bin/env python3
"""
One-off backfill: give every active/cancelled subscription the correct end_date
from Cashfree payment history, so the end_date-based Premium rule
(supabase/functions/_shared/premium.ts) can be deployed safely.

  Paid ₹249 (CHARGE success)  → end_date = next billing + 6h (never shortened)
  Only ₹3 (AUTH)              → end_date = first ₹249 charge time + 6h (trial)
  Cashfree data missing        → row is NOT touched

Default is a DRY RUN (writes a plan CSV, changes nothing). Use --apply to write.
--apply refuses to run if any paying user would lose Premium.

Credentials file (never printed), default ~/Desktop/apnipost-keys.txt or
$APNIPOST_KEYS_FILE:
  SUPABASE_URL, SUPABASE_SERVICE_ROLE_KEY, CASHFREE_CLIENT_ID, CASHFREE_CLIENT_SECRET
"""

import argparse
import csv
import json
import os
import sys
import time
import urllib.error
import urllib.parse
import urllib.request
from collections import Counter
from datetime import datetime, timedelta, timezone

KEYS_FILE = os.path.expanduser(os.environ.get("APNIPOST_KEYS_FILE", "~/Desktop/apnipost-keys.txt"))
OUT_DIR = os.path.expanduser("~/Downloads/payment_cashfree")
CASHFREE_BASE = "https://api.cashfree.com/pg"
CASHFREE_API_VERSION = "2026-01-01"
GRACE = timedelta(hours=6)  # same as PREMIUM_GRACE_MS in _shared/premium.ts
FALLBACK_TRIAL = timedelta(hours=24)  # same as FALLBACK_TRIAL_MS
MONTHLY_CHARGE_AMOUNT = 249
IST = timezone(timedelta(hours=5, minutes=30))
NOW = datetime.now(timezone.utc)

TERMINAL_CF = {"CANCELLED", "CUSTOMER_CANCELLED", "EXPIRED", "CARD_EXPIRED", "LINK_EXPIRED", "COMPLETED"}


def load_keys():
    if not os.path.exists(KEYS_FILE):
        sys.exit(f"Missing {KEYS_FILE}")
    env = {}
    with open(KEYS_FILE) as fh:
        for line in fh:
            line = line.strip()
            if line and not line.startswith("#") and "=" in line:
                k, v = line.split("=", 1)
                env[k.strip()] = v.strip().strip('"').strip("'")
    needed = ["SUPABASE_URL", "SUPABASE_SERVICE_ROLE_KEY", "CASHFREE_CLIENT_ID", "CASHFREE_CLIENT_SECRET"]
    missing = [k for k in needed if not env.get(k)]
    if missing:
        sys.exit(f"{KEYS_FILE} is missing: {', '.join(missing)}")
    return env


def http(method, url, headers, body=None, retries=4):
    data = json.dumps(body).encode() if body is not None else None
    for attempt in range(retries):
        req = urllib.request.Request(url, headers=headers, method=method, data=data)
        try:
            with urllib.request.urlopen(req, timeout=30) as resp:
                raw = resp.read().decode()
                return resp.status, (json.loads(raw) if raw else None)
        except urllib.error.HTTPError as e:
            raw = e.read().decode(errors="replace")
            if e.code in (429, 500, 502, 503, 504) and attempt < retries - 1:
                time.sleep(1.5 * (attempt + 1))
                continue
            try:
                return e.code, json.loads(raw)
            except ValueError:
                return e.code, raw
        except (urllib.error.URLError, TimeoutError) as e:
            if attempt < retries - 1:
                time.sleep(1.5 * (attempt + 1))
                continue
            return 0, str(e)
    return 0, "retries exhausted"


def sb_headers(env, write=False):
    key = env["SUPABASE_SERVICE_ROLE_KEY"]
    h = {"apikey": key, "Authorization": f"Bearer {key}", "Accept": "application/json"}
    if write:
        h["Content-Type"] = "application/json"
        h["Prefer"] = "return=representation"
    return h


def fetch_rows(env):
    base = env["SUPABASE_URL"].rstrip("/")
    select = "id,user_id,phone,cashfree_subscription_id,status,end_date,next_billing_date,created_at"
    rows, offset, page = [], 0, 1000
    while True:
        q = urllib.parse.urlencode({
            "select": select, "status": "in.(active,cancelled)", "order": "id.asc",
            "limit": page, "offset": offset,
        })
        status, data = http("GET", f"{base}/rest/v1/subscriptions?{q}", sb_headers(env))
        if status != 200 or not isinstance(data, list):
            sys.exit(f"Supabase read failed (HTTP {status}): {str(data)[:300]}")
        rows.extend(data)
        if len(data) < page:
            return rows
        offset += page


def parse_dt(value, naive_tz=IST):
    if not value or not isinstance(value, str):
        return None
    v = value.strip().replace("Z", "+00:00")
    if " " in v and "T" not in v:
        v = v.replace(" ", "T", 1)
    try:
        dt = datetime.fromisoformat(v)
    except ValueError:
        try:
            dt = datetime.strptime(value.strip()[:10], "%Y-%m-%d")
        except ValueError:
            return None
    if dt.tzinfo is None:
        # Cashfree naive dates are IST; DB naive timestamps are UTC.
        dt = dt.replace(tzinfo=naive_tz)
    return dt.astimezone(timezone.utc)


def charge_day_end_with_grace(charge_time):
    """Same as chargeDayEndWithGrace in _shared/premium.ts."""
    ist = charge_time.astimezone(IST)
    day_end = ist.replace(hour=23, minute=59, second=59, microsecond=999000)
    return day_end.astimezone(timezone.utc) + GRACE


MIN_NEXT_CYCLE = timedelta(days=7)


def add_one_calendar_month(dt):
    month = dt.month % 12 + 1
    year = dt.year + (1 if dt.month == 12 else 0)
    leap = year % 4 == 0 and (year % 100 != 0 or year % 400 == 0)
    last = [31, 29 if leap else 28, 31, 30, 31, 30, 31, 31, 30, 31, 30, 31][month - 1]
    return dt.replace(year=year, month=month, day=min(dt.day, last))


def as_list(data):
    if isinstance(data, list):
        return data
    if isinstance(data, dict):
        for k in ("payments", "data", "items"):
            if isinstance(data.get(k), list):
                return data[k]
    return []


def amount_of(p):
    try:
        return float(p.get("payment_amount"))
    except (TypeError, ValueError):
        return None


def kind_of(p):
    t = str(p.get("payment_type") or "").upper()
    if t in ("AUTH", "CHARGE"):
        return t
    amt = amount_of(p)
    if amt is None:
        return None
    return "CHARGE" if amt >= MONTHLY_CHARGE_AMOUNT else "AUTH"


def is_premium(status, end):
    return status in ("active", "cancelled") and end is not None and NOW < end


def plan_row(row, cf_headers):
    sub_id = (row.get("cashfree_subscription_id") or "").strip()
    db_end = parse_dt(row.get("end_date"), timezone.utc)
    plan = {
        "db_id": row["id"], "user_id": row.get("user_id"), "phone": row.get("phone"),
        "cashfree_subscription_id": sub_id, "db_status": row.get("status"),
        "db_end_date": row.get("end_date") or "", "cf_status": "", "category": "",
        "charge_success": 0, "new_status": "", "new_end_date": "",
        "premium_before": is_premium(row.get("status"), db_end), "premium_after": "",
        "action": "skip", "note": "",
    }
    if not sub_id:
        plan.update(category="UNCLEAR", note="no cashfree_subscription_id")
        return plan

    enc = urllib.parse.quote(sub_id, safe="")
    s_status, sub = http("GET", f"{CASHFREE_BASE}/subscriptions/{enc}", cf_headers)
    p_status, pdata = http("GET", f"{CASHFREE_BASE}/subscriptions/{enc}/payments", cf_headers)
    if s_status != 200 or p_status != 200 or not isinstance(sub, dict):
        plan.update(category="UNCLEAR", note=f"cashfree HTTP {s_status}/{p_status}")
        return plan

    cf_status = str(sub.get("subscription_status") or "").upper()
    cf_next = parse_dt(sub.get("next_schedule_date"))
    plan["cf_status"] = cf_status

    last_charge, first_charge_schedule, auth_at = None, None, None
    for p in as_list(pdata):
        kind = kind_of(p)
        st = str(p.get("payment_status") or "").upper()
        when = parse_dt(p.get("payment_initiated_date")) or parse_dt(p.get("payment_schedule_date"))
        if kind == "CHARGE":
            sched = parse_dt(p.get("payment_schedule_date")) or when
            if sched and (first_charge_schedule is None or sched < first_charge_schedule):
                first_charge_schedule = sched
            if st == "SUCCESS":
                plan["charge_success"] += 1
                if when and (last_charge is None or when > last_charge):
                    last_charge = when
        elif kind == "AUTH" and st == "SUCCESS":
            if when and (auth_at is None or when < auth_at):
                auth_at = when

    if plan["charge_success"] > 0:
        if cf_next and last_charge and cf_next - last_charge >= MIN_NEXT_CYCLE:
            paid_end = charge_day_end_with_grace(cf_next)
        elif last_charge:
            paid_end = charge_day_end_with_grace(add_one_calendar_month(last_charge))
        elif cf_next:
            paid_end = charge_day_end_with_grace(cf_next)
        else:
            plan.update(category="UNCLEAR", note="charge success without dates")
            return plan
        # Paying users: never shorten what they already have.
        new_end = max(paid_end, db_end) if db_end else paid_end
        plan["category"] = "PAID_CURRENT" if new_end > NOW else "PAID_LAPSED"
    elif auth_at or row.get("status") == "active":
        first_charge = first_charge_schedule or cf_next
        if first_charge:
            new_end = charge_day_end_with_grace(first_charge)
        elif auth_at:
            new_end = auth_at + FALLBACK_TRIAL + GRACE
        else:
            plan.update(category="UNCLEAR", note="no auth/charge dates")
            return plan
        plan["category"] = "TRIAL_ACTIVE" if new_end > NOW else "ONLY_AUTH"
    else:
        plan.update(category="UNCLEAR", note="no successful payments")
        return plan

    new_status = row.get("status")
    if cf_status in TERMINAL_CF:
        # Paying users keep Premium to end_date: 'cancelled' (not 'expired').
        new_status = "cancelled" if plan["category"] == "PAID_CURRENT" or cf_status in (
            "CANCELLED", "CUSTOMER_CANCELLED") else "expired"

    plan["new_status"] = new_status
    plan["new_end_date"] = new_end.isoformat()
    plan["premium_after"] = is_premium(new_status, new_end)
    changed = new_status != row.get("status") or db_end is None or abs((new_end - db_end).total_seconds()) > 1
    plan["action"] = "update" if changed else "no_change"
    return plan


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--apply", action="store_true", help="write changes (default: dry run)")
    args = ap.parse_args()

    env = load_keys()
    cf_headers = {
        "Accept": "application/json", "x-api-version": CASHFREE_API_VERSION,
        "x-client-id": env["CASHFREE_CLIENT_ID"], "x-client-secret": env["CASHFREE_CLIENT_SECRET"],
    }
    rows = fetch_rows(env)
    print(f"{'APPLY' if args.apply else 'DRY RUN'} — rows (active+cancelled): {len(rows)}")

    plans = []
    for i, row in enumerate(rows, 1):
        plans.append(plan_row(row, cf_headers))
        if i % 50 == 0 or i == len(rows):
            print(f"  planned {i}/{len(rows)}")
        time.sleep(0.15)

    os.makedirs(OUT_DIR, exist_ok=True)
    stamp = NOW.strftime("%Y%m%d_%H%M%S")
    plan_path = os.path.join(OUT_DIR, f"backfill_plan_{stamp}.csv")
    with open(plan_path, "w", newline="") as fh:
        w = csv.DictWriter(fh, fieldnames=list(plans[0].keys()))
        w.writeheader()
        w.writerows(plans)

    cats = Counter(p["category"] for p in plans)
    print("\nPLAN")
    for c in ("PAID_CURRENT", "PAID_LAPSED", "TRIAL_ACTIVE", "ONLY_AUTH", "UNCLEAR"):
        print(f"  {c:13s} {cats.get(c, 0)}")
    print("  actions:", dict(Counter(p["action"] for p in plans)))
    print("  Premium (new end_date rule) before → after:",
          sum(1 for p in plans if p["premium_before"]), "→",
          sum(1 for p in plans if p["premium_after"] is True))

    # Safety gate: no paying user may end up without Premium.
    unsafe = [p for p in plans if p["category"] == "PAID_CURRENT" and p["premium_after"] is not True]
    if unsafe:
        print(f"\nSTOP: {len(unsafe)} paying users would lose Premium — see plan CSV. Nothing written.")
        sys.exit(2)
    print(f"  safety: all {cats.get('PAID_CURRENT', 0)} PAID_CURRENT users stay Premium ✔")
    print(f"\nPlan CSV: {plan_path}")

    if not args.apply:
        print("Dry run only — nothing was written. Re-run with --apply after review.")
        return

    base = env["SUPABASE_URL"].rstrip("/")
    written, failed = 0, []
    for p in plans:
        if p["action"] != "update":
            continue
        body = {"end_date": p["new_end_date"], "status": p["new_status"], "updated_at": NOW.isoformat()}
        if p["new_status"] in ("cancelled", "expired"):
            body["autopay_enabled"] = False
        url = f"{base}/rest/v1/subscriptions?id=eq.{p['db_id']}"
        status, data = http("PATCH", url, sb_headers(env, write=True), body)
        if status in (200, 204) and isinstance(data, list) and len(data) == 1:
            written += 1
        else:
            failed.append((p["db_id"], status, str(data)[:150]))
    print(f"\nAPPLIED: {written} rows updated, {len(failed)} failed")
    for f in failed[:20]:
        print("  failed:", f)

    # Verify every paying user is Premium after the write.
    paid_ids = [p["db_id"] for p in plans if p["category"] == "PAID_CURRENT"]
    lost = []
    for i in range(0, len(paid_ids), 100):
        chunk = ",".join(str(x) for x in paid_ids[i:i + 100])
        q = urllib.parse.urlencode({"select": "id,status,end_date", "id": f"in.({chunk})"})
        status, data = http("GET", f"{base}/rest/v1/subscriptions?{q}", sb_headers(env))
        for r in data if isinstance(data, list) else []:
            if not is_premium(r.get("status"), parse_dt(r.get("end_date"), timezone.utc)):
                lost.append(r["id"])
    print(f"VERIFY: {len(paid_ids) - len(lost)}/{len(paid_ids)} paying users Premium after write"
          + ("" if not lost else f" — CHECK: {lost}"))


if __name__ == "__main__":
    main()
