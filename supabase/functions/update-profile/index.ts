/**
 * update-profile
 *
 * Updates public.users.name for an existing phone.
 * Does NOT change profile_photo, status, or subscriptions.
 * Does NOT upload images or verify OTP.
 */

import "@supabase/functions-js/edge-runtime.d.ts";
import { createClient } from "npm:@supabase/supabase-js@2";

import { handleCorsPreflight } from "../_shared/cors.ts";
import { requireEnv } from "../_shared/env.ts";
import { ERROR_CODES } from "../_shared/errors.ts";
import { errorResponse, successResponse } from "../_shared/response.ts";
import { validateIndianPhone } from "../_shared/validation.ts";

interface UpdateProfileBody {
  phone?: unknown;
  name?: unknown;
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

/** Validates and trims name: required, 1–100 chars after trim. */
function validateName(input: unknown): { valid: true; value: string } | { valid: false } {
  if (typeof input !== "string") {
    return { valid: false };
  }
  const trimmed = input.trim();
  if (trimmed.length < 1 || trimmed.length > 100) {
    return { valid: false };
  }
  return { valid: true, value: trimmed };
}

Deno.serve(async (req) => {
  const preflight = handleCorsPreflight(req);
  if (preflight) return preflight;

  if (req.method !== "POST") {
    return errorResponse(ERROR_CODES.METHOD_NOT_ALLOWED);
  }

  let body: UpdateProfileBody;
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

  const nameResult = validateName(body.name);
  if (!nameResult.valid) {
    return errorResponse(
      ERROR_CODES.BAD_REQUEST,
      "Name is required and must be 1–100 characters after trimming",
    );
  }
  const name = nameResult.value;

  try {
    const supabase = createServiceClient();

    const { data: existing, error: lookupError } = await supabase
      .from("users")
      .select("id")
      .eq("phone", phone)
      .maybeSingle();

    if (lookupError) {
      console.error("update-profile lookup failed", lookupError.message);
      return errorResponse(ERROR_CODES.INTERNAL_SERVER_ERROR);
    }

    if (!existing) {
      return errorResponse(
        ERROR_CODES.BAD_REQUEST,
        "No user found for this phone number",
      );
    }

    const { data: updated, error: updateError } = await supabase
      .from("users")
      .update({ name })
      .eq("phone", phone)
      .select("id, phone, name, profile_photo, status")
      .single();

    if (updateError || !updated) {
      console.error("update-profile update failed", updateError?.message);
      return errorResponse(ERROR_CODES.INTERNAL_SERVER_ERROR);
    }

    return successResponse("Profile updated successfully.", {
      user: {
        id: updated.id,
        phone: updated.phone,
        name: updated.name,
        profile_photo: updated.profile_photo,
        status: updated.status,
      },
    });
  } catch (error) {
    const detail = error instanceof Error ? error.message : String(error);
    console.error("update-profile unexpected error", detail);
    return errorResponse(ERROR_CODES.INTERNAL_SERVER_ERROR);
  }
});
