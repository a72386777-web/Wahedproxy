const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_user_123";
const BOB_UID = "bob_user_456";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules,
      host: emulatorHost,
      port: emulatorPort,
    },
  });
});

after(async () => {
  if (testEnv) {
    await testEnv.cleanup();
  }
});

beforeEach(async () => {
  if (testEnv) {
    await testEnv.clearFirestore();
  }
});

function buildValidProfile(uid) {
  const now = new Date(Date.now() - 1000);
  return {
    userId: uid,
    displayName: "ZeXaN User",
    email: "user@example.com",
    photoUrl: "https://example.com/avatar.png",
    connectTimeoutSeconds: 15,
    remoteDnsEnabled: true,
    httpsOnlyUpgrade: false,
    blockThirdPartyCookies: true,
    searchEngine: "GOOGLE",
    createdAt: now,
    updatedAt: now,
  };
}

test("Unauthenticated user cannot read or write user profiles", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).set(buildValidProfile(ALICE_UID))
  );
  await assertFails(unauthDb.collection("users").get());
});

test("Authenticated owner can create and update settings and profile", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set(buildValidProfile(ALICE_UID))
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).get()
  );
  await assertSucceeds(
    aliceDb.collection("users").where("userId", "==", ALICE_UID).get()
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      connectTimeoutSeconds: 20,
      remoteDnsEnabled: false,
      httpsOnlyUpgrade: true,
      blockThirdPartyCookies: true,
      searchEngine: "DUCKDUCKGO",
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      displayName: "Updated ZeXaN",
      updatedAt: new Date(Date.now() - 200),
    })
  );
});

test("Cross-user access, shadow fields, future timestamps, and unfiltered queries fail", async () => {
  await testEnv.withSecurityRulesDisabled(async (context) => {
    await context
      .firestore()
      .collection("users")
      .doc(BOB_UID)
      .set(buildValidProfile(BOB_UID));
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();

  // Cross-user read/write blocked
  await assertFails(aliceDb.collection("users").doc(BOB_UID).get());
  await assertFails(
    aliceDb.collection("users").doc(BOB_UID).update({
      displayName: "Hijacked",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Unfiltered list blocked
  await assertFails(aliceDb.collection("users").get());

  // Shadow field injection blocked
  const withGhost = buildValidProfile(ALICE_UID);
  withGhost.isAdmin = true;
  await assertFails(aliceDb.collection("users").doc(ALICE_UID).set(withGhost));

  // Future timestamp blocked
  const withFuture = buildValidProfile(ALICE_UID);
  withFuture.createdAt = new Date(Date.now() + 60000);
  await assertFails(aliceDb.collection("users").doc(ALICE_UID).set(withFuture));

  // Invalid timeout bounds blocked
  const withBadTimeout = buildValidProfile(ALICE_UID);
  withBadTimeout.connectTimeoutSeconds = 999;
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).set(withBadTimeout)
  );
});
