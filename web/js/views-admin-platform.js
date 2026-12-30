import { BACKEND_INTEGRATIONS, escapeHtml } from "./constants.js";

/**
 * Super Admin ONLY control tab: LIVE/DEMO switch, Vault Cloud Function URL, and write-only API key push.
 * Plaintext secrets are NEVER stored in Firestore, localStorage, or rendered back into the DOM.
 */
export function renderAdminPlatformTab(state) {
  if (!state.adminAccess?.isSuperAdmin) {
    return `<div class="card"><p class="muted">Access denied.</p></div>`;
  }

  const pCfg = state.platformConfig || {};
  const liveOn = pCfg.liveModeEnabled !== false;
  const smsOn = Boolean(pCfg.smsNotificationsEnabled);
  const vaultUrl = String(pCfg.vaultEndpointUrl || "");
  const vaultConnected = vaultUrl.startsWith("https://");
  const configs = state.integrationConfigs || {};

  const cardsHtml = BACKEND_INTEGRATIONS.map((spec) => {
    const existing = configs[spec.id] || {};
    const env = existing.environment === "PRODUCTION" ? "PRODUCTION" : "SANDBOX";
    const provider = existing.provider || spec.defaultProvider;
    const enabled = Boolean(existing.enabled);
    const hasVaultKeys = Boolean(existing.secretStoredInVault);
    const lastFour = existing.lastFourHints || {};
    const storedKeys = Array.isArray(existing.storedSecretKeys) ? existing.storedSecretKeys : [];
    const meta = existing.metadata || {};

    const providerOptions = spec.providerOptions
      .map(
        (p) =>
          `<option value="${escapeHtml(p)}" ${p === provider ? "selected" : ""}>${escapeHtml(p.replace(/_/g, " "))}</option>`
      )
      .join("");

    const secretInputs = spec.secretFields
      .map((f) => {
        const hint = lastFour[f.envKey];
        const placeholder = hint ? `Saved (ends in ${hint}) — enter to rotate` : "Enter secret to send to backend vault";
        return `
          <div class="field">
            <label for="sec-${escapeHtml(spec.id)}-${escapeHtml(f.envKey)}">${escapeHtml(f.label)} <span class="muted small">(${escapeHtml(f.envKey)})</span></label>
            <input
              id="sec-${escapeHtml(spec.id)}-${escapeHtml(f.envKey)}"
              name="secret:${escapeHtml(f.envKey)}"
              type="password"
              autocomplete="new-password"
              class="input"
              placeholder="${escapeHtml(placeholder)}"
            />
          </div>
        `;
      })
      .join("");

    return `
      <form class="card integration-config-form" data-action="integration-config-form" data-id="${escapeHtml(spec.id)}" novalidate>
        <div class="row-between" style="flex-wrap: wrap; align-items: flex-start;">
          <div style="flex: 1; min-width: 200px;">
            <h3>${escapeHtml(spec.title)}</h3>
            <p class="muted small">${escapeHtml(spec.subtitle)}</p>
          </div>
          <span class="badge ${hasVaultKeys ? "badge-green" : "badge-amber"}">${hasVaultKeys ? "Keys in Vault" : "Not Set"}</span>
        </div>

        <div class="form-grid">
          <div class="field">
            <label for="int-env-${escapeHtml(spec.id)}">Environment</label>
            <select id="int-env-${escapeHtml(spec.id)}" name="environment" class="select">
              <option value="SANDBOX" ${env === "SANDBOX" ? "selected" : ""}>SANDBOX (Testing)</option>
              <option value="PRODUCTION" ${env === "PRODUCTION" ? "selected" : ""}>PRODUCTION (Live)</option>
            </select>
          </div>
          <div class="field">
            <label for="int-prov-${escapeHtml(spec.id)}">Provider</label>
            <select id="int-prov-${escapeHtml(spec.id)}" name="provider" class="select">${providerOptions}</select>
          </div>
          <div class="field">
            <label for="int-note-${escapeHtml(spec.id)}">Account / Shortcode / Reference (non-secret)</label>
            <input
              id="int-note-${escapeHtml(spec.id)}"
              name="metaRef"
              class="input"
              value="${escapeHtml(meta.reference || "")}"
              placeholder="Optional non-secret identifier"
            />
          </div>
          <label class="switch-row" style="align-self: end;">
            <span class="bold small">Integration Enabled</span>
            <input type="checkbox" name="enabled" ${enabled ? "checked" : ""} />
          </label>
        </div>

        <div class="card-subtle stack" style="gap: 10px;">
          <p class="bold small">Write-Only API Keys (never stored in browser or Firestore)</p>
          ${secretInputs}
          ${
            storedKeys.length
              ? `<p class="muted small">Stored on server: ${escapeHtml(storedKeys.join(", "))}</p>`
              : `<p class="muted small">Server env vars: ${escapeHtml(spec.envVarSummary)}</p>`
          }
        </div>

        <div class="row-between" style="flex-wrap: wrap;">
          <span class="muted small">${vaultConnected ? "Vault connected — keys send over HTTPS only." : "Connect Vault URL above to push secret keys."}</span>
          <button type="submit" class="btn btn-primary btn-sm" ${state.busy ? "disabled" : ""}>
            ${vaultConnected ? "Save &amp; Send Keys to Vault" : "Save Non-Secret Settings"}
          </button>
        </div>
      </form>
    `;
  }).join("");

  return `
    <div class="stack">
      <div class="card" style="border-color: ${liveOn ? "var(--forest)" : "var(--gold)"};">
        <div class="row-between" style="flex-wrap: wrap; align-items: flex-start;">
          <div style="flex: 1; min-width: 220px;">
            <h3>${liveOn ? "LIVE MODE ACTIVE" : "DEMO PREVIEW MODE ACTIVE"}</h3>
            <p class="muted small">
              ${
                liveOn
                  ? "Live catalog mode is active across Android and web."
                  : "Preview mode is active. Switch Live Mode on once your verified products are published."
              }
            </p>
          </div>
          <button
            type="button"
            class="btn ${liveOn ? "btn-outline" : "btn-primary"} btn-sm"
            data-action="toggle-live-mode"
            data-next="${liveOn ? "false" : "true"}"
          >
            ${liveOn ? "Switch to Preview Mode" : "Switch to LIVE Mode"}
          </button>
        </div>
        <p class="muted small">Note: Invoices stay marked 'NOT AN eTIMS TAX INVOICE' until live KRA eTIMS verification is active on the server.</p>
      </div>

      <div class="card" style="border-color: ${smsOn ? "var(--forest)" : "var(--line)"};">
        <div class="row-between" style="flex-wrap: wrap; align-items: flex-start;">
          <div style="flex: 1; min-width: 220px;">
            <h3>SMS Order Notifications (Super Admin)</h3>
            <p class="muted small">
              ${
                smsOn
                  ? "ON — New orders queue both Email & SMS alerts to farmers."
                  : "OFF — Email-first mode active. Switch ON once your SMS gateway is integrated."
              }
            </p>
          </div>
          <button
            type="button"
            class="btn ${smsOn ? "btn-outline" : "btn-primary"} btn-sm"
            data-action="toggle-sms-mode"
            data-next="${smsOn ? "false" : "true"}"
          >
            ${smsOn ? "Turn SMS OFF" : "Turn SMS ON"}
          </button>
        </div>
      </div>

      <form id="vault-endpoint-form" class="card" novalidate>
        <div class="row-between" style="flex-wrap: wrap;">
          <div>
            <h3>Backend API Keys &amp; Secret Vault</h3>
            <p class="muted small">Private Super Admin console · Write-only encrypted storage</p>
          </div>
          <span class="badge ${vaultConnected ? "badge-green" : "badge-amber"}">${vaultConnected ? "Vault URL Connected" : "Not Connected Yet"}</span>
        </div>
        <div class="card-subtle small">
          Security guarantee: Secret API keys are NEVER saved in the browser, app, or readable in Firestore. Paste your deployed <strong>saveIntegrationSecret</strong> HTTPS Cloud Function URL below so keys are sent straight over HTTPS into Google Cloud Secret Manager.
        </div>
        <div class="field">
          <label for="vault-endpoint-input">Vault Cloud Function HTTPS URL</label>
          <input
            id="vault-endpoint-input"
            name="vaultEndpointUrl"
            type="url"
            class="input"
            value="${escapeHtml(vaultUrl)}"
            placeholder="https://REGION-PROJECT.cloudfunctions.net/saveIntegrationSecret"
          />
        </div>
        <div class="row-between" style="flex-wrap: wrap;">
          <span class="muted small">Leave blank to clear URL.</span>
          <button type="submit" class="btn btn-primary btn-sm" ${state.busy ? "disabled" : ""}>Save Vault URL</button>
        </div>
      </form>

      ${cardsHtml}
    </div>
  `;
}
