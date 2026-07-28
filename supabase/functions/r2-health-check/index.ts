/**
 * r2-health-check (TEMPORARY)
 *
 * Verifies Cloudflare R2 PutObject + HeadObject with existing R2 secrets.
 * Not production code. Does not touch users / profile_photo / update-profile.
 */

import "@supabase/functions-js/edge-runtime.d.ts";
import {
  HeadObjectCommand,
  PutObjectCommand,
  S3Client,
} from "npm:@aws-sdk/client-s3";

const OBJECT_KEY = "test/hello.txt";
const BODY_TEXT = "Hello ApniPost";
const CONTENT_TYPE = "text/plain";
const PUBLIC_URL = "https://media.apnipost.com/test/hello.txt";

function requireEnv(name: string): string {
  const value = Deno.env.get(name);
  if (!value) {
    throw new Error(`Missing required environment variable: ${name}`);
  }
  return value;
}

function jsonResponse(payload: Record<string, unknown>, status = 200): Response {
  return new Response(JSON.stringify(payload), {
    status,
    headers: {
      "Content-Type": "application/json",
      "Access-Control-Allow-Origin": "*",
      "Access-Control-Allow-Headers":
        "authorization, x-client-info, apikey, content-type",
    },
  });
}

Deno.serve(async (req) => {
  if (req.method === "OPTIONS") {
    return jsonResponse({});
  }

  const bucket = Deno.env.get("R2_BUCKET_NAME") ?? "";

  try {
    const accountId = requireEnv("R2_ACCOUNT_ID");
    const bucketName = requireEnv("R2_BUCKET_NAME");
    const accessKeyId = requireEnv("R2_ACCESS_KEY_ID");
    const secretAccessKey = requireEnv("R2_SECRET_ACCESS_KEY");

    const client = new S3Client({
      region: "auto",
      endpoint: `https://${accountId}.r2.cloudflarestorage.com`,
      forcePathStyle: true,
      credentials: {
        accessKeyId,
        secretAccessKey,
      },
    });

    const putResult = await client.send(
      new PutObjectCommand({
        Bucket: bucketName,
        Key: OBJECT_KEY,
        Body: BODY_TEXT,
        ContentType: CONTENT_TYPE,
      }),
    );

    const headResult = await client.send(
      new HeadObjectCommand({
        Bucket: bucketName,
        Key: OBJECT_KEY,
      }),
    );

    return jsonResponse({
      success: true,
      bucket: bucketName,
      key: OBJECT_KEY,
      etag: headResult.ETag ?? putResult.ETag ?? null,
      contentLength: headResult.ContentLength ?? null,
      sdkResponse: JSON.stringify({
        put: putResult.$metadata,
        head: headResult.$metadata,
      }),
      publicUrl: PUBLIC_URL,
    });
  } catch (error) {
    const err = error as {
      name?: string;
      message?: string;
      $metadata?: { httpStatusCode?: number };
      Code?: string;
    };

    return jsonResponse(
      {
        success: false,
        errorName: err?.name ?? "Error",
        errorMessage: err?.message ?? String(error),
        httpStatus: err?.$metadata?.httpStatusCode ?? null,
        bucket,
        key: OBJECT_KEY,
        errorDetails: JSON.stringify(error, Object.getOwnPropertyNames(error as object)),
      },
      500,
    );
  }
});
