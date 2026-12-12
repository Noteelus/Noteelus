// Noteelus Community — Firebase Spark configuration (client-safe public identifiers).
// Fill these values from Firebase Console → Project Settings → Your apps (Web app),
// then publish with ./tools/site/sync_public_repo.sh.
window.NOTEELUS_FIREBASE_CONFIG = {
  apiKey: "AIzaSyBv59jcQsl6X3gPYG9xo3yoHuhFSM4IFGU",
  authDomain: "noteelus-community.firebaseapp.com",
  projectId: "noteelus-community",
  appId: "1:719711440830:web:8648146f262eb36f18f3ef"
};

// Firebase Auth UIDs granted moderator/team controls in the UI
// (must also match isAdmin() in docs/firebase/firestore.rules).
window.NOTEELUS_COMMUNITY_ADMINS = [
  // "REPLACE_WITH_YOUR_ADMIN_UID"
];

// Optional free Firebase App Check (reCAPTCHA v3) site key.
window.NOTEELUS_APP_CHECK_KEY = "";
