package com.example.data.firestore

import com.example.data.FirestoreCollections
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.URI
import java.net.URL

class PlatformConfigRepository(private val db: FirebaseFirestore) {

    fun observePlatformConfig(): Flow<PlatformConfigDoc> = callbackFlow {
        val listener = db.collection(FirestoreCollections.PLATFORM_CONFIG)
            .document(GLOBAL_DOC_ID)
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    trySend(PlatformConfigDoc())
                    return@addSnapshotListener
                }
                val doc = snap?.toObject(PlatformConfigDoc::class.java) ?: PlatformConfigDoc()
                trySend(doc)
            }
        awaitClose { listener.remove() }
    }

    fun observeIntegrationConfigs(): Flow<Map<String, IntegrationConfigDoc>> = callbackFlow {
        val listener = db.collection(FirestoreCollections.INTEGRATION_CONFIGS)
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    trySend(emptyMap())
                    return@addSnapshotListener
                }
                val map = snap?.documents?.mapNotNull { doc ->
                    doc.toObject(IntegrationConfigDoc::class.java)?.copy(integrationId = doc.id)
                }?.associateBy { it.integrationId } ?: emptyMap()
                trySend(map)
            }
        awaitClose { listener.remove() }
    }

    suspend fun setLiveMode(enabled: Boolean): Result<Unit> = runCatching {
        val user = Firebase.auth.currentUser ?: error("Please sign in as Super Admin.")
        val now = System.currentTimeMillis()
        val payload = mapOf(
            "liveModeEnabled" to enabled,
            "updatedAtMillis" to now,
            "updatedByUid" to user.uid,
            "updatedByEmail" to user.email.orEmpty(),
            "updatedAt" to FieldValue.serverTimestamp(),
        )
        db.collection(FirestoreCollections.PLATFORM_CONFIG)
            .document(GLOBAL_DOC_ID)
            .set(payload, com.google.firebase.firestore.SetOptions.merge())
            .await()

        db.collection(FirestoreCollections.ADMIN_AUDIT_LOGS).add(
            mapOf(
                "actionType" to "PLATFORM_MODE_CHANGED",
                "entityType" to "PLATFORM_CONFIG",
                "entityId" to GLOBAL_DOC_ID,
                "summary" to if (enabled) {
                    "Super Admin switched platform to LIVE MODE (all DEMO items & notices hidden)."
                } else {
                    "Super Admin switched platform back to DEMO MODE (sample listings visible)."
                },
                "actorUid" to user.uid,
                "actorEmail" to user.email.orEmpty(),
                "createdAtMillis" to now,
                "createdAt" to FieldValue.serverTimestamp(),
            )
        ).await()
    }

    suspend fun setSmsNotificationsEnabled(enabled: Boolean): Result<Unit> = runCatching {
        val user = Firebase.auth.currentUser ?: error("Please sign in as Super Admin.")
        val now = System.currentTimeMillis()
        db.collection(FirestoreCollections.PLATFORM_CONFIG)
            .document(GLOBAL_DOC_ID)
            .set(
                mapOf(
                    "smsNotificationsEnabled" to enabled,
                    "updatedAtMillis" to now,
                    "updatedByUid" to user.uid,
                    "updatedByEmail" to user.email.orEmpty(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
                com.google.firebase.firestore.SetOptions.merge(),
            )
            .await()

        db.collection(FirestoreCollections.ADMIN_AUDIT_LOGS).add(
            mapOf(
                "actionType" to "SMS_TOGGLE_CHANGED",
                "targetId" to GLOBAL_DOC_ID,
                "summary" to if (enabled) {
                    "Super Admin ENABLED SMS order notifications for farmers."
                } else {
                    "Super Admin DISABLED SMS order notifications (email-only active)."
                },
                "actorUid" to user.uid,
                "actorEmail" to user.email.orEmpty(),
                "createdAtMillis" to now,
                "createdAt" to FieldValue.serverTimestamp(),
            )
        ).await()
    }

    suspend fun saveVaultEndpointUrl(urlInput: String): Result<String> = runCatching {
        val user = Firebase.auth.currentUser ?: error("Please sign in as Super Admin.")
        val trimmed = urlInput.trim()
        if (trimmed.isNotEmpty()) {
            validateHttpsEndpoint(trimmed)
        }
        val now = System.currentTimeMillis()
        db.collection(FirestoreCollections.PLATFORM_CONFIG)
            .document(GLOBAL_DOC_ID)
            .set(
                mapOf(
                    "vaultEndpointUrl" to trimmed,
                    "updatedAtMillis" to now,
                    "updatedByUid" to user.uid,
                    "updatedByEmail" to user.email.orEmpty(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
                com.google.firebase.firestore.SetOptions.merge(),
            )
            .await()
        trimmed
    }

    /**
     * Saves non-secret metadata to Firestore (integration_configs) and, if secret API keys
     * were entered AND a valid HTTPS backend vault Cloud Function URL is configured, sends
     * the secrets ONLY over HTTPS directly to the backend Secret Manager endpoint.
     *
     * Plaintext API keys are NEVER written to Firestore or stored on the phone.
     */
    suspend fun saveIntegrationConfigAndPushSecrets(
        vaultEndpointUrl: String,
        integration: BackendIntegration,
        environment: String,
        provider: String,
        enabled: Boolean,
        metadata: Map<String, String>,
        secrets: Map<String, String>,
    ): Result<VaultSaveResult> = runCatching {
        val user = Firebase.auth.currentUser ?: error("Please sign in as Super Admin.")
        val safeEnv = if (environment == "PRODUCTION") "PRODUCTION" else "SANDBOX"
        val cleanMeta = metadata
            .filterKeys { k ->
                val l = k.lowercase()
                !l.contains("secret") && !l.contains("key") && !l.contains("pass")
            }
            .mapValues { it.value.trim().take(200) }

        val now = System.currentTimeMillis()
        db.collection(FirestoreCollections.INTEGRATION_CONFIGS)
            .document(integration.id)
            .set(
                mapOf(
                    "integrationId" to integration.id,
                    "environment" to safeEnv,
                    "provider" to provider.trim().take(80),
                    "enabled" to enabled,
                    "metadata" to cleanMeta,
                    "updatedAtMillis" to now,
                    "updatedByUid" to user.uid,
                    "updatedByEmail" to user.email.orEmpty(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
                com.google.firebase.firestore.SetOptions.merge(),
            )
            .await()

        val nonEmptySecrets = secrets
            .mapValues { it.value.trim() }
            .filterValues { it.isNotEmpty() }

        if (nonEmptySecrets.isEmpty()) {
            return@runCatching VaultSaveResult.MetadataOnlyVaultNotConnected(
                "Saved non-secret settings for ${integration.title}. No new secret key was entered."
            )
        }

        val cleanVaultUrl = vaultEndpointUrl.trim()
        if (cleanVaultUrl.isEmpty()) {
            return@runCatching VaultSaveResult.MetadataOnlyVaultNotConnected(
                "Non-secret settings saved. Secret key was NOT stored on the phone for security. Deploy the saveIntegrationSecret Cloud Function and paste its HTTPS URL above to push secrets straight into Google Cloud Secret Manager (or set ${integration.envVarSummary} on the server)."
            )
        }

        validateHttpsEndpoint(cleanVaultUrl)
        val idToken = user.getIdToken(false).await().token
            ?: error("Could not verify Super Admin session token.")

        val storedKeys = postSecretsToVault(
            endpointUrl = cleanVaultUrl,
            idToken = idToken,
            integrationId = integration.id,
            environment = safeEnv,
            provider = provider.trim(),
            metadata = cleanMeta,
            secrets = nonEmptySecrets,
        )
        VaultSaveResult.SecretsStoredOnServer(storedKeys)
    }

    private suspend fun postSecretsToVault(
        endpointUrl: String,
        idToken: String,
        integrationId: String,
        environment: String,
        provider: String,
        metadata: Map<String, String>,
        secrets: Map<String, String>,
    ): List<String> = withContext(Dispatchers.IO) {
        val conn = (URL(endpointUrl).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 12_000
            readTimeout = 20_000
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            setRequestProperty("Authorization", "Bearer $idToken")
        }
        try {
            val json = JSONObject().apply {
                put("integrationId", integrationId)
                put("environment", environment)
                put("provider", provider)
                put("metadata", JSONObject(metadata))
                put("secrets", JSONObject(secrets))
            }
            conn.outputStream.use { out ->
                out.write(json.toString().toByteArray(Charsets.UTF_8))
            }
            val code = conn.responseCode
            val body = (if (code in 200..299) conn.inputStream else conn.errorStream)
                ?.bufferedReader(Charsets.UTF_8)
                ?.use { it.readText() }
                .orEmpty()

            if (code !in 200..299) {
                val serverError = runCatching { JSONObject(body).optString("error") }.getOrNull()
                error(serverError?.takeIf { it.isNotBlank() } ?: "Backend vault returned HTTP $code.")
            }
            val arr = JSONObject(body).optJSONArray("storedKeys")
            buildList {
                if (arr != null) {
                    for (i in 0 until arr.length()) add(arr.getString(i))
                }
            }
        } finally {
            conn.disconnect()
        }
    }

    private fun validateHttpsEndpoint(urlStr: String) {
        val uri = runCatching { URI(urlStr) }.getOrNull()
            ?: error("Enter a valid HTTPS Cloud Function URL.")
        if (!uri.scheme.equals("https", ignoreCase = true)) {
            error("Backend vault endpoint must use HTTPS.")
        }
        val host = uri.host?.lowercase()?.takeIf { it.isNotBlank() }
            ?: error("Backend vault endpoint is missing a hostname.")
        if (host == "localhost" || host == "127.0.0.1" || host == "::1" || host.endsWith(".local")) {
            error("Vault endpoint cannot point to a local/loopback address.")
        }
        // Best-effort block for literal private IPv4 ranges
        if (host.matches(Regex("^\\d+\\.\\d+\\.\\d+\\.\\d+$"))) {
            val addr = InetAddress.getByName(host)
            if (addr.isLoopbackAddress || addr.isSiteLocalAddress || addr.isLinkLocalAddress) {
                error("Vault endpoint cannot point to a private or link-local IP address.")
            }
        }
    }

    private companion object {
        const val GLOBAL_DOC_ID = "global"
    }
}
