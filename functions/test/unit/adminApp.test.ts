import { deleteApp, getApp, initializeApp } from "firebase-admin/app";
import { expect, test } from "vitest";
import { defaultAdminApp } from "../../src/adminApp";

test("a named SDK app does not prevent initialization of the default app", async () => {
  const named = initializeApp({ projectId: "demo-hitchlogmp" }, "__FIREBASE_FUNCTIONS_SDK__");
  try {
    const app = defaultAdminApp();
    expect(app).toBe(getApp());
    expect(defaultAdminApp()).toBe(app);
    expect(app).not.toBe(named);
    await deleteApp(app);
  } finally {
    await deleteApp(named);
  }
});
