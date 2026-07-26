/**
 * Reusable Fast2SMS client for ApniPost Edge Functions.
 *
 * Responsibility: communicate with Fast2SMS only.
 * Does NOT generate, hash, or verify OTPs.
 * Does NOT validate phone numbers or build HTTP responses.
 */

import { getFast2SmsConfig } from "./env.ts";

const FAST2SMS_ENDPOINT = "https://www.fast2sms.com/dev/bulkV2";

export interface SmsDeliveryResult {
  delivered: boolean;
  /** Fast2SMS request id when delivery was accepted. */
  requestId?: string;
  /** Provider/network error detail for server-side logging only. */
  errorDetail?: string;
}

interface Fast2SmsApiResponse {
  return: boolean;
  request_id?: string;
  message?: string[] | string;
}

/**
 * Delivers an already-generated OTP to a 10-digit Indian mobile number
 * via Fast2SMS. Callers own OTP creation and persistence.
 */
export async function sendOtpSms(
  phone: string,
  otp: string,
): Promise<SmsDeliveryResult> {
  const config = getFast2SmsConfig();

  const body = new URLSearchParams({
    message: `Your OTP for ApniPost is ${otp}`,
    numbers: phone,
    sender_id: config.senderId,
    pe_id: config.entityId,
    template_id: config.templateId,
    route: "q",
    language: "english",
  });

  try {
    const response = await fetch(FAST2SMS_ENDPOINT, {
      method: "POST",
      headers: {
        authorization: config.apiKey,
        "Content-Type": "application/x-www-form-urlencoded",
      },
      body,
    });

    if (!response.ok) {
      const errorText = await response.text();
      return {
        delivered: false,
        errorDetail: `Fast2SMS HTTP ${response.status}: ${errorText}`,
      };
    }

    const payload = (await response.json()) as Fast2SmsApiResponse;
    if (!payload.return) {
      const detail = Array.isArray(payload.message)
        ? payload.message.join("; ")
        : payload.message ?? "Unknown Fast2SMS failure";
      return { delivered: false, errorDetail: detail };
    }

    return { delivered: true, requestId: payload.request_id };
  } catch (error) {
    const detail = error instanceof Error ? error.message : String(error);
    return { delivered: false, errorDetail: detail };
  }
}
