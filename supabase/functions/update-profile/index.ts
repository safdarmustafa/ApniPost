/**
 * update-profile
 *
 * Updates public.users.name and/or users.profile_photo for an existing phone.
 * Does NOT upload images, decode Base64, or talk to Cloudflare R2.
 * Does NOT change status or subscriptions.
 * Does NOT verify OTP.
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
  /** Optional public profile photo URL (already uploaded). */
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
 * Optional profile_photo URL. Must be a non-empty public profile media URL, e.g.
 * https://media.apnipost.com/profile/{id}.jpg
 */
function validateProfilePhotoUrl(
  input: unknown,
): { valid: true; value: string | null } | { valid: false; details: string } {
  if (input === undefined || input === null) {
    return { valid: true, value: null };
  }
  if (typeof input !== "string" || input.trim() === "") {
    return { valid: false, details: "profile_photo must be a non-empty string URL" };
  }
  // Ignore cache-busting query params if present.
  const url = input.trim().split("?")[0];
  const publicBase = requireEnv("R2_PUBLIC_BASE_URL").replace(/\/+$/, "");
  const allowed =
    url.startsWith(`${publicBase}/profile/`) ||
    url.startsWith("https://media.apnipost.com/profile/");
  if (!allowed) {
    return {
      valid: false,
      details: "profile_photo must be a media.apnipost.com profile URL",
    };
  }
  return { valid: true, value: url };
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

  const photoResult = validateProfilePhotoUrl(body.profile_photo);
  if (!photoResult.valid) {
    return errorResponse(ERROR_CODES.BAD_REQUEST, photoResult.details);
  }
  const profilePhoto = photoResult.value;

  let name: string | undefined;
  if (body.name !== undefined && body.name !== null) {
    const nameResult = validateName(body.name);
    if (!nameResult.valid) {
      return errorResponse(
        ERROR_CODES.BAD_REQUEST,
        "Name is required and must be 1–100 characters after trimming",
      );
    }
    name = nameResult.value;
  } else if (!profilePhoto) {
    return errorResponse(
      ERROR_CODES.BAD_REQUEST,
      "Name is required and must be 1–100 characters after trimming",
    );
  }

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

    const updates: Record<string, unknown> = {};
    if (name !== undefined) {
      updates.name = name;
    }
    if (profilePhoto) {
      updates.profile_photo = profilePhoto;
    }

    if (Object.keys(updates).length === 0) {
      return errorResponse(ERROR_CODES.BAD_REQUEST, "No profile fields to update");
    }

    const { data: updated, error: updateError } = await supabase
      .from("users")
      .update(updates)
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
