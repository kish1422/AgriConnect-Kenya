import { initializeApp } from "https://www.gstatic.com/firebasejs/11.6.0/firebase-app.js";
import { getAuth } from "https://www.gstatic.com/firebasejs/11.6.0/firebase-auth.js";
import {
  initializeFirestore,
  persistentLocalCache,
  persistentMultipleTabManager,
} from "https://www.gstatic.com/firebasejs/11.6.0/firebase-firestore.js";

/**
 * Shared Firebase project configuration matching /app/google-services.json and /firebase.json.
 * Firebase Web API keys are public client identifiers guarded by Firebase Auth + firestore.rules.
 */
export const FIREBASE_CONFIG = {
  apiKey: "AIzaSyDizox23nqVuDDtmTE4XyknhOkIFN844ww",
  authDomain: "gen-lang-client-0041460002.firebaseapp.com",
  projectId: "gen-lang-client-0041460002",
  storageBucket: "gen-lang-client-0041460002.firebasestorage.app",
  messagingSenderId: "597420816263",
};

export const FIRESTORE_DATABASE_ID =
  "ai-studio-android-agriconn-6214abda-6742-491c-a87f-fc0dc6f7ca3e";

export const BOOTSTRAP_ADMIN_EMAILS = new Set([
  "kish14@gmail.com",
  "kishmaurice14@gmail.com",
]);

export const app = initializeApp(FIREBASE_CONFIG);
export const auth = getAuth(app);
export const db = initializeFirestore(
  app,
  {
    localCache: persistentLocalCache({
      tabManager: persistentMultipleTabManager(),
    }),
    experimentalAutoDetectLongPolling: true,
  },
  FIRESTORE_DATABASE_ID
);
