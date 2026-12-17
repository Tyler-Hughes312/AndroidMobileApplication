#!/usr/bin/env node

import {randomBytes} from "node:crypto";
import {readFile} from "node:fs/promises";
import {join, dirname} from "node:path";
import {fileURLToPath} from "node:url";

const __filename = fileURLToPath(import.meta.url);
const __dirname = dirname(__filename);
const rootDir = join(__dirname, "..", "..");

function assert(condition, message) {
  if (!condition) {
    throw new Error(message);
  }
}

async function readGoogleServicesConfig() {
  const jsonPath = join(rootDir, "app", "google-services.json");
  const raw = await readFile(jsonPath, "utf8");
  const parsed = JSON.parse(raw);
  const projectId = parsed?.project_info?.project_id;
  const apiKey = parsed?.client?.[0]?.api_key?.[0]?.current_key;

  assert(projectId, "Missing project_id in app/google-services.json");
  assert(apiKey, "Missing api_key.current_key in app/google-services.json");

  return {projectId, apiKey};
}

function extractCallableError(json) {
  const detailsCode = json?.error?.details?.[0]?.errorCode;
  const status = json?.error?.status;
  return detailsCode ?? status ?? "unknown";
}

async function callRefreshCityViewport(projectId, payload, idToken) {
  const url = `https://us-central1-${projectId}.cloudfunctions.net/refreshCityViewport`;
  const headers = {"Content-Type": "application/json"};
  if (idToken) {
    headers.Authorization = `Bearer ${idToken}`;
  }

  const response = await fetch(url, {
    method: "POST",
    headers,
    body: JSON.stringify({data: payload}),
  });

  const rawText = await response.text();
  let json = null;
  try {
    json = JSON.parse(rawText);
  } catch {
    // Keep null payload if endpoint did not return JSON.
  }

  return {ok: response.ok, status: response.status, json, rawText};
}

async function createTempUser(apiKey) {
  const email = `refresh-city-verify-${Date.now()}@example.com`;
  const password = `Verify-${randomBytes(18).toString("base64url")}`;
  const signUpUrl = `https://identitytoolkit.googleapis.com/v1/accounts:signUp?key=${apiKey}`;

  const response = await fetch(signUpUrl, {
    method: "POST",
    headers: {"Content-Type": "application/json"},
    body: JSON.stringify({email, password, returnSecureToken: true}),
  });

  const json = await response.json();
  if (!response.ok) {
    throw new Error(`Failed to create temporary auth user: ${JSON.stringify(json)}`);
  }

  assert(json.idToken, "Identity Toolkit signup response missing idToken");
  return {idToken: json.idToken, email};
}

async function deleteTempUser(apiKey, idToken) {
  const deleteUrl = `https://identitytoolkit.googleapis.com/v1/accounts:delete?key=${apiKey}`;
  await fetch(deleteUrl, {
    method: "POST",
    headers: {"Content-Type": "application/json"},
    body: JSON.stringify({idToken}),
  });
}

async function main() {
  const {projectId, apiKey} = await readGoogleServicesConfig();
  console.log(`Project: ${projectId}`);

  console.log("\n[1/3] Unauthenticated call should return UNAUTHENTICATED...");
  const unauthResp = await callRefreshCityViewport(projectId, {
    cityId: "cell_404_370_n_w",
    centerLat: 40.4168,
    centerLng: -3.7038,
    minLat: 40.39,
    maxLat: 40.44,
    minLng: -3.73,
    maxLng: -3.67,
  });
  const unauthCode = extractCallableError(unauthResp.json);
  if (unauthResp.status === 403 && unauthCode === "unknown") {
    throw new Error(
      "Function endpoint is returning Google Frontend 403 Forbidden before callable handling. " +
      "This usually means Cloud Run/Function invoker permissions are blocking public callable access."
    );
  }
  assert(
    unauthCode === "UNAUTHENTICATED" || unauthCode === "unauthenticated",
    `Expected unauthenticated error, got status=${unauthResp.status}, code=${unauthCode}, body=${JSON.stringify(unauthResp.json)}, raw=${unauthResp.rawText}`
  );
  console.log(`PASS unauthenticated: HTTP ${unauthResp.status}, code=${unauthCode}`);

  const {idToken, email} = await createTempUser(apiKey);
  console.log(`Created temp user: ${email}`);

  try {
    console.log("\n[2/3] Authenticated invalid payload should return INVALID_ARGUMENT...");
    const invalidResp = await callRefreshCityViewport(projectId, {cityId: "cell_invalid_only"}, idToken);
    const invalidCode = extractCallableError(invalidResp.json);
    assert(
      invalidCode === "INVALID_ARGUMENT" || invalidCode === "invalid-argument",
      `Expected invalid-argument error, got status=${invalidResp.status}, code=${invalidCode}, body=${JSON.stringify(invalidResp.json)}`
    );
    console.log(`PASS invalid argument: HTTP ${invalidResp.status}, code=${invalidCode}`);

    console.log("\n[3/3] Authenticated valid payload should return success shape...");
    const validResp = await callRefreshCityViewport(
      projectId,
      {
        cityId: "cell_404_37_n_w",
        centerLat: 40.4168,
        centerLng: -3.7038,
        minLat: 40.39,
        maxLat: 40.44,
        minLng: -3.73,
        maxLng: -3.67,
      },
      idToken
    );
    assert(validResp.ok, `Expected successful HTTP response, got ${validResp.status}, body=${JSON.stringify(validResp.json)}`);
    const data = validResp.json?.result;
    assert(data && typeof data === "object", `Expected callable result object, got ${JSON.stringify(validResp.json)}`);
    assert(data.cityId === "cell_404_37_n_w" || data.reason === "fresh_cache", `Unexpected response payload: ${JSON.stringify(data)}`);
    assert(typeof data.refreshed === "boolean", `Expected boolean refreshed field, got ${JSON.stringify(data)}`);
    console.log(`PASS valid payload: ${JSON.stringify(data)}`);
  } finally {
    await deleteTempUser(apiKey, idToken);
    console.log("Deleted temp user");
  }

  console.log("\nAll deployed callable checks passed.");
}

main().catch((err) => {
  console.error("Verification failed:", err.message);
  process.exit(1);
});
