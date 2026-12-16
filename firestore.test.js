const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const USER_A_UID = "user_a_alice_101";
const USER_B_UID = "user_b_bob_202";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function validProfilePayload(uid, overrides = {}) {
  const created = new Date(Date.now() - 10000);
  return {
    userId: uid,
    email: `${uid}@example.com`,
    fullName: "Sara Khan",
    preferredDisplayName: "Sara",
    preferredLanguage: "AUTO",
    preferredVoiceId: "Aoede",
    preferredVoiceGender: "FEMALE",
    voiceRate: 0.96,
    voicePitch: 1.0,
    autoSpeak: true,
    responseStyle: "GENERAL",
    profileCompleted: true,
    createdAt: created,
    updatedAt: created,
    ...overrides,
  };
}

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

test("Unauthenticated user cannot read or write /users/{userId}", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(USER_A_UID).get());
  await assertFails(unauthDb.collection("users").get());
  await assertFails(
    unauthDb.collection("users").doc(USER_A_UID).set(validProfilePayload(USER_A_UID))
  );
});

test("Two accounts create independent profiles with genuine Male and Female voices", async () => {
  const aliceDb = testEnv.authenticatedContext(USER_A_UID).firestore();
  const bobDb = testEnv.authenticatedContext(USER_B_UID).firestore();

  await assertSucceeds(
    aliceDb.collection("users").doc(USER_A_UID).set(
      validProfilePayload(USER_A_UID, {
        fullName: "Ayesha Siddiqui",
        preferredDisplayName: "Ayesha",
        preferredLanguage: "URDU",
        preferredVoiceId: "Kore",
        preferredVoiceGender: "FEMALE",
        profilePictureData: "data:image/jpeg;base64,/9j/4AAQSkZJRgABAQAAAQABAAD/",
      })
    )
  );

  await assertSucceeds(
    bobDb.collection("users").doc(USER_B_UID).set(
      validProfilePayload(USER_B_UID, {
        fullName: "Bilal Ahmed",
        preferredDisplayName: "Bilal",
        preferredLanguage: "ENGLISH",
        preferredVoiceId: "Algenib",
        preferredVoiceGender: "MALE",
      })
    )
  );

  const aliceDoc = await assertSucceeds(aliceDb.collection("users").doc(USER_A_UID).get());
  const bobDoc = await assertSucceeds(bobDb.collection("users").doc(USER_B_UID).get());
  if (aliceDoc.data().preferredDisplayName !== "Ayesha" || aliceDoc.data().preferredVoiceId !== "Kore") {
    throw new Error("User A profile data mismatch");
  }
  if (bobDoc.data().preferredDisplayName !== "Bilal" || bobDoc.data().preferredVoiceId !== "Algenib") {
    throw new Error("User B profile data mismatch");
  }
});

test("Cross-user isolation: User A cannot read, list, update, or delete User B profile", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("users").doc(USER_B_UID).set(
      validProfilePayload(USER_B_UID, {
        fullName: "Bilal Ahmed",
        preferredDisplayName: "Bilal",
        preferredVoiceId: "Charon",
        preferredVoiceGender: "MALE",
      })
    );
  });

  const aliceDb = testEnv.authenticatedContext(USER_A_UID).firestore();
  await assertFails(aliceDb.collection("users").doc(USER_B_UID).get());
  await assertFails(aliceDb.collection("users").get());
  await assertFails(
    aliceDb.collection("users").doc(USER_B_UID).update({
      preferredDisplayName: "Hacked",
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(aliceDb.collection("users").doc(USER_B_UID).delete());
});

test("Owner can edit profile, upload/remove picture, and switch voice while immutable fields stay locked", async () => {
  const aliceDb = testEnv.authenticatedContext(USER_A_UID).firestore();
  await assertSucceeds(
    aliceDb.collection("users").doc(USER_A_UID).set(validProfilePayload(USER_A_UID))
  );

  // Valid partial update: change display name, language, voice to Male Charon, remove photo via null
  await assertSucceeds(
    aliceDb.collection("users").doc(USER_A_UID).update({
      preferredDisplayName: "Sara A.",
      preferredLanguage: "ROMAN_URDU",
      preferredVoiceId: "Charon",
      preferredVoiceGender: "MALE",
      profilePictureData: null,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject mutating userId
  await assertFails(
    aliceDb.collection("users").doc(USER_A_UID).update({
      userId: USER_B_UID,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject mutating createdAt
  await assertFails(
    aliceDb.collection("users").doc(USER_A_UID).update({
      createdAt: new Date(Date.now() - 100),
      updatedAt: new Date(Date.now() - 100),
    })
  );

  // Reject ghost field
  await assertFails(
    aliceDb.collection("users").doc(USER_A_UID).update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Validation rejects voice gender mismatch, future timestamps, and oversized fields", async () => {
  const aliceDb = testEnv.authenticatedContext(USER_A_UID).firestore();

  // Gender mismatch: MALE with Aoede
  await assertFails(
    aliceDb.collection("users").doc(USER_A_UID).set(
      validProfilePayload(USER_A_UID, {
        preferredVoiceId: "Aoede",
        preferredVoiceGender: "MALE",
      })
    )
  );

  // Tampered future timestamp
  await assertFails(
    aliceDb.collection("users").doc(USER_A_UID).set(
      validProfilePayload(USER_A_UID, {
        createdAt: new Date(Date.now() + 60000),
        updatedAt: new Date(Date.now() + 60000),
      })
    )
  );

  // Oversized preferredDisplayName (> 40 chars)
  await assertFails(
    aliceDb.collection("users").doc(USER_A_UID).set(
      validProfilePayload(USER_A_UID, {
        preferredDisplayName: "A".repeat(45),
      })
    )
  );

  // Invalid profilePictureData scheme (http:// instead of https:// or data:image/)
  await assertFails(
    aliceDb.collection("users").doc(USER_A_UID).set(
      validProfilePayload(USER_A_UID, {
        profilePictureData: "http://insecure.example.com/avatar.jpg",
      })
    )
  );
});
