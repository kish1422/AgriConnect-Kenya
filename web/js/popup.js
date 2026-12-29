let hideTimer = null;

/**
 * Privacy-safe upper-panel error summarizer mirroring Android ErrorSummarySanitizer.
 * Strips personal emails, phone numbers, URLs, Firestore paths, and raw IDs on error notices.
 */
export function summarizePopupMessage(rawMessage, isError) {
  const raw = String(rawMessage || "").trim();
  if (!raw) return isError ? "Something went wrong. Please try again." : "Done.";

  if (isError) {
    const lower = raw.toLowerCase();
    if (lower.includes("permission-denied") || lower.includes("permission_denied") || lower.includes("missing or insufficient permissions")) {
      return "Action not permitted for this account.";
    }
    if (lower.includes("operation-not-allowed") || lower.includes("operation_not_allowed")) {
      return "This sign-in method is not enabled in Firebase Console yet.";
    }
    if (lower.includes("email-already-in-use") || lower.includes("already exists")) {
      return "An account with this email already exists. Try signing in.";
    }
    if (
      lower.includes("invalid-credential") ||
      lower.includes("wrong-password") ||
      lower.includes("user-not-found") ||
      lower.includes("didn't match") ||
      lower.includes("incorrect")
    ) {
      return "Email or password didn't match. Create an account, reset password, or use Google Sign-In.";
    }
    if (lower.includes("too-many-requests")) {
      return "Too many attempts. Please wait a moment and try again.";
    }
    if (lower.includes("popup-blocked")) {
      return "Pop-up blocked by Safari. Allow pop-ups or use Email & Password sign-in.";
    }
    if (lower.includes("unauthorized-domain")) {
      return "Add this website domain in Firebase Console (Authentication → Settings → Authorized domains).";
    }
    if (lower.includes("network") || lower.includes("unavailable") || lower.includes("offline")) {
      return "Connection issue. Check your internet and try again.";
    }
  }

  let cleaned = raw
    .replace(/^(FirebaseError|Error|TypeError):\s*/i, "")
    .replace(/https?:\/\/\S+/gi, "")
    .replace(/\/[a-z_]+\/[A-Za-z0-9_\-]{4,}/g, "")
    .replace(/\b[A-Za-z0-9_\-]{22,}\b/g, "");
  if (isError) {
    cleaned = cleaned
      .replace(/[A-Za-z0-9._%+\-]+@[A-Za-z0-9.\-]+\.[A-Za-z]{2,}/g, "this email")
      .replace(/(\+?254|0)(7|1)\d{8}/g, "this number");
  }
  cleaned = cleaned.replace(/\s+/g, " ").trim();
  if (!cleaned) return isError ? "Unable to complete request. Please try again." : "Action completed.";
  return cleaned.length > 140 ? `${cleaned.slice(0, 137).trimEnd()}…` : cleaned;
}

export function showPopup(message, isError = false, durationMs = null) {
  const host = document.getElementById("popup-host");
  if (!host) return;
  const duration = Math.min(5000, Math.max(3000, durationMs ?? (isError ? 4500 : 3500)));
  const summary = summarizePopupMessage(message, isError);

  if (hideTimer) clearTimeout(hideTimer);
  host.innerHTML = "";

  const card = document.createElement("div");
  card.className = `popup-banner ${isError ? "popup-error" : "popup-success"}`;
  card.setAttribute("role", isError ? "alert" : "status");

  const accent = document.createElement("span");
  accent.className = "popup-accent";

  const text = document.createElement("span");
  text.className = "popup-text";
  text.textContent = summary;

  const closeBtn = document.createElement("button");
  closeBtn.type = "button";
  closeBtn.className = "popup-close";
  closeBtn.setAttribute("aria-label", "Dismiss notification");
  closeBtn.textContent = "×";
  closeBtn.addEventListener("click", dismissPopup);

  card.append(accent, text, closeBtn);
  host.appendChild(card);

  requestAnimationFrame(() => card.classList.add("is-visible"));
  hideTimer = setTimeout(dismissPopup, duration);
}

export function showSuccess(message) {
  showPopup(message, false, 3500);
}

export function showError(message) {
  showPopup(message, true, 4500);
}

export function dismissPopup() {
  if (hideTimer) {
    clearTimeout(hideTimer);
    hideTimer = null;
  }
  const host = document.getElementById("popup-host");
  if (!host) return;
  const card = host.querySelector(".popup-banner");
  if (card) {
    card.classList.remove("is-visible");
    setTimeout(() => {
      if (host.contains(card)) host.removeChild(card);
    }, 220);
  }
}
