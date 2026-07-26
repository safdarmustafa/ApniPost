/**
 * verify-otp
 *
 * Verifies a hashed OTP challenge. On success returns verified=true
 * and atomically consumes the challenge. No sessions, profiles, or JWTs.
 */

import "@supabase/functions-js/edge-runtime.d.ts";
import { createClient } from "npm:@supabase/supabase-js@2";

import { MAX_OTP_ATTEMPTS } from "../_shared/constants.ts";
import { handleCorsPreflight } from "../_shared/cors.ts";
import { ERROR_CODES } from "../_shared/errors.ts";
import { createOtpHash } from "../_shared/hash.ts";
import { errorResponse, successResponse } from "../_shared/response.ts";
import {
  validateIndianPhone,
  validateOtpFormat,
} from "../_shared/validation.ts";

interface VerifyOtpBody {
  phone?: unknown;
  otp?: unknown;
}

function createServiceClient() {
  const supabaseUrl = Deno.env.get("SUPABASE_URL");
  const serviceRoleKey = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY");

  if (!supabaseUrl || !serviceRoleKey) {
    throw new Error("Missing SUPABASE_URL or SUPABASE_SERVICE_ROLE_KEY");
  }

  return createClient(supabaseUrl, serviceRoleKey, {
    auth: { persistSession: false, autoRefreshToken: false },
  });
}

Deno.serve(async (req) => {
  const preflight = handleCorsPreflight(req);
  if (preflight) return preflight;

  if (req.method !== "POST") {
    return errorResponse(ERROR_CODES.METHOD_NOT_ALLOWED);
  }

  let body: VerifyOtpBody;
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

  const otpResult = validateOtpFormat(body.otp);
  if (!otpResult.valid || !otpResult.normalized) {
    return errorResponse(ERROR_CODES.OTP_INVALID);
  }
  const otp = otpResult.normalized;

  try {
    const supabase = createServiceClient();

    const { data: challenge, error: fetchError } = await supabase
      .from("otp_challenges")
      .select("id, otp_hash, expires_at, attempts")
      .eq("phone_number", phone)
      .maybeSingle();

    if (fetchError) {
      console.error("verify-otp fetch failed", fetchError.message);
      return errorResponse(ERROR_CODES.INTERNAL_SERVER_ERROR);
    }

    if (!challenge) {
      return errorResponse(ERROR_CODES.OTP_EXPIRED);
    }

    if (Date.parse(challenge.expires_at) <= Date.now()) {
      await supabase.from("otp_challenges").delete().eq("id", challenge.id);
      return errorResponse(ERROR_CODES.OTP_EXPIRED);
    }

    // Enforce attempt ceiling before comparing hashes.
    if ((challenge.attempts ?? 0) >= MAX_OTP_ATTEMPTS) {
      await supabase.from("otp_challenges").delete().eq("id", challenge.id);
      return errorResponse(ERROR_CODES.TOO_MANY_REQUESTS);
    }

    const candidateHash = await createOtpHash(phone, otp);

    if (candidateHash !== challenge.otp_hash) {
      const nextAttempts = (challenge.attempts ?? 0) + 1;

      if (nextAttempts >= MAX_OTP_ATTEMPTS) {
        await supabase.from("otp_challenges").delete().eq("id", challenge.id);
        return errorResponse(ERROR_CODES.TOO_MANY_REQUESTS);
      }

      const { error: updateError } = await supabase
        .from("otp_challenges")
        .update({ attempts: nextAttempts })
        .eq("id", challenge.id);

      if (updateError) {
        console.error("verify-otp attempts update failed", updateError.message);
      }

      return errorResponse(ERROR_CODES.OTP_INVALID);
    }

    // Atomic consume: delete only if id + hash still match.
    // Exactly one row must be returned — otherwise another request already won.
    const { data: consumed, error: consumeError } = await supabase
      .from("otp_challenges")
      .delete()
      .eq("id", challenge.id)
      .eq("otp_hash", candidateHash)
      .select("id");

    if (consumeError) {
      console.error("verify-otp consume failed", consumeError.message);
      return errorResponse(ERROR_CODES.INTERNAL_SERVER_ERROR);
    }

    if (!consumed || consumed.length !== 1) {
      return errorResponse(ERROR_CODES.OTP_ALREADY_USED);
    }

    return successResponse("OTP verified successfully", { verified: true });
  } catch (error) {
    const detail = error instanceof Error ? error.message : String(error);
    console.error("verify-otp unexpected error", detail);
    return errorResponse(ERROR_CODES.INTERNAL_SERVER_ERROR);
  }
});
