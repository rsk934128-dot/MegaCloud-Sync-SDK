import { initializeApp } from "https://www.gstatic.com/firebasejs/11.0.2/firebase-app.js";
import {
  getAuth,
  GoogleAuthProvider,
  signInWithPopup,
  signInWithRedirect,
  getRedirectResult,
  signInWithEmailAndPassword,
  createUserWithEmailAndPassword,
  onAuthStateChanged,
  signOut
} from "https://www.gstatic.com/firebasejs/11.0.2/firebase-auth.js";
import {
  getFirestore,
  collection,
  doc,
  onSnapshot,
  updateDoc,
  serverTimestamp
} from "https://www.gstatic.com/firebasejs/11.0.2/firebase-firestore.js";

const CONFIG_STORAGE_KEY = "apppulse_firebase_web_config_v1";

const DEFAULT_CONFIG = {
  apiKey: "",
  authDomain: "gen-lang-client-0558514707.firebaseapp.com",
  projectId: "gen-lang-client-0558514707",
  storageBucket: "gen-lang-client-0558514707.firebasestorage.app",
  messagingSenderId: "869767926548",
  appId: "",
  databaseId: "ai-studio-android-megaclou-9b0d6731-0cc0-4b0c-9a76-058c6bcd544e"
};

let firebaseApp = null;
let auth = null;
let db = null;
let unsubscribeFiles = null;
let currentUser = null;
let allDeviceFiles = [];
let selectedFolder = "ALL";
let selectedCategory = "ALL";
let searchQuery = "";
let deferredPrompt = null;

// Elements
const syncStatusPill = document.getElementById("syncStatusPill");
const installPwaBtn = document.getElementById("installPwaBtn");
const openConfigBtn = document.getElementById("openConfigBtn");
const signOutBtn = document.getElementById("signOutBtn");
const authSection = document.getElementById("authSection");
const dashboardSection = document.getElementById("dashboardSection");
const configWarning = document.getElementById("configWarning");
const googleSignInBtn = document.getElementById("googleSignInBtn");
const emailAuthForm = document.getElementById("emailAuthForm");
const createAccountBtn = document.getElementById("createAccountBtn");
const emailInput = document.getElementById("emailInput");
const passwordInput = document.getElementById("passwordInput");
const authError = document.getElementById("authError");
const userEmailText = document.getElementById("userEmailText");
const totalFilesCount = document.getElementById("totalFilesCount");
const cloudReadyCount = document.getElementById("cloudReadyCount");
const pendingPullCount = document.getElementById("pendingPullCount");
const searchInput = document.getElementById("searchInput");
const categoryFilters = document.getElementById("categoryFilters");
const folderList = document.getElementById("folderList");
const activeFolderTitle = document.getElementById("activeFolderTitle");
const visibleCountText = document.getElementById("visibleCountText");
const filesList = document.getElementById("filesList");
const configModal = document.getElementById("configModal");
const configForm = document.getElementById("configForm");
const closeConfigBtn = document.getElementById("closeConfigBtn");
const resetConfigBtn = document.getElementById("resetConfigBtn");
const configModalError = document.getElementById("configModalError");
const snippetPasteInput = document.getElementById("snippetPasteInput");
const toastEl = document.getElementById("toast");

function showToast(msg) {
  toastEl.textContent = msg;
  toastEl.classList.remove("hidden");
  setTimeout(() => toastEl.classList.add("hidden"), 3500);
}

function loadConfig() {
  try {
    const raw = localStorage.getItem(CONFIG_STORAGE_KEY);
    if (!raw) return { ...DEFAULT_CONFIG };
    return { ...DEFAULT_CONFIG, ...JSON.parse(raw) };
  } catch {
    return { ...DEFAULT_CONFIG };
  }
}

function saveConfig(cfg) {
  localStorage.setItem(CONFIG_STORAGE_KEY, JSON.stringify(cfg));
}

function isConfigComplete(cfg) {
  return Boolean(cfg.apiKey && cfg.projectId && cfg.databaseId);
}

function formatAuthError(err) {
  const code = err?.code || "";
  const host = window.location.hostname || "megacloud-sync-sdk.vercel.app";
  if (code === "auth/unauthorized-domain") {
    return `Domain not authorized (${host}). Add "${host}" in Firebase Console -> Authentication -> Settings -> Authorized domains.`;
  }
  if (code === "auth/operation-not-allowed") {
    return "This sign-in method is disabled. Enable Google / Email-Password in Firebase Console -> Authentication -> Sign-in method.";
  }
  if (code === "auth/invalid-api-key" || code === "auth/api-key-not-valid.-please-pass-a-valid-api-key.") {
    return "Invalid or restricted Firebase Web API Key. Click 'Firebase Config' and paste an unrestricted Web App apiKey (starts with AIza...) from Firebase Console -> Project Settings -> Your Apps (Web </>). Note: Android-only keys from google-services.json are rejected by browsers.";
  }
  if (code === "auth/permission-denied-on-the-service.") {
    return "This API key is blocked from Identity Toolkit API. In Google Cloud Console (project gen-lang-client-0558514707) -> APIs & Services -> Credentials, click your Web API key and either set API restrictions to 'Don't restrict key' or add 'Identity Toolkit API' & 'Token Service API' (or create a fresh Web API Key).";
  }
  if (code.startsWith("auth/requests-from-referer-")) {
    return `HTTP referrer blocked for ${host}. Add "https://${host}/*" under Website restrictions for your Web API Key in Google Cloud Console -> Credentials.`;
  }
  if (code === "auth/popup-blocked") {
    return "Popup blocked by browser. Redirecting to Google Sign-In...";
  }
  if (code === "auth/popup-closed-by-user") {
    return "Sign-in popup was closed before completing login.";
  }
  return err?.message || "Authentication failed.";
}

function formatBytes(bytes) {
  if (!bytes || bytes <= 0) return "0 B";
  const units = ["B", "KB", "MB", "GB"];
  let idx = 0;
  let value = bytes;
  while (value >= 1024 && idx < units.length - 1) {
    value /= 1024;
    idx++;
  }
  return `${value.toFixed(idx === 0 ? 0 : 1)} ${units[idx]}`;
}

function sanitizeFieldValue(val) {
  return String(val || "")
    .trim()
    .replace(/^["'`]+/, "")
    .replace(/["'`,;\s]+$/, "");
}

function applySnippetText(raw) {
  const extract = (key) => {
    const regex = new RegExp(`["']?${key}["']?\\s*:\\s*["']([^"']+)["']`);
    const match = raw.match(regex);
    return match ? sanitizeFieldValue(match[1]) : null;
  };
  const apiKey = extract("apiKey");
  const appId = extract("appId");
  const projectId = extract("projectId");
  const authDomain = extract("authDomain");
  const storageBucket = extract("storageBucket");

  if (apiKey) document.getElementById("cfgApiKey").value = apiKey;
  if (appId) document.getElementById("cfgAppId").value = appId;
  if (projectId) document.getElementById("cfgProjectId").value = projectId;
  if (authDomain) document.getElementById("cfgAuthDomain").value = authDomain;
  if (storageBucket) document.getElementById("cfgStorageBucket").value = storageBucket;
}

function populateConfigModal(cfg) {
  configModalError.classList.add("hidden");
  document.getElementById("cfgApiKey").value = cfg.apiKey || "";
  document.getElementById("cfgAppId").value = cfg.appId || "";
  document.getElementById("cfgProjectId").value = cfg.projectId || DEFAULT_CONFIG.projectId;
  document.getElementById("cfgAuthDomain").value = cfg.authDomain || DEFAULT_CONFIG.authDomain;
  document.getElementById("cfgStorageBucket").value = cfg.storageBucket || DEFAULT_CONFIG.storageBucket;
  document.getElementById("cfgDatabaseId").value = cfg.databaseId || DEFAULT_CONFIG.databaseId;
}

snippetPasteInput.addEventListener("input", () => {
  applySnippetText(snippetPasteInput.value);
});

document.getElementById("cfgApiKey").addEventListener("input", (e) => {
  const raw = e.target.value;
  if (raw.includes("apiKey")) {
    applySnippetText(raw);
  }
});

function initFirebaseFromConfig() {
  const cfg = loadConfig();
  if (!isConfigComplete(cfg)) {
    configWarning.classList.remove("hidden");
    syncStatusPill.textContent = "Config Needed";
    syncStatusPill.className = "pill pill-idle";
    return false;
  }

  configWarning.classList.add("hidden");
  const initOptions = {
    apiKey: cfg.apiKey,
    authDomain: cfg.authDomain,
    projectId: cfg.projectId,
    storageBucket: cfg.storageBucket,
    messagingSenderId: cfg.messagingSenderId
  };
  if (cfg.appId) initOptions.appId = cfg.appId;

  firebaseApp = initializeApp(initOptions);
  auth = getAuth(firebaseApp);
  db = getFirestore(firebaseApp, cfg.databaseId);

  getRedirectResult(auth).catch((err) => {
    authError.textContent = formatAuthError(err);
    authError.classList.remove("hidden");
  });

  onAuthStateChanged(auth, (user) => {
    currentUser = user;
    if (unsubscribeFiles) {
      unsubscribeFiles();
      unsubscribeFiles = null;
    }

    if (user) {
      authSection.classList.add("hidden");
      dashboardSection.classList.remove("hidden");
      signOutBtn.classList.remove("hidden");
      userEmailText.textContent = user.email || user.uid;
      syncStatusPill.textContent = "Live Sync";
      syncStatusPill.className = "pill pill-live";
      subscribeToDeviceFiles(user.uid);
    } else {
      allDeviceFiles = [];
      authSection.classList.remove("hidden");
      dashboardSection.classList.add("hidden");
      signOutBtn.classList.add("hidden");
      syncStatusPill.textContent = "Signed Out";
      syncStatusPill.className = "pill pill-idle";
    }
  });
  return true;
}

function subscribeToDeviceFiles(uid) {
  const filesCol = collection(db, "users", uid, "deviceFiles");
  unsubscribeFiles = onSnapshot(
    filesCol,
    (snapshot) => {
      allDeviceFiles = snapshot.docs.map((d) => ({
        fileKey: d.id,
        ...d.data()
      }));
      renderDashboard();
    },
    (error) => {
      showToast(`Firestore sync error: ${error.message}`);
    }
  );
}

function matchesCategory(file) {
  const name = (file.fileName || "").toLowerCase();
  const mime = (file.mimeType || "").toLowerCase();
  switch (selectedCategory) {
    case "CLOUD":
      return Boolean(file.syncedToStorage);
    case "DOCS":
      return name.endsWith(".pdf") || name.endsWith(".txt") || name.endsWith(".json") || name.endsWith(".doc") || name.endsWith(".docx");
    case "IMAGES":
      return mime.startsWith("image/") || /\.(png|jpg|jpeg|webp)$/.test(name);
    case "AUDIO":
      return mime.startsWith("audio/") || /\.(m4a|mp3|wav)$/.test(name);
    case "APK":
      return name.endsWith(".apk");
    default:
      return true;
  }
}

function renderDashboard() {
  totalFilesCount.textContent = String(allDeviceFiles.length);
  cloudReadyCount.textContent = String(allDeviceFiles.filter((f) => f.syncedToStorage).length);
  pendingPullCount.textContent = String(allDeviceFiles.filter((f) => f.uploadRequested).length);

  // Build folder list
  const folderCounts = new Map();
  for (const item of allDeviceFiles) {
    const folder = item.folderName || "Device";
    folderCounts.set(folder, (folderCounts.get(folder) || 0) + 1);
  }

  folderList.replaceChildren();
  const addFolderBtn = (label, key, count) => {
    const btn = document.createElement("button");
    btn.type = "button";
    btn.className = `folder-btn${selectedFolder === key ? " active" : ""}`;
    const nameSpan = document.createElement("span");
    nameSpan.textContent = label;
    const countSpan = document.createElement("span");
    countSpan.className = "muted";
    countSpan.textContent = String(count);
    btn.append(nameSpan, countSpan);
    btn.addEventListener("click", () => {
      selectedFolder = key;
      renderDashboard();
    });
    folderList.appendChild(btn);
  };

  addFolderBtn("All Folders", "ALL", allDeviceFiles.length);
  for (const [folder, count] of [...folderCounts.entries()].sort((a, b) => a[0].localeCompare(b[0]))) {
    addFolderBtn(folder, folder, count);
  }

  // Filter items
  const filtered = allDeviceFiles
    .filter((f) => selectedFolder === "ALL" || (f.folderName || "Device") === selectedFolder)
    .filter((f) => matchesCategory(f))
    .filter((f) => !searchQuery || (f.fileName || "").toLowerCase().includes(searchQuery.toLowerCase()))
    .sort((a, b) => {
      if (Boolean(a.folder) !== Boolean(b.folder)) return a.folder ? -1 : 1;
      return (a.fileName || "").localeCompare(b.fileName || "");
    });

  activeFolderTitle.textContent = selectedFolder === "ALL" ? "All Synced Files" : selectedFolder;
  visibleCountText.textContent = `${filtered.length} items`;

  filesList.replaceChildren();
  if (filtered.length === 0) {
    const empty = document.createElement("p");
    empty.className = "muted";
    empty.textContent = "No synced files match right now. Open a folder in AppPulse Android's Phone Files tab to populate live.";
    filesList.appendChild(empty);
    return;
  }

  for (const file of filtered) {
    const row = document.createElement("div");
    row.className = "file-row";

    const meta = document.createElement("div");
    meta.className = "file-meta";

    const nameEl = document.createElement("div");
    nameEl.className = "file-name";
    nameEl.textContent = `${file.folder ? "[Folder] " : ""}${file.fileName || "Unnamed"}`;

    const subEl = document.createElement("div");
    subEl.className = "file-sub";
    const sizeText = file.folder ? "Folder" : formatBytes(file.sizeBytes);
    subEl.textContent = `${file.folderName || "Device"} • ${sizeText} • ${file.deviceName || "Android"}`;

    meta.append(nameEl, subEl);

    const actions = document.createElement("div");
    actions.className = "file-actions";

    if (!file.folder) {
      if (file.syncedToStorage && file.downloadUrl) {
        const openLink = document.createElement("a");
        openLink.href = file.downloadUrl;
        openLink.target = "_blank";
        openLink.rel = "noopener noreferrer";
        openLink.className = "btn btn-secondary btn-sm";
        openLink.style.display = "inline-flex";
        openLink.style.alignItems = "center";
        openLink.style.textDecoration = "none";
        openLink.textContent = "Open / Download";
        actions.appendChild(openLink);
      } else if (file.syncedToStorage) {
        const pill = document.createElement("span");
        pill.className = "pill pill-live";
        pill.textContent = "In Local Vault";
        actions.appendChild(pill);
      } else if (file.uploadRequested) {
        const pill = document.createElement("span");
        pill.className = "pill pill-idle";
        pill.textContent = "Pulling from Phone...";
        actions.appendChild(pill);
      } else {
        const pullBtn = document.createElement("button");
        pullBtn.type = "button";
        pullBtn.className = "btn btn-outline btn-sm";
        pullBtn.textContent = "Pull from Phone";
        pullBtn.addEventListener("click", async () => {
          if (!currentUser || !db) return;
          try {
            const docRef = doc(db, "users", currentUser.uid, "deviceFiles", file.fileKey);
            await updateDoc(docRef, {
              uploadRequested: true,
              updatedAt: serverTimestamp()
            });
            showToast(`Requested upload for ${file.fileName}`);
          } catch (err) {
            showToast(`Request failed: ${err.message}`);
          }
        });
        actions.appendChild(pullBtn);
      }
    }

    row.append(meta, actions);
    filesList.appendChild(row);
  }
}

// Event Listeners
openConfigBtn.addEventListener("click", () => {
  populateConfigModal(loadConfig());
  configModal.showModal();
});

closeConfigBtn.addEventListener("click", () => configModal.close());

resetConfigBtn.addEventListener("click", () => {
  localStorage.removeItem(CONFIG_STORAGE_KEY);
  populateConfigModal({ ...DEFAULT_CONFIG });
  snippetPasteInput.value = "";
  configModalError.classList.add("hidden");
  showToast("Saved Firebase config cleared.");
});

configForm.addEventListener("submit", (e) => {
  e.preventDefault();
  const rawKeyField = document.getElementById("cfgApiKey").value;
  if (rawKeyField.includes("apiKey")) {
    applySnippetText(rawKeyField);
  }

  const cleanApiKey = sanitizeFieldValue(document.getElementById("cfgApiKey").value);
  if (!/^AIza[0-9A-Za-z_-]{35}$/.test(cleanApiKey)) {
    configModalError.textContent = "A valid Firebase Web API Key starts with 'AIza' and is 39 characters long (without quotes or commas).";
    configModalError.classList.remove("hidden");
    return;
  }

  configModalError.classList.add("hidden");
  const cfg = {
    apiKey: cleanApiKey,
    appId: sanitizeFieldValue(document.getElementById("cfgAppId").value),
    projectId: sanitizeFieldValue(document.getElementById("cfgProjectId").value),
    authDomain: sanitizeFieldValue(document.getElementById("cfgAuthDomain").value),
    storageBucket: sanitizeFieldValue(document.getElementById("cfgStorageBucket").value),
    messagingSenderId: DEFAULT_CONFIG.messagingSenderId,
    databaseId: sanitizeFieldValue(document.getElementById("cfgDatabaseId").value)
  };
  saveConfig(cfg);
  configModal.close();
  window.location.reload();
});

googleSignInBtn.addEventListener("click", async () => {
  if (!auth) {
    authError.textContent = "Please save your Firebase Web API Key first in Firebase Config.";
    authError.classList.remove("hidden");
    populateConfigModal(loadConfig());
    configModal.showModal();
    return;
  }
  authError.classList.add("hidden");
  const provider = new GoogleAuthProvider();
  provider.setCustomParameters({ prompt: "select_account" });
  try {
    await signInWithPopup(auth, provider);
  } catch (err) {
    const code = err?.code || "";
    if (code === "auth/popup-blocked" || code === "auth/operation-not-supported-in-this-environment") {
      try {
        await signInWithRedirect(auth, provider);
        return;
      } catch (redirErr) {
        authError.textContent = formatAuthError(redirErr);
        authError.classList.remove("hidden");
        return;
      }
    }
    authError.textContent = formatAuthError(err);
    authError.classList.remove("hidden");
  }
});

emailAuthForm.addEventListener("submit", async (e) => {
  e.preventDefault();
  if (!auth) {
    authError.textContent = "Please save your Firebase Web API Key first in Firebase Config.";
    authError.classList.remove("hidden");
    populateConfigModal(loadConfig());
    configModal.showModal();
    return;
  }
  authError.classList.add("hidden");
  try {
    await signInWithEmailAndPassword(auth, emailInput.value.trim(), passwordInput.value);
  } catch (err) {
    authError.textContent = formatAuthError(err);
    authError.classList.remove("hidden");
  }
});

createAccountBtn.addEventListener("click", async () => {
  if (!auth) {
    authError.textContent = "Please save your Firebase Web API Key first in Firebase Config.";
    authError.classList.remove("hidden");
    populateConfigModal(loadConfig());
    configModal.showModal();
    return;
  }
  authError.classList.add("hidden");
  try {
    await createUserWithEmailAndPassword(auth, emailInput.value.trim(), passwordInput.value);
  } catch (err) {
    authError.textContent = formatAuthError(err);
    authError.classList.remove("hidden");
  }
});

signOutBtn.addEventListener("click", async () => {
  if (auth) await signOut(auth);
});

searchInput.addEventListener("input", (e) => {
  searchQuery = e.target.value;
  renderDashboard();
});

categoryFilters.addEventListener("click", (e) => {
  const btn = e.target.closest(".chip");
  if (!btn) return;
  for (const el of categoryFilters.querySelectorAll(".chip")) {
    el.classList.remove("active");
  }
  btn.classList.add("active");
  selectedCategory = btn.dataset.cat || "ALL";
  renderDashboard();
});

// PWA Registration & Install Prompt
if ("serviceWorker" in navigator) {
  window.addEventListener("load", () => {
    navigator.serviceWorker.register("/sw.js").catch(() => {});
  });
}

window.addEventListener("beforeinstallprompt", (e) => {
  e.preventDefault();
  deferredPrompt = e;
  installPwaBtn.classList.remove("hidden");
});

installPwaBtn.addEventListener("click", async () => {
  if (!deferredPrompt) return;
  deferredPrompt.prompt();
  await deferredPrompt.userChoice;
  deferredPrompt = null;
  installPwaBtn.classList.add("hidden");
});

initFirebaseFromConfig();
