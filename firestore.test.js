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

test("Free users can save free themes, while premium themes & client entitlement writes are denied unless server-entitled", async () => {
  const aliceDb = testEnv.authenticatedContext(USER_A_UID).firestore();
  const bobDb = testEnv.authenticatedContext(USER_B_UID).firestore();

  // Client MUST NOT be able to forge its own entitlement document
  await assertFails(
    aliceDb.collection("entitlements").doc(USER_A_UID).set({
      tier: "PREMIUM",
      premiumThemesUnlocked: true,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(USER_A_UID).set(validProfilePayload(USER_A_UID))
  );

  // Free theme + customizations allowed
  await assertSucceeds(
    aliceDb.collection("users").doc(USER_A_UID).update({
      themeConfig: {
        themeId: "NEON_PURPLE",
        accentOverride: "NEON_PURPLE",
        wallpaperOverride: "CYBER_GRID",
        bubbleStyleOverride: "TECH_CUT",
        visualizerStyleOverride: "SPECTRUM_BARS",
        fontScale: 1.05,
        density: "BALANCED",
        preferLightSurface: false,
        reducedMotion: false,
      },
      updatedAt: new Date(Date.now() - 400),
    })
  );

  // Unentitled user MUST be denied saving a Premium theme
  await assertFails(
    aliceDb.collection("users").doc(USER_A_UID).update({
      themeConfig: {
        themeId: "ROYAL_GOLD",
        fontScale: 1.0,
        density: "BALANCED",
      },
      updatedAt: new Date(Date.now() - 300),
    })
  );

  // Invalid themeId or out-of-range fontScale rejected
  await assertFails(
    aliceDb.collection("users").doc(USER_A_UID).update({
      themeConfig: {
        themeId: "CLASSIC_BLUE",
        fontScale: 2.5,
      },
      updatedAt: new Date(Date.now() - 250),
    })
  );

  // Server grants Alice an entitlement (via Admin SDK / rules-disabled setup)
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("entitlements").doc(USER_A_UID).set({
      tier: "PREMIUM",
      premiumThemesUnlocked: true,
      unlockedThemeIds: ["ROYAL_GOLD", "COSMIC_NEXUS"],
    });
  });

  // Owner can read own entitlement; User B cannot read User A's entitlement
  await assertSucceeds(aliceDb.collection("entitlements").doc(USER_A_UID).get());
  await assertFails(bobDb.collection("entitlements").doc(USER_A_UID).get());

  // Now User A can persist a Premium theme cleanly
  await assertSucceeds(
    aliceDb.collection("users").doc(USER_A_UID).update({
      themeConfig: {
        themeId: "ROYAL_GOLD",
        accentOverride: "ROYAL_GOLD",
        wallpaperOverride: "THEME_DEFAULT",
        bubbleStyleOverride: "ROYAL_FRAME",
        visualizerStyleOverride: "DUAL_WAVE",
        fontScale: 1.1,
        density: "SPACIOUS",
        preferLightSurface: true,
        reducedMotion: true,
      },
      updatedAt: new Date(Date.now() - 200),
    })
  );
});

test("Subscriptions are owner-read-only, devices validate per owner, and config/releases block client writes", async () => {
  const aliceDb = testEnv.authenticatedContext(USER_A_UID).firestore();
  const bobDb = testEnv.authenticatedContext(USER_B_UID).firestore();
  const unauthDb = testEnv.unauthenticatedContext().firestore();

  // Client MUST NOT forge subscription records
  await assertFails(
    aliceDb.collection("subscriptions").doc(USER_A_UID).set({
      planCode: "LIFETIME",
      status: "LIFETIME_ACTIVE",
      isLifetime: true,
      maxDevices: 5,
    })
  );

  // Server writes Lifetime subscription
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("subscriptions").doc(USER_A_UID).set({
      planCode: "LIFETIME",
      status: "LIFETIME_ACTIVE",
      isLifetime: true,
      usageUsed: 12,
      usageLimit: 10000,
      maxDevices: 5,
    });
    await ctx.firestore().collection("config").doc("pricing").set({
      monthlyUsd: 10,
      yearlyUsd: 70,
      lifetimeUsd: 350,
    });
    await ctx.firestore().collection("releases").doc("android").set({
      versionName: "1.0",
      versionCode: 1,
      sha256: "abc123",
    });
  });

  // Owner reads own subscription; cross-user read denied
  await assertSucceeds(aliceDb.collection("subscriptions").doc(USER_A_UID).get());
  await assertFails(bobDb.collection("subscriptions").doc(USER_A_UID).get());

  // Device heartbeat: valid owner write allowed; cross-user & ghost-field denied
  await assertSucceeds(
    aliceDb.collection("users").doc(USER_A_UID).collection("devices").doc("and_123456").set({
      deviceId: "and_123456",
      deviceName: "Google Pixel",
      platform: "android",
      appVersion: "1.0",
      lastSeenAt: Date.now(),
    })
  );
  await assertFails(
    bobDb.collection("users").doc(USER_A_UID).collection("devices").doc("and_123456").get()
  );
  await assertFails(
    aliceDb.collection("users").doc(USER_A_UID).collection("devices").doc("and_123456").set({
      deviceId: "wrong_id",
      deviceName: "Pixel",
      platform: "android",
      appVersion: "1.0",
      lastSeenAt: Date.now(),
    })
  );

  // Config & releases: signed-in single-doc get succeeds; unauth or list or write fails
  await assertSucceeds(aliceDb.collection("config").doc("pricing").get());
  await assertSucceeds(aliceDb.collection("releases").doc("android").get());
  await assertFails(unauthDb.collection("config").doc("pricing").get());
  await assertFails(aliceDb.collection("config").get());
  await assertFails(aliceDb.collection("config").doc("pricing").set({ monthlyUsd: 0 }));
  await assertFails(aliceDb.collection("releases").doc("android").set({ versionCode: 99 }));
});


