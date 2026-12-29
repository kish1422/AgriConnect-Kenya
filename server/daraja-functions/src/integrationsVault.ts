import * as admin from "firebase-admin";

export type IntegrationId =
  | "daraja"
  | "bank_webhook"
  | "kra_etims"
  | "email_reports"
  | "sms_alerts";

const ALLOWED_INTEGRATIONS: Record<IntegrationId, readonly string[]> = {
  daraja: ["DARAJA_CONSUMER_KEY", "DARAJA_CONSUMER_SECRET", "DARAJA_PASSKEY"],
  bank_webhook: ["BANK_WEBHOOK_SECRET"],
  kra_etims: ["ETIMS_CMC_KEY"],
  email_reports: ["RESEND_API_KEY"],
  sms_alerts: ["AT_API_KEY"],
};

export interface SaveIntegrationSecretPayload {
  integrationId: IntegrationId;
  environment?: string;
  provider?: string;
  metadata?: Record<string, string | boolean>;
  secrets: Record<string, string>;
}

/**
 * Checks whether the caller is a Super Admin registered in /admins/{uid}.
 * Mirrors /firestore.rules isSuperAdmin() server-side.
 */
export async function isCallerSuperAdmin(
  db: admin.firestore.Firestore,
  uid: string
): Promise<boolean> {
  const snap = await db.collection("admins").doc(uid).get();
  return snap.exists && snap.data()?.active === true;
}

/**
 * Writes a secret value into Google Cloud Secret Manager via REST API using
 * the Cloud Function's service account credentials (ADC).
 * Never echoes or logs secret values.
 */
async function storeSecretInSecretManager(
  secretName: string,
  secretValue: string
): Promise<void> {
  const projectId = process.env.GCP_PROJECT || process.env.GCLOUD_PROJECT;
  if (!projectId) {
    throw new Error("Server GCP_PROJECT is not set; cannot access Secret Manager.");
  }
  const tokenInfo = await admin.credential.applicationDefault().getAccessToken();
  const headers = {
    Authorization: `Bearer ${tokenInfo.access_token}`,
    "Content-Type": "application/json",
  };
  const baseUrl = `https://secretmanager.googleapis.com/v1/projects/${encodeURIComponent(projectId)}`;
  const secretId = `agriconnect-${secretName.toLowerCase().replace(/[^a-z0-9_-]/g, "-")}`;

  // Ensure parent secret exists (idempotent create; ignore 409 ALREADY_EXISTS)
  const createResp = await fetch(`${baseUrl}/secrets?secretId=${encodeURIComponent(secretId)}`, {
    method: "POST",
    headers,
    body: JSON.stringify({ replication: { automatic: {} } }),
  });
  if (!createResp.ok && createResp.status !== 409) {
    throw new Error(`Secret Manager create failed with HTTP ${createResp.status}`);
  }

  // Add a new encrypted secret version
  const payloadBase64 = Buffer.from(secretValue, "utf8").toString("base64");
  const versionResp = await fetch(`${baseUrl}/secrets/${encodeURIComponent(secretId)}:addVersion`, {
    method: "POST",
    headers,
    body: JSON.stringify({ payload: { data: payloadBase64 } }),
  });
  if (!versionResp.ok) {
    throw new Error(`Secret Manager addVersion failed with HTTP ${versionResp.status}`);
  }
}

/**
 * Validates and persists secret API keys into Google Cloud Secret Manager,
 * then writes ONLY non-secret status metadata (and masked last-4 hints) to Firestore.
 */
export async function saveIntegrationSecretsToVault(
  db: admin.firestore.Firestore,
  callerUid: string,
  callerEmail: string,
  body: SaveIntegrationSecretPayload
): Promise<{
  integrationId: IntegrationId;
  storedKeys: string[];
  lastFourHints: Record<string, string>;
}> {
  const allowedKeys = ALLOWED_INTEGRATIONS[body.integrationId];
  if (!allowedKeys) {
    throw new Error("Unsupported integration ID.");
  }

  const incomingSecrets = body.secrets ?? {};
  const storedKeys: string[] = [];
  const lastFourHints: Record<string, string> = {};

  for (const key of allowedKeys) {
    const raw = incomingSecrets[key];
    if (typeof raw !== "string") continue;
    const trimmed = raw.trim();
    if (!trimmed) continue;
    if (trimmed.length < 6 || trimmed.length > 512) {
      throw new Error(`Invalid length for ${key}. Must be 6–512 characters.`);
    }
    await storeSecretInSecretManager(key, trimmed);
    storedKeys.push(key);
    lastFourHints[key] = `••••${trimmed.slice(-4)}`;
  }

  if (storedKeys.length === 0) {
    throw new Error("No valid secret values were supplied.");
  }

  // Keep only non-secret string/boolean metadata (strictly strip any key-like names)
  const safeMetadata: Record<string, string | boolean> = {};
  for (const [k, v] of Object.entries(body.metadata ?? {})) {
    const lower = k.toLowerCase();
    if (lower.includes("secret") || lower.includes("key") || lower.includes("pass")) {
      continue;
    }
    if (typeof v === "string") {
      safeMetadata[k] = v.trim().slice(0, 200);
    } else if (typeof v === "boolean") {
      safeMetadata[k] = v;
    }
  }

  const now = Date.now();
  await db
    .collection("integration_configs")
    .doc(body.integrationId)
    .set(
      {
        integrationId: body.integrationId,
        environment: body.environment === "PRODUCTION" ? "PRODUCTION" : "SANDBOX",
        provider: String(body.provider ?? "").trim().slice(0, 80),
        secretStoredInVault: true,
        storedSecretKeys: storedKeys,
        lastFourHints,
        metadata: safeMetadata,
        updatedAtMillis: now,
        updatedByUid: callerUid,
        updatedByEmail: callerEmail,
        updatedAt: admin.firestore.FieldValue.serverTimestamp(),
      },
      { merge: true }
    );

  await db.collection("admin_audit_logs").add({
    actionType: "INTEGRATION_SECRET_ROTATED",
    entityType: "INTEGRATION_CONFIG",
    entityId: body.integrationId,
    summary: `Super Admin rotated ${storedKeys.length} secret(s) for ${body.integrationId} (${storedKeys.join(", ")}) in Secret Manager.`,
    actorUid: callerUid,
    actorEmail: callerEmail,
    createdAtMillis: now,
    createdAt: admin.firestore.FieldValue.serverTimestamp(),
  });

  return { integrationId: body.integrationId, storedKeys, lastFourHints };
}
