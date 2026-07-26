/**
 * send-otp
 *
 * Creates a hashed OTP challenge and delivers the OTP via Fast2SMS.
 * Never returns, logs, or stores the plain OTP.
 * At most one challenge row exists per phone (UNIQUE + UPSERT).
 */

import "@supabase/functions-js/edge-runtime.d.ts";
import { createClient } from "npm:@supabase/supabase-js@2";

import {
  OTP_EXPIRY_SECONDS,
  OTP_LENGTH,
  RESEND_DELAY_SECONDS,
} from "../_shared/constants.ts";
import { handleCorsPreflight } from "../_shared/cors.ts";
import { ERROR_CODES } from "../_shared/errors.ts";
import { sendOtpSms } from "../_shared/fast2sms.ts";
import { createOtpHash } from "../_shared/hash.ts";
import { errorResponse, successResponse } from "../_shared/response.ts";
import { validateIndianPhone } from "../_shared/validation.ts";

interface SendOtpBody {
  phone?: unknown;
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

/** Cryptographically random numeric OTP of [OTP_LENGTH] digits. */
function generateOtp(length: number): string {
  const digits = new Uint32Array(length);
  crypto.getRandomValues(digits);
  let otp = "";
  for (let i = 0; i < length; i++) {
    otp += (digits[i] % 10).toString();
  }
  return otp;
}

Deno.serve(async (req) => {
  const preflight = handleCorsPreflight(req);
  if (preflight) return preflight;

  if (req.method !== "POST") {
    return errorResponse(ERROR_CODES.METHOD_NOT_ALLOWED);
  }

  let body: SendOtpBody;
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

    // Enforce resend delay using the single challenge row for this phone.
    const { data: recent, error: recentError } = await supabase
      .from("otp_challenges")
      .select("id, created_at")
      .eq("phone_number", phone)
      .maybeSingle();

    if (recentError) {
      console.error("send-otp recent lookup failed", recentError.message);
      return errorResponse(ERROR_CODES.INTERNAL_SERVER_ERROR);
    }

    if (recent?.created_at) {
      const createdAtMs = Date.parse(recent.created_at);
      const elapsedSeconds = (Date.now() - createdAtMs) / 1000;
      if (elapsedSeconds < RESEND_DELAY_SECONDS) {
        return errorResponse(ERROR_CODES.TOO_MANY_REQUESTS);
      }
    }

    const otp = generateOtp(OTP_LENGTH);
    const otpHash = await createOtpHash(phone, otp);
    const nowIso = new Date().toISOString();
    const expiresAt = new Date(
      Date.now() + OTP_EXPIRY_SECONDS * 1000,
    ).toISOString();

    // Atomic UPSERT: INSERT ... ON CONFLICT (phone_number) DO UPDATE
    const { data: upserted, error: upsertError } = await supabase
      .from("otp_challenges")
      .upsert(
        {
          phone_number: phone,
          otp_hash: otpHash,
          expires_at: expiresAt,
          attempts: 0,
          // Reset issue time so RESEND_DELAY_SECONDS stays correct after upsert.
          created_at: nowIso,
          updated_at: nowIso,
        },
        { onConflict: "phone_number" },
      )
      .select("id")
      .single();

    if (upsertError || !upserted) {
      console.error("send-otp upsert failed", upsertError?.message);
      return errorResponse(ERROR_CODES.INTERNAL_SERVER_ERROR);
    }

    const smsResult = await sendOtpSms(phone, otp);
    if (!smsResult.delivered) {
      // Roll back so a failed SMS cannot be verified.
      await supabase.from("otp_challenges").delete().eq("id", upserted.id);
      console.error("send-otp SMS delivery failed", smsResult.errorDetail);
      return errorResponse(ERROR_CODES.SMS_DELIVERY_FAILED);
    }

    return successResponse("OTP sent successfully", {});
  } catch (error) {
    const detail = error instanceof Error ? error.message : String(error);
    console.error("send-otp unexpected error", detail);
    return errorResponse(ERROR_CODES.INTERNAL_SERVER_ERROR);
  }
});
