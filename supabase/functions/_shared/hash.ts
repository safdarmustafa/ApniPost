/**
 * SHA-256 hashing utilities for ApniPost Edge Functions.
 * All OTP hashing must go through this module — nowhere else.
 */

/** Returns the lowercase hex SHA-256 digest of [value]. */
export async function sha256Hex(value: string): Promise<string> {
  const data = new TextEncoder().encode(value);
  const digest = await crypto.subtle.digest("SHA-256", data);
  return Array.from(new Uint8Array(digest))
    .map((byte) => byte.toString(16).padStart(2, "0"))
    .join("");
}

/**
 * Builds a deterministic hash for an OTP bound to a phone number.
 * Binding phone + OTP prevents cross-number reuse of the same digest.
 */
export async function createOtpHash(
  phone: string,
  otp: string,
): Promise<string> {
  return sha256Hex(`${phone}:${otp}`);
}
