import { initializeApp, getApps } from "firebase/app";
import {
  getAuth,
  GoogleAuthProvider,
  setPersistence,
  browserLocalPersistence,
} from "firebase/auth";
import {
  initializeFirestore,
  getFirestore,
  persistentLocalCache,
  persistentMultipleTabManager,
  type Firestore,
} from "firebase/firestore";

function readEnv(value: string | undefined): string {
  return (value ?? "").trim();
}

// Konfigurasi fallback proyek Firebase aktif di workspace ini
// (app/google-services.json & app/src/main/res/values/firebase_applet_config.xml).
// Semua nilai di bawah otomatis dikalahkan oleh environment variable VITE_FIREBASE_*.
const ACTIVE_DEFAULT_FIREBASE_CONFIG = {
  apiKey: "AIzaSyDx8CHSlBHY_MrIExhBu9ZXcpRyrWI1t74",
  authDomain: "gen-lang-client-0888220185.firebaseapp.com",
  projectId: "gen-lang-client-0888220185",
  storageBucket: "gen-lang-client-0888220185.firebasestorage.app",
  messagingSenderId: "732190521763",
  appId: "1:732190521763:web:iebesaleskasirkupwa01",
};

const ACTIVE_DEFAULT_FIRESTORE_DATABASE_ID =
  "ai-studio-android-kasirku-a012d081-c9f6-447a-b01b-54b40c42b270";

const envApiKey = readEnv(import.meta.env.VITE_FIREBASE_API_KEY);
const envAuthDomain = readEnv(import.meta.env.VITE_FIREBASE_AUTH_DOMAIN);
const envProjectId = readEnv(import.meta.env.VITE_FIREBASE_PROJECT_ID);
const envStorageBucket = readEnv(import.meta.env.VITE_FIREBASE_STORAGE_BUCKET);
const envMessagingSenderId = readEnv(import.meta.env.VITE_FIREBASE_MESSAGING_SENDER_ID);
const envAppId = readEnv(import.meta.env.VITE_FIREBASE_APP_ID);
const envDatabaseId = readEnv(import.meta.env.VITE_FIRESTORE_DATABASE_ID);

// Jika VITE_FIREBASE_PROJECT_ID diisi proyek lain, jangan campurkan kredensial lama.
const isCustomProject = Boolean(
  envProjectId && envProjectId !== ACTIVE_DEFAULT_FIREBASE_CONFIG.projectId
);

const resolvedProjectId = envProjectId || ACTIVE_DEFAULT_FIREBASE_CONFIG.projectId;

export const FIREBASE_CONFIG = {
  apiKey: envApiKey || (isCustomProject ? "" : ACTIVE_DEFAULT_FIREBASE_CONFIG.apiKey),
  authDomain:
    envAuthDomain ||
    (isCustomProject ? `${resolvedProjectId}.firebaseapp.com` : ACTIVE_DEFAULT_FIREBASE_CONFIG.authDomain),
  projectId: resolvedProjectId,
  storageBucket:
    envStorageBucket ||
    (isCustomProject
      ? `${resolvedProjectId}.firebasestorage.app`
      : ACTIVE_DEFAULT_FIREBASE_CONFIG.storageBucket),
  messagingSenderId:
    envMessagingSenderId || (isCustomProject ? "" : ACTIVE_DEFAULT_FIREBASE_CONFIG.messagingSenderId),
  appId: envAppId || (isCustomProject ? "" : ACTIVE_DEFAULT_FIREBASE_CONFIG.appId),
};

if (isCustomProject) {
  const missingKeys = [
    !FIREBASE_CONFIG.apiKey ? "VITE_FIREBASE_API_KEY" : "",
    !FIREBASE_CONFIG.messagingSenderId ? "VITE_FIREBASE_MESSAGING_SENDER_ID" : "",
    !FIREBASE_CONFIG.appId ? "VITE_FIREBASE_APP_ID" : "",
  ].filter(Boolean);
  if (missingKeys.length > 0) {
    console.warn(
      `[Firebase Config] Proyek kustom "${resolvedProjectId}" aktif, tetapi env berikut belum diisi: ${missingKeys.join(", ")}.`
    );
  }
}

export const FIRESTORE_DATABASE_ID = envDatabaseId || ACTIVE_DEFAULT_FIRESTORE_DATABASE_ID;

export const firebaseApp = getApps().length > 0 ? getApps()[0] : initializeApp(FIREBASE_CONFIG);

export const firebaseAuth = getAuth(firebaseApp);
setPersistence(firebaseAuth, browserLocalPersistence).catch(() => undefined);

export const googleProvider = new GoogleAuthProvider();
googleProvider.setCustomParameters({ prompt: "select_account" });

const useNamedDatabase = Boolean(
  FIRESTORE_DATABASE_ID && FIRESTORE_DATABASE_ID !== "(default)"
);

let firestoreInstance: Firestore;
try {
  const settings = {
    localCache: persistentLocalCache({
      tabManager: persistentMultipleTabManager(),
    }),
  };
  firestoreInstance = useNamedDatabase
    ? initializeFirestore(firebaseApp, settings, FIRESTORE_DATABASE_ID)
    : initializeFirestore(firebaseApp, settings);
} catch {
  firestoreInstance = useNamedDatabase
    ? getFirestore(firebaseApp, FIRESTORE_DATABASE_ID)
    : getFirestore(firebaseApp);
}

export const firestoreDb: Firestore = firestoreInstance;
