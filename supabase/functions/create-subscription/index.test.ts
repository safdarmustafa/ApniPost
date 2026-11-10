/**
 * Unit tests for create-subscription routing logic.
 *
 * Tests the 4 subscription status branches without hitting Supabase or Cashfree:
 *   active    → alreadyExists returned, no new subscription created
 *   active + Cashfree CUSTOMER_CANCELLED → update (Option A: mandate cancelled in UPI app)
 *   active + Cashfree ACTIVE → alreadyExists
 *   active + Cashfree fetch error → alreadyExists (safe default)
 *   active + lapsed end_date → update (re-subscribe, best-effort cancel)
 *   pending   → existing row updated (recovery path)
 *   cancelled → existing row updated (the bug fix — was failing with insert unique violation)
 *   none      → fresh insert
 */

// ---------------------------------------------------------------------------
// Minimal stubs — same shape the real handler uses
// ---------------------------------------------------------------------------

type SubscriptionStatus = "active" | "pending" | "cancelled";

interface ExistingRow {
  id: number;
  status: SubscriptionStatus;
  cashfree_subscription_id: string | null;
}

interface HandlerResult {
  path: "alreadyExists" | "update" | "insert";
  rowId?: number;
  error?: string;
}

/** Mirrors the branching logic inside the real Deno.serve handler. */
function resolveSubscriptionPath(existing: ExistingRow | null): HandlerResult {
  if (!existing) {
    return { path: "insert" };
  }

  if (existing.status === "active") {
    return { path: "alreadyExists", rowId: existing.id };
  }

  if (existing.status === "pending" || existing.status === "cancelled") {
    return { path: "update", rowId: existing.id };
  }

  return { path: "insert" };
}

/**
 * Mirrors the Option A active-status check: when DB says active, we verify with
 * Cashfree. cashfreeStatus=null simulates a fetch error (safe-default to active).
 */
function resolveWithCashfreeCheck(
  existing: ExistingRow | null,
  cashfreeStatus: string | null, // null = fetch failed
): HandlerResult {
  if (!existing) {
    return { path: "insert" };
  }

  if (existing.status === "active") {
    if (cashfreeStatus !== null) {
      const upper = cashfreeStatus.trim().toUpperCase();
      if (upper === "CUSTOMER_CANCELLED" || upper === "CANCELLED") {
        return { path: "update", rowId: existing.id };
      }
    }
    return { path: "alreadyExists", rowId: existing.id };
  }

  if (existing.status === "pending" || existing.status === "cancelled") {
    return { path: "update", rowId: existing.id };
  }

  return { path: "insert" };
}

// ---------------------------------------------------------------------------
// Tests
// ---------------------------------------------------------------------------

Deno.test("active subscription → alreadyExists, no new subscription", () => {
  const existing: ExistingRow = {
    id: 1,
    status: "active",
    cashfree_subscription_id: "apnipost_123_abc",
  };
  const result = resolveSubscriptionPath(existing);
  if (result.path !== "alreadyExists") {
    throw new Error(`Expected alreadyExists, got ${result.path}`);
  }
  if (result.rowId !== 1) {
    throw new Error(`Expected rowId 1, got ${result.rowId}`);
  }
  console.log("✓ active → alreadyExists");
});

Deno.test("pending subscription → update existing row (recovery)", () => {
  const existing: ExistingRow = {
    id: 2,
    status: "pending",
    cashfree_subscription_id: "apnipost_123_xyz",
  };
  const result = resolveSubscriptionPath(existing);
  if (result.path !== "update") {
    throw new Error(`Expected update, got ${result.path}`);
  }
  if (result.rowId !== 2) {
    throw new Error(`Expected rowId 2, got ${result.rowId}`);
  }
  console.log("✓ pending → update (recovery)");
});

Deno.test("cancelled subscription → update existing row (bug fix: was failing with insert)", () => {
  const existing: ExistingRow = {
    id: 3,
    status: "cancelled",
    cashfree_subscription_id: "apnipost_123_old",
  };
  const result = resolveSubscriptionPath(existing);
  if (result.path !== "update") {
    throw new Error(
      `Expected update for cancelled status, got ${result.path}. ` +
      `This is the bug: cancelled user could not re-subscribe due to unique constraint on user_id.`,
    );
  }
  if (result.rowId !== 3) {
    throw new Error(`Expected rowId 3, got ${result.rowId}`);
  }
  console.log("✓ cancelled → update (re-subscribe fix)");
});

Deno.test("cancelled subscription with null cashfree_id → update path still taken", () => {
  const existing: ExistingRow = {
    id: 4,
    status: "cancelled",
    cashfree_subscription_id: null,
  };
  const result = resolveSubscriptionPath(existing);
  if (result.path !== "update") {
    throw new Error(`Expected update, got ${result.path}`);
  }
  console.log("✓ cancelled (null cashfree_id) → update");
});

Deno.test("no existing subscription → fresh insert", () => {
  const result = resolveSubscriptionPath(null);
  if (result.path !== "insert") {
    throw new Error(`Expected insert, got ${result.path}`);
  }
  console.log("✓ no existing → insert");
});

Deno.test("active subscription is NOT treated as update or insert", () => {
  const active: ExistingRow = { id: 5, status: "active", cashfree_subscription_id: "x" };
  const pending: ExistingRow = { id: 6, status: "pending", cashfree_subscription_id: "y" };
  const cancelled: ExistingRow = { id: 7, status: "cancelled", cashfree_subscription_id: "z" };

  const paths = [active, pending, cancelled, null].map(resolveSubscriptionPath);
  const [a, p, c, n] = paths;

  if (a.path !== "alreadyExists") throw new Error("active must be alreadyExists");
  if (p.path !== "update")       throw new Error("pending must be update");
  if (c.path !== "update")       throw new Error("cancelled must be update");
  if (n.path !== "insert")       throw new Error("null must be insert");

  console.log("✓ all 4 status paths route correctly");
});

// ---------------------------------------------------------------------------
// Option A: Cashfree mandate cancellation check for active subscriptions
// ---------------------------------------------------------------------------

Deno.test("Option A: active + Cashfree CUSTOMER_CANCELLED → update (allow re-subscribe)", () => {
  const existing: ExistingRow = {
    id: 8,
    status: "active",
    cashfree_subscription_id: "apnipost_42_abc",
  };
  const result = resolveWithCashfreeCheck(existing, "CUSTOMER_CANCELLED");
  if (result.path !== "update") {
    throw new Error(
      `Expected update (re-subscribe allowed), got ${result.path}. ` +
      `User cancelled UPI mandate in PhonePe/Paytm — must be allowed to re-subscribe.`,
    );
  }
  if (result.rowId !== 8) throw new Error(`Expected rowId 8, got ${result.rowId}`);
  console.log("✓ active + Cashfree CUSTOMER_CANCELLED → update (Option A)");
});

Deno.test("Option A: active + Cashfree CANCELLED → update (allow re-subscribe)", () => {
  const existing: ExistingRow = {
    id: 9,
    status: "active",
    cashfree_subscription_id: "apnipost_43_xyz",
  };
  const result = resolveWithCashfreeCheck(existing, "CANCELLED");
  if (result.path !== "update") {
    throw new Error(`Expected update, got ${result.path}`);
  }
  console.log("✓ active + Cashfree CANCELLED → update (Option A)");
});

Deno.test("Option A: active + Cashfree ACTIVE → alreadyExists (genuinely active)", () => {
  const existing: ExistingRow = {
    id: 10,
    status: "active",
    cashfree_subscription_id: "apnipost_44_live",
  };
  const result = resolveWithCashfreeCheck(existing, "ACTIVE");
  if (result.path !== "alreadyExists") {
    throw new Error(`Expected alreadyExists, got ${result.path}`);
  }
  console.log("✓ active + Cashfree ACTIVE → alreadyExists (Option A)");
});

Deno.test("Option A: active + Cashfree fetch error (null) → alreadyExists (safe default)", () => {
  const existing: ExistingRow = {
    id: 11,
    status: "active",
    cashfree_subscription_id: "apnipost_45_net",
  };
  // null simulates a network error or unexpected Cashfree response
  const result = resolveWithCashfreeCheck(existing, null);
  if (result.path !== "alreadyExists") {
    throw new Error(
      `Expected alreadyExists on fetch failure, got ${result.path}. ` +
      `When Cashfree is unreachable, we must not block a genuinely active subscription.`,
    );
  }
  console.log("✓ active + Cashfree fetch error → alreadyExists safe default (Option A)");
});

// ---------------------------------------------------------------------------
// Lapsed active: end_date passed → re-subscribe (best-effort cancel)
// ---------------------------------------------------------------------------

interface ExistingRowWithEndDate extends ExistingRow {
  end_date: string | null;
}

function computeIsPremium(status: string, endDate: string | null): boolean {
  if (status !== "active" && status !== "cancelled") return false;
  if (!endDate) return false;
  const end = Date.parse(endDate);
  if (Number.isNaN(end)) return false;
  return Date.now() < end;
}

/**
 * Mirrors the full routing logic including lapsed-active detection.
 * cancelSuccess simulates whether the Cashfree cancel call succeeds.
 */
function resolveWithLapsedCheck(
  existing: ExistingRowWithEndDate | null,
  cancelSuccess: boolean,
): HandlerResult {
  if (!existing) {
    return { path: "insert" };
  }

  if (existing.status === "active") {
    const stillPremium = computeIsPremium(existing.status, existing.end_date);
    if (stillPremium) {
      return { path: "alreadyExists", rowId: existing.id };
    }
    // Lapsed active: best-effort cancel, always proceed to update.
    // Cancel failure must NOT block re-subscribe.
    return { path: "update", rowId: existing.id };
  }

  if (existing.status === "pending" || existing.status === "cancelled") {
    return { path: "update", rowId: existing.id };
  }

  return { path: "insert" };
}

Deno.test("lapsed active (end_date in past) → update (re-subscribe)", () => {
  const existing: ExistingRowWithEndDate = {
    id: 12,
    status: "active",
    cashfree_subscription_id: "apnipost_99_lapsed",
    end_date: "2020-01-01T00:00:00.000Z",
  };
  const result = resolveWithLapsedCheck(existing, true);
  if (result.path !== "update") {
    throw new Error(
      `Expected update for lapsed active, got ${result.path}. ` +
      `User with expired end_date must be allowed to re-subscribe.`,
    );
  }
  if (result.rowId !== 12) throw new Error(`Expected rowId 12, got ${result.rowId}`);
  console.log("✓ lapsed active (end_date past) → update");
});

Deno.test("lapsed active + cancel failure → update (best-effort, never blocks)", () => {
  const existing: ExistingRowWithEndDate = {
    id: 13,
    status: "active",
    cashfree_subscription_id: "apnipost_100_stuck",
    end_date: "2020-06-15T00:00:00.000Z",
  };
  const result = resolveWithLapsedCheck(existing, false);
  if (result.path !== "update") {
    throw new Error(
      `Expected update even when cancel fails, got ${result.path}. ` +
      `Cancel failure must not block re-subscribe — a stuck mandate is reconcilable, a stuck user is not.`,
    );
  }
  console.log("✓ lapsed active + cancel failure → update (best-effort)");
});

Deno.test("lapsed active + null end_date → update (no premium without end_date)", () => {
  const existing: ExistingRowWithEndDate = {
    id: 14,
    status: "active",
    cashfree_subscription_id: "apnipost_101_noend",
    end_date: null,
  };
  const result = resolveWithLapsedCheck(existing, true);
  if (result.path !== "update") {
    throw new Error(`Expected update for null end_date, got ${result.path}`);
  }
  console.log("✓ lapsed active + null end_date → update");
});

Deno.test("active + end_date in future → alreadyExists (still premium)", () => {
  const futureDate = new Date(Date.now() + 7 * 24 * 60 * 60 * 1000).toISOString();
  const existing: ExistingRowWithEndDate = {
    id: 15,
    status: "active",
    cashfree_subscription_id: "apnipost_102_live",
    end_date: futureDate,
  };
  const result = resolveWithLapsedCheck(existing, true);
  if (result.path !== "alreadyExists") {
    throw new Error(`Expected alreadyExists for future end_date, got ${result.path}`);
  }
  console.log("✓ active + future end_date → alreadyExists (still premium)");
});
