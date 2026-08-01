/**
 * create-subscription
 *
 * Creates a Cashfree subscription for an existing user and stores a pending
 * row in public.subscriptions. Returns session fields for the Android SDK.
 *
 * Does NOT activate premium, handle webhooks, cancel, or update subscriptions.
 */

import "@supabase/functions-js/edge-runtime.d.ts";
import { createClient } from "npm:@supabase/supabase-js@2";

import { cashfreeFetch } from "../_shared/cashfree.ts";
import { handleCorsPreflight } from "../_shared/cors.ts";
import { requireEnv } from "../_shared/env.ts";
import { ERROR_CODES } from "../_shared/errors.ts";
import { errorResponse, successResponse } from "../_shared/response.ts";
import { validateIndianPhone } from "../_shared/validation.ts";

/** Only local plan currently offered; Cashfree plan comes from CASHFREE_PLAN_ID. */
const LOCAL_PLAN_TYPE = "monthly";

interface CreateSubscriptionBody {
  phone?: unknown;
}

interface CashfreeSubscriptionResponse {
  subscription_id?: string;
  cf_subscription_id?: string;
  subscription_session_id?: string;
  subscription_status?: string;
}

function createServiceClient() {
  return createClient(
    requireEnv("SUPABASE_URL"),
    requireEnv("SUPABASE_SERVICE_ROLE_KEY"),
    {
      auth: { persistSession: false, autoRefreshToken: false },
    },
  );
}

Deno.serve(async (req) => {
  const preflight = handleCorsPreflight(req);
  if (preflight) return preflight;

  if (req.method !== "POST") {
    return errorResponse(ERROR_CODES.METHOD_NOT_ALLOWED);
  }

  let body: CreateSubscriptionBody;
  try {
    body = await req.json();
  } catch {
    return errorResponse(ERROR_CODES.BAD_REQUEST, "Invalid JSON body");
  }

  const phoneResult = validateIndianPhone(body.phone);
  if (!phoneResult.valid || !phoneResult.normalized) {
    return errorResponse(ERROR_CODES.PHONE_INVALID);
  }

  try {
    const planId = requireEnv("CASHFREE_PLAN_ID");
    requireEnv("CASHFREE_CLIENT_ID");
    requireEnv("CASHFREE_CLIENT_SECRET");

    const supabase = createServiceClient();

    // Resolve the application user via the existing phone-based auth lookup.
    const { data: user, error: lookupError } = await supabase
      .from("users")
      .select("id, phone, name")
      .eq("phone", phoneResult.normalized)
      .maybeSingle();

    if (lookupError) {
      console.error("create-subscription user lookup failed", lookupError.message);
      return errorResponse(ERROR_CODES.INTERNAL_SERVER_ERROR);
    }

    if (!user) {
      return errorResponse(
        ERROR_CODES.BAD_REQUEST,
        "No user found for this phone number",
      );
    }

    // After lookup, user.id is the canonical application identity.
    const userId = user.id as number;
    const userPhone = user.phone as string;

    const { data: existing, error: existingError } = await supabase
      .from("subscriptions")
      .select("id, status, cashfree_subscription_id")
      .eq("user_id", userId)
      .in("status", ["active", "pending"])
      .order("created_at", { ascending: false })
      .limit(1)
      .maybeSingle();

    if (existingError) {
      console.error(
        "create-subscription existing subscription lookup failed",
        { userId, message: existingError.message },
      );
      return errorResponse(ERROR_CODES.INTERNAL_SERVER_ERROR);
    }

    if (existing) {
      console.info("create-subscription blocked: existing subscription", {
        userId,
        status: existing.status,
      });
      return successResponse("An active or pending subscription already exists.", {
        alreadyExists: true,
        status: existing.status,
        subscription_id: existing.cashfree_subscription_id,
      });
    }

    const subscriptionId = `apnipost_${userId}_${crypto.randomUUID()}`;
    const idempotencyKey = crypto.randomUUID();

    const customerDetails: Record<string, string> = {
      customer_phone: userPhone,
    };
    if (typeof user.name === "string" && user.name.trim().length > 0) {
      customerDetails.customer_name = user.name.trim();
    }

    console.info("create-subscription calling Cashfree", {
      userId,
      subscriptionId,
    });

    const cashfreeResponse = await cashfreeFetch<CashfreeSubscriptionResponse>(
      "/subscriptions",
      "POST",
      {
        subscription_id: subscriptionId,
        customer_details: customerDetails,
        plan_details: {
          plan_id: planId,
        },
      },
      {
        "x-request-id": idempotencyKey,
        "x-idempotency-key": idempotencyKey,
      },
    );

    const returnedSubscriptionId =
      cashfreeResponse.subscription_id ?? subscriptionId;
    const sessionId = cashfreeResponse.subscription_session_id;

    if (!sessionId) {
      console.error("create-subscription missing subscription_session_id", {
        userId,
        subscriptionId: returnedSubscriptionId,
        cfSubscriptionId: cashfreeResponse.cf_subscription_id,
        subscriptionStatus: cashfreeResponse.subscription_status,
      });
      return errorResponse(ERROR_CODES.INTERNAL_SERVER_ERROR);
    }

    const { error: insertError } = await supabase.from("subscriptions").insert({
      user_id: userId,
      phone: userPhone,
      plan_type: LOCAL_PLAN_TYPE,
      status: "pending",
      cashfree_subscription_id: returnedSubscriptionId,
    });

    if (insertError) {
      // Cashfree already created the subscription; log ids for manual reconciliation.
      console.error(
        "create-subscription insert failed after Cashfree create",
        {
          userId,
          cashfreeSubscriptionId: returnedSubscriptionId,
          cfSubscriptionId: cashfreeResponse.cf_subscription_id,
          message: insertError.message,
        },
      );
      return errorResponse(ERROR_CODES.INTERNAL_SERVER_ERROR);
    }

    console.info("create-subscription created", {
      userId,
      subscriptionId: returnedSubscriptionId,
    });

    return successResponse("Subscription created successfully.", {
      subscription_id: returnedSubscriptionId,
      subscription_session_id: sessionId,
    });
  } catch (error) {
    const detail = error instanceof Error ? error.message : String(error);
    console.error("create-subscription unexpected error", detail);
    return errorResponse(ERROR_CODES.INTERNAL_SERVER_ERROR);
  }
});
