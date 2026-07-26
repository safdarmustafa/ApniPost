/**
 * complete-login
 *
 * Looks up a verified phone in public.users.
 * Does NOT create users, verify OTP, issue JWTs, or create subscriptions.
 */

import "@supabase/functions-js/edge-runtime.d.ts";
import { createClient } from "npm:@supabase/supabase-js@2";

import { handleCorsPreflight } from "../_shared/cors.ts";
import { requireEnv } from "../_shared/env.ts";
import { ERROR_CODES } from "../_shared/errors.ts";
import { errorResponse, successResponse } from "../_shared/response.ts";
import { validateIndianPhone } from "../_shared/validation.ts";

interface CompleteLoginBody {
  phone?: unknown;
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

  let body: CompleteLoginBody;
  try {
    body = await req.json();
  } catch {
    return errorResponse(ERROR_CODES.BAD_REQUEST, "Invalid JSON body");
  }

  const phoneResult = validateIndianPhone(body.phone);
  if (!phoneResult.valid || !phoneResult.normalized) {
    return errorResponse(ERROR_CODES.PHONE_INVALID);
  }
  const phone = phoneResult.normalized;

  try {
    const supabase = createServiceClient();

    const { data: user, error: lookupError } = await supabase
      .from("users")
      .select("id, phone, name, profile_photo, status")
      .eq("phone", phone)
      .maybeSingle();

    if (lookupError) {
      console.error("complete-login lookup failed", lookupError.message);
      return errorResponse(ERROR_CODES.INTERNAL_SERVER_ERROR);
    }

    if (!user) {
      return successResponse("Profile setup required.", {
        isNewUser: true,
      });
    }

    return successResponse("Login completed.", {
      isNewUser: false,
      user: {
        id: user.id,
        phone: user.phone,
        name: user.name,
        profile_photo: user.profile_photo,
        status: user.status,
      },
    });
  } catch (error) {
    const detail = error instanceof Error ? error.message : String(error);
    console.error("complete-login unexpected error", detail);
    return errorResponse(ERROR_CODES.INTERNAL_SERVER_ERROR);
  }
});
