import { getApps, initializeApp } from "firebase-admin/app";

/** Callable auth can register __FIREBASE_FUNCTIONS_SDK__ before our handler starts. */
export function defaultAdminApp() {
  return getApps().find((app) => app.name === "[DEFAULT]") ?? initializeApp();
}
