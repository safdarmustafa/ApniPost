# Cashfree UPI Autopay Subscription — Full Integration Guide

> **Purpose:** This guide tells Cursor (or any AI assistant) exactly how to implement the
> Cashfree subscription system in a new Android + Supabase app.
> The reference implementation lives in the **ApniPost** project.
> Follow every section in order. Sections marked **[MANUAL]** require the developer
> to perform a task in a dashboard — Cursor cannot do them.

---

## How the system works (read this first)

```
User taps "Subscribe"
       │
       ▼
Android calls create-subscription (Supabase Edge Function)
       │   sends: phone number
       │   receives: subscription_session_id
       ▼
Android opens Cashfree SDK with session_id
       │   User sets up UPI Autopay mandate (₹3 authorization charge)
       ▼
Cashfree fires webhook → cashfree-webhook (Supabase Edge Function)
       │   event: SUBSCRIPTION_PAYMENT_SUCCESS → status = "active"
       │   event: SUBSCRIPTION_STATUS_CHANGED  → status = mapped value
       ▼
Android calls subscription-status (Supabase Edge Function)
       │   sends: phone number
       │   receives: { isPremium: true/false, status, end_date, ... }
       ▼
App unlocks premium features
```

**Key rules (never break these):**
- The **webhook is the ONLY writer** of subscription status. The app never self-activates premium.
- The **backend owns `end_date`** (paid-through date). The app never computes it.
- Cashfree `plan_id` lives in a Supabase secret — never hardcoded in the app.
- Authorization amount (₹3) also lives in a Supabase secret (`CASHFREE_AUTHORIZATION_AMOUNT`).
- When DB says `active` but user tries to re-subscribe, **always verify with Cashfree API** first — the user may have cancelled their UPI mandate in PhonePe/Paytm, which Cashfree only propagates via webhook on the next failed debit.

---

## Part 1 — Cashfree Dashboard [MANUAL]

### 1.1 Get API credentials
1. Login → merchant.cashfree.com
2. Developers → API Keys
3. Copy **Client ID** and **Client Secret** (Production)
4. Keep them safe — you will add them as Supabase secrets

### 1.2 Create a subscription plan
1. Subscriptions → Plans → Create New Plan
2. Fill in:
   - Plan Type: **Periodic**
   - Currency: **INR**
   - Recurring Amount: **499** (or your price)
   - Maximum Amount: **499** (same)
   - Charge Customer Once Every: **1 Month(s)**
   - Maximum number of debits: **0** (= unlimited)
3. Note the **Plan ID** (e.g. `emaan_premium_499`) — you will need it as a secret

### 1.3 Configure webhook
1. Subscriptions → Webhooks → Add Endpoint
2. URL: `https://<YOUR_SUPABASE_PROJECT_REF>.supabase.co/functions/v1/cashfree-webhook`
3. Select these events:
   - `SUBSCRIPTION_PAYMENT_SUCCESS`
   - `SUBSCRIPTION_STATUS_CHANGED`
4. The webhook uses **HMAC-SHA256 with your Client Secret** — no separate webhook secret needed

---

## Part 2 — Supabase Database

### 2.1 Users table
Your app must have a `public.users` table with at minimum:

```sql
CREATE TABLE public.users (
  id        BIGSERIAL PRIMARY KEY,
  phone     VARCHAR(15) NOT NULL UNIQUE,
  name      VARCHAR(100),
  created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
  updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_users_phone ON public.users (phone);
```

> If your app uses a different auth (email, Google, etc.), adapt the phone lookup in the
> edge functions to use whatever unique identifier your users table has.

### 2.2 Subscriptions table
Create this migration file: `supabase/migrations/<timestamp>_create_subscriptions.sql`

```sql
CREATE TABLE public.subscriptions (
  id                        BIGSERIAL PRIMARY KEY,
  user_id                   BIGINT NOT NULL REFERENCES public.users(id),
  phone                     VARCHAR(15),
  plan_type                 VARCHAR(50) NOT NULL DEFAULT 'monthly',
  status                    VARCHAR(20) NOT NULL DEFAULT 'pending',
  cashfree_subscription_id  TEXT,
  autopay_enabled           BOOLEAN NOT NULL DEFAULT FALSE,
  start_date                TIMESTAMP,
  end_date                  TIMESTAMP,
  next_billing_date         TEXT,
  last_payment_id           TEXT,
  created_at                TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
  updated_at                TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
  UNIQUE (user_id)
);

CREATE INDEX idx_subscriptions_user_id
  ON public.subscriptions (user_id);

CREATE INDEX idx_subscriptions_cashfree_id
  ON public.subscriptions (cashfree_subscription_id);

CREATE INDEX idx_subscriptions_status
  ON public.subscriptions (status);
```

> **IMPORTANT:** `UNIQUE (user_id)` is required. The re-subscribe fix (cancelled users)
> depends on UPDATE not INSERT when a cancelled row already exists.

Apply it: `npx supabase db push`

---

## Part 3 — Supabase Edge Functions

Create these files exactly. Copy the shared utilities from Part 3.0 first.

### 3.0 Shared utilities

#### `supabase/functions/_shared/cors.ts`
```typescript
export const corsHeaders: Record<string, string> = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers":
    "authorization, x-client-info, apikey, content-type",
  "Access-Control-Allow-Methods": "POST, GET, OPTIONS",
};

export function handleCorsPreflight(req: Request): Response | null {
  if (req.method === "OPTIONS") {
    return new Response(null, { status: 204, headers: corsHeaders });
  }
  return null;
}
```

#### `supabase/functions/_shared/env.ts`
```typescript
export function requireEnv(name: string): string {
  const value = Deno.env.get(name);
  if (!value) throw new Error(`Missing required environment variable: ${name}`);
  return value;
}
```

#### `supabase/functions/_shared/errors.ts`
```typescript
export const ERROR_CODES = {
  BAD_REQUEST: "BAD_REQUEST",
  METHOD_NOT_ALLOWED: "METHOD_NOT_ALLOWED",
  INTERNAL_SERVER_ERROR: "INTERNAL_SERVER_ERROR",
} as const;
export type ErrorCode = (typeof ERROR_CODES)[keyof typeof ERROR_CODES];

const ERROR_DEFINITIONS: Record<ErrorCode, { message: string; httpStatus: number }> = {
  BAD_REQUEST:           { message: "Bad request.",              httpStatus: 400 },
  METHOD_NOT_ALLOWED:    { message: "Method not allowed.",       httpStatus: 405 },
  INTERNAL_SERVER_ERROR: { message: "Internal server error.",    httpStatus: 500 },
};

export { ERROR_DEFINITIONS };
```

#### `supabase/functions/_shared/response.ts`
```typescript
import { corsHeaders } from "./cors.ts";
import { ERROR_DEFINITIONS, type ErrorCode } from "./errors.ts";

const jsonHeaders = { ...corsHeaders, "Content-Type": "application/json" };

export function successResponse(
  message: string,
  data: Record<string, unknown> = {},
  httpStatus = 200,
): Response {
  return new Response(
    JSON.stringify({ success: true, message, data }),
    { status: httpStatus, headers: jsonHeaders },
  );
}

export function errorResponse(code: ErrorCode, details = ""): Response {
  const def = ERROR_DEFINITIONS[code];
  return new Response(
    JSON.stringify({ success: false, message: def.message, error: { code, details } }),
    { status: def.httpStatus, headers: jsonHeaders },
  );
}
```

#### `supabase/functions/_shared/cashfree.ts`
```typescript
import { requireEnv } from "./env.ts";

const CASHFREE_API_VERSION = "2026-01-01";
const BASE_URLS = {
  TEST:       "https://sandbox.cashfree.com/pg",
  PRODUCTION: "https://api.cashfree.com/pg",
};

function getCashfreeEnv(): "TEST" | "PRODUCTION" {
  const v = requireEnv("CASHFREE_ENV").trim().toUpperCase();
  if (v !== "TEST" && v !== "PRODUCTION") throw new Error(`Invalid CASHFREE_ENV: ${v}`);
  return v;
}

function getCashfreeHeaders(): Record<string, string> {
  return {
    Accept: "application/json",
    "Content-Type": "application/json",
    "x-api-version": CASHFREE_API_VERSION,
    "x-client-id": requireEnv("CASHFREE_CLIENT_ID"),
    "x-client-secret": requireEnv("CASHFREE_CLIENT_SECRET"),
  };
}

export async function cashfreeFetch<T = unknown>(
  endpoint: string,
  method: string,
  body?: Record<string, unknown>,
  headers?: Record<string, string>,
): Promise<T> {
  const baseUrl = BASE_URLS[getCashfreeEnv()];
  const url = endpoint.startsWith("http")
    ? endpoint
    : `${baseUrl}${endpoint.startsWith("/") ? endpoint : `/${endpoint}`}`;

  const response = await fetch(url, {
    method,
    headers: { ...getCashfreeHeaders(), ...headers },
    body: body === undefined ? undefined : JSON.stringify(body),
  });

  const text = await response.text();
  let payload: unknown = null;
  if (text) { try { payload = JSON.parse(text); } catch { payload = text; } }
  if (!response.ok) throw new Error(`Cashfree HTTP ${response.status}: ${JSON.stringify(payload)}`);
  return payload as T;
}

export type CancelResult = { success: boolean; skipped?: boolean; detail?: string };

export async function cancelCashfreeSubscription(subscriptionId: string): Promise<CancelResult> {
  const id = subscriptionId.trim();
  if (!id) return { success: false, skipped: true, detail: "empty id" };
  try {
    const key = crypto.randomUUID();
    await cashfreeFetch(`/subscriptions/${encodeURIComponent(id)}/manage`, "POST",
      { subscription_id: id, action: "CANCEL" },
      { "x-request-id": key, "x-idempotency-key": key },
    );
    return { success: true };
  } catch (e) {
    return { success: false, detail: e instanceof Error ? e.message : String(e) };
  }
}
```

---

### 3.1 `create-subscription`

Full file: `supabase/functions/create-subscription/index.ts`

**Copy the full file from ApniPost** at:
`supabase/functions/create-subscription/index.ts`

> This function handles 5 cases:
> - **active, Cashfree also active** → returns `alreadyExists: true`
> - **active, but Cashfree returns `CUSTOMER_CANCELLED`** → syncs DB to `cancelled`, then falls
>   through to recovery (Option A fix — user cancelled UPI mandate in PhonePe/Paytm, webhook
>   hasn't fired yet because Cashfree only fires on the next failed debit)
> - **active, Cashfree API unreachable** → returns `alreadyExists: true` (safe default — never
>   break a genuinely active subscription on a network error)
> - **pending** → cancels old Cashfree sub, creates new one, updates same DB row
> - **cancelled** → same as pending (re-subscribe fix — this is critical)
> - **new user** → inserts a fresh row

**What to adapt for your app:**
- Change `LOCAL_PLAN_TYPE` constant (line ~29) to match your plan name (e.g. `"monthly"`)
- Change `return_url` (line ~175) to your app's deep link scheme (e.g. `emaan://subscription/success`)
- Change `customer_email` format (line ~150) to match your app (e.g. `${phone}@emaan.app`)
- Change subscription_id prefix (line ~144) from `apnipost_` to your app prefix (e.g. `emaan_`)

---

### 3.2 `cashfree-webhook`

Full file: `supabase/functions/cashfree-webhook/index.ts`

**Copy the full file from ApniPost** at:
`supabase/functions/cashfree-webhook/index.ts`

> Nothing app-specific in this file. Copy as-is.
> It handles:
> - `SUBSCRIPTION_PAYMENT_SUCCESS` → sets status=active, updates end_date, next_billing_date
> - `SUBSCRIPTION_STATUS_CHANGED` → maps Cashfree status to local status
> - Verifies HMAC-SHA256 signature using `CASHFREE_CLIENT_SECRET`

**`computeEndDateFromPlanType` function** — adapt if your plan types differ:
```typescript
function computeEndDateFromPlanType(planType: unknown, from: Date = new Date()): string | null {
  const normalized = typeof planType === "string" ? planType.trim().toLowerCase() : "";
  let days: number | null = null;
  if (normalized === "monthly") days = 30;
  // Add more plan types here if needed: if (normalized === "yearly") days = 365;
  if (days === null) return null;
  return new Date(from.getTime() + days * 24 * 60 * 60 * 1000).toISOString();
}
```

---

### 3.3 `subscription-status`

Full file: `supabase/functions/subscription-status/index.ts`

**Copy the full file from ApniPost** at:
`supabase/functions/subscription-status/index.ts`

> Nothing app-specific. Copy as-is.
> Premium logic: `active` = premium. `cancelled` + `now < end_date` = still premium (grace period).

---

### 3.4 `cancel-subscription`

Full file: `supabase/functions/cancel-subscription/index.ts`

**Copy the full file from ApniPost** at:
`supabase/functions/cancel-subscription/index.ts`

> Nothing app-specific. Copy as-is.
> Does NOT write to DB — the webhook handles status update after Cashfree confirms cancel.

---

### 3.5 Deploy all functions [MANUAL]

```bash
npx supabase functions deploy create-subscription
npx supabase functions deploy cashfree-webhook
npx supabase functions deploy subscription-status
npx supabase functions deploy cancel-subscription
```

---

## Part 4 — Supabase Secrets [MANUAL]

Go to: supabase.com → your project → Settings → Edge Functions → Secrets

Add these secrets:

| Secret Name                   | Value                        | Where to get it               |
|-------------------------------|------------------------------|-------------------------------|
| `CASHFREE_CLIENT_ID`          | From Cashfree dashboard      | Developers → API Keys         |
| `CASHFREE_CLIENT_SECRET`      | From Cashfree dashboard      | Developers → API Keys         |
| `CASHFREE_PLAN_ID`            | Your plan ID (e.g. `emaan_premium_499`) | Cashfree → Plans |
| `CASHFREE_AUTHORIZATION_AMOUNT` | `3`                        | Fixed — ₹3 mandate auth       |
| `CASHFREE_ENV`                | `PRODUCTION` (or `TEST`)     | Your choice                   |

---

## Part 5 — Android App Integration

### 5.1 Add Cashfree Subscription SDK

In `app/build.gradle.kts`:
```kotlin
dependencies {
    // Cashfree Subscription SDK
    implementation("com.cashfree.pg:api-subscription:1.0.+")
}
```

Also add the Cashfree maven repository in `settings.gradle.kts`:
```kotlin
dependenciesResolutionManagement {
    repositories {
        maven { url = uri("https://jitpack.io") }
    }
}
```

### 5.2 Data layer — `SubscriptionRepository`

Create `SubscriptionRepository.kt` with these methods. Each calls the matching Supabase Edge Function:

```kotlin
// 1. Create subscription → returns session_id for Cashfree SDK
suspend fun createSubscription(phone: String): Result<CreateSubscriptionResponse>

// 2. Check status → returns isPremium, status, end_date
suspend fun getSubscriptionStatus(phone: String): Result<SubscriptionStatusResponse>

// 3. Cancel subscription
suspend fun cancelSubscription(phone: String): Result<Unit>
```

**Network call pattern** (use your existing HTTP client, e.g. Ktor or Retrofit):
```
POST https://<PROJECT_REF>.supabase.co/functions/v1/create-subscription
Headers: Authorization: Bearer <SUPABASE_ANON_KEY>
Body:    { "phone": "9876543210" }

Response:
{
  "success": true,
  "data": {
    "subscription_session_id": "sess_xxx",
    "subscription_id": "emaan_123_uuid"
  }
}
```

**Add retry logic** (3 attempts, 1s/2s delay) around each network call. See ApniPost's
`PostsRepository.retrying()` helper as reference.

### 5.3 Launch Cashfree SDK

After getting `subscription_session_id` from the edge function:

```kotlin
import com.cashfree.pg.api.CFPaymentGatewayService
import com.cashfree.pg.core.api.subscription.CFSubscription
import com.cashfree.pg.core.api.subscription.CFSubscriptionSession

val session = CFSubscriptionSession.CFSubscriptionSessionBuilder()
    .setSubscriptionSessionId(subscriptionSessionId)
    .build()

val cfSubscription = CFSubscription.CFSubscriptionBuilder()
    .setSubscriptionSession(session)
    .build()

CFPaymentGatewayService.getInstance().doSubscriptionPayment(activity, cfSubscription)
```

Implement the callback interface:
```kotlin
CFPaymentGatewayService.getInstance().setCheckoutCallback(object : CFCheckoutResponseCallback {
    override fun onPaymentVerify(orderId: String) {
        // Poll subscription-status to confirm activation
        viewModel.refreshSubscriptionStatus()
    }
    override fun onPaymentFailure(cfErrorResponse: CFErrorResponse, orderId: String) {
        // Show error message
    }
})
```

> The SDK callback fires when the user completes or cancels the mandate flow.
> Do NOT trust this callback to activate premium — always verify via `subscription-status`.
> The webhook may take 2–10 seconds after the callback to fire.

### 5.4 SubscriptionViewModel

Key responsibilities:
1. Call `createSubscription` → launch Cashfree SDK with session_id
2. After SDK callback → poll `subscription-status` with 2–3 retries (3s apart) waiting for webhook
3. Store `isPremium` in a StateFlow that the rest of the app observes
4. Call `cancelSubscription` on user request → then refresh status

**Premium check pattern:**
```kotlin
// Called at app startup and after every subscription action
fun refreshSubscriptionStatus() {
    viewModelScope.launch {
        val result = repository.getSubscriptionStatus(phone)
        result.onSuccess { response ->
            _isPremium.value = response.isPremium
        }
    }
}
```

### 5.5 Subscription screen UI

Minimum required states:
- Loading (spinner while creating subscription)
- Error with retry button ("Subscription start nahi ho saki. Phir try karein.")
- Already active (show plan details, next billing date, cancel button)
- Not subscribed (show price, CTA button)

---

## Part 6 — Verification checklist

After implementation, verify these flows manually:

| Flow | Expected |
|------|----------|
| New user subscribes | Mandate set up, webhook fires, `isPremium = true` |
| User cancels autopay via app | Status changes to `cancelled`, premium active until `end_date` |
| User cancels UPI mandate directly in PhonePe/Paytm | DB still `active` until next billing attempt fails; webhook then fires and updates DB |
| Cancelled user re-subscribes | New mandate created (no error) |
| User cancelled UPI mandate, tries to re-subscribe immediately (before next billing) | Option A: Cashfree API check detects cancellation, DB synced to `cancelled`, new mandate created |
| User with genuinely active sub taps subscribe again | `alreadyExists: true` returned, no duplicate Cashfree sub |
| Cashfree API unreachable during re-subscribe check | Treats as active (safe default), returns `alreadyExists: true` |
| Webhook fires with unknown subscription_id | Returns 200 with `processed: false` (Cashfree won't retry) |

---

## Part 7 — Common mistakes to avoid

| Mistake | Why it breaks |
|---------|---------------|
| Hardcoding `plan_id` in app | Can't change price without app update |
| App self-activating premium after SDK callback | Bypassable — webhook must be sole activator |
| Inserting new row for cancelled users | Hits unique constraint on `user_id` → error |
| Not verifying webhook signature | Anyone can fake payment events |
| Storing `end_date` in app | App clock can be manipulated; backend must own it |
| Using `is_premium` column in DB | Stale on cancel; use `computeIsPremium(status, end_date)` at read-time |
| Blocking re-subscribe when DB says `active` without checking Cashfree | User may have cancelled UPI mandate directly in PhonePe/Paytm — Cashfree only fires the status-change webhook on the next failed debit, so DB lags. Always call `GET /subscriptions/{id}` before returning `alreadyExists` |

---

## Part 8 — Reference files in ApniPost (copy from here)

| File | Purpose |
|------|---------|
| `supabase/functions/create-subscription/index.ts` | Subscription creation + re-subscribe fix + Option A UPI mandate cancellation check |
| `supabase/functions/cashfree-webhook/index.ts` | Webhook processor + signature verification |
| `supabase/functions/subscription-status/index.ts` | Premium status checker |
| `supabase/functions/cancel-subscription/index.ts` | Cancel via Cashfree API |
| `supabase/functions/_shared/cashfree.ts` | Cashfree HTTP client + cancel helper |
| `supabase/functions/_shared/cors.ts` | CORS headers |
| `supabase/functions/_shared/env.ts` | `requireEnv()` helper |
| `supabase/functions/_shared/errors.ts` | Error codes |
| `supabase/functions/_shared/response.ts` | `successResponse` / `errorResponse` |
| `app/.../SubscriptionRepository.kt` | Android data layer |
| `app/.../SubscriptionViewModel.kt` | Android presentation layer |
| `app/.../SubscriptionScreen.kt` | Android UI |
