/**
 * create-profile
 *
 * Creates a new row in public.users after OTP + Profile Setup.
 * Does NOT verify OTP, upload images, create subscriptions, or log the user in.
 */

import "@supabase/functions-js/edge-runtime.d.ts";
import { createClient } from "npm:@supabase/supabase-js@2";

import { handleCorsPreflight } from "../_shared/cors.ts";
import { requireEnv } from "../_shared/env.ts";
import { ERROR_CODES } from "../_shared/errors.ts";
import { errorResponse, successResponse } from "../_shared/response.ts";
import { validateIndianPhone } from "../_shared/validation.ts";

interface CreateProfileBody {
  phone?: unknown;
  name?: unknown;
  profile_photo?: unknown;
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

/**
 * profile_photo is optional: omit / null → null; otherwise must be a string.
 */
function validateProfilePhoto(
  input: unknown,
): { valid: true; value: string | null } | { valid: false } {
  if (input === undefined || input === null) {
    return { valid: true, value: null };
  }
  if (typeof input !== "string") {
    return { valid: false };
  }
  return { valid: true, value: input };
}

Deno.serve(async (req) => {
  const preflight = handleCorsPreflight(req);
  if (preflight) return preflight;

  if (req.method !== "POST") {
    return errorResponse(ERROR_CODES.METHOD_NOT_ALLOWED);
  }

  let body: CreateProfileBody;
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

  const photoResult = validateProfilePhoto(body.profile_photo);
  if (!photoResult.valid) {
    return errorResponse(
      ERROR_CODES.BAD_REQUEST,
      "profile_photo must be a string or null",
    );
  }
  const profilePhoto = photoResult.value;

  try {
    const supabase = createServiceClient();

    const { data: existing, error: lookupError } = await supabase
      .from("users")
      .select("id")
      .eq("phone", phone)
      .maybeSingle();

    if (lookupError) {
      console.error("create-profile lookup failed", lookupError.message);
      return errorResponse(ERROR_CODES.INTERNAL_SERVER_ERROR);
    }

    if (existing) {
      return errorResponse(
        ERROR_CODES.BAD_REQUEST,
        "A user with this phone number already exists",
      );
    }

    const { data: created, error: insertError } = await supabase
      .from("users")
      .insert({
        phone,
        name,
        profile_photo: profilePhoto,
        status: "none",
      })
      .select("id, phone, name, profile_photo, status")
      .single();

    if (insertError || !created) {
      // Unique race: another request inserted the same phone first.
      if (insertError?.code === "23505") {
        return errorResponse(
          ERROR_CODES.BAD_REQUEST,
          "A user with this phone number already exists",
        );
      }
      console.error("create-profile insert failed", insertError?.message);
      return errorResponse(ERROR_CODES.INTERNAL_SERVER_ERROR);
    }

    return successResponse("Profile created successfully.", {
      user: {
        id: created.id,
        phone: created.phone,
        name: created.name,
        profile_photo: created.profile_photo,
        status: created.status,
      },
    });
  } catch (error) {
    const detail = error instanceof Error ? error.message : String(error);
    console.error("create-profile unexpected error", detail);
    return errorResponse(ERROR_CODES.INTERNAL_SERVER_ERROR);
  }
});
