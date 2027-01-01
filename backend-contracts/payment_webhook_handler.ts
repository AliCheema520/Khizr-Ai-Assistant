/**
 * KHIZR / CheemaAiTech Production Payment Webhook Reference (Cloud Functions v2 / Node 20+)
 *
 * DEPLOYMENT STATUS: NOT DEPLOYED (external backend repo & merchant credentials required).
 * Never deploy to production or enable live charges until Stripe/Safepay test-mode verification
 * passes and secrets are configured in Cloud Secret Manager / server env (never in client code).
 *
 * Required Server Environment Variables (set in Secret Manager / .env — NEVER in Android client):
 *   STRIPE_SECRET_KEY=
 *   STRIPE_WEBHOOK_SECRET=
 *   SAFEPAY_SECRET_KEY=
 *   SAFEPAY_WEBHOOK_SECRET=
 *   KHIZR_FIRESTORE_DATABASE_ID=ai-studio-android-khizr-036e16cd-8229-4b7f-a7cf-15e63d8863ea
 */

import crypto from "node:crypto";
import { initializeApp } from "firebase-admin/app";
import { getFirestore, FieldValue } from "firebase-admin/firestore";

initializeApp();
const db = getFirestore(
  process.env.KHIZR_FIRESTORE_DATABASE_ID ||
    "ai-studio-android-khizr-036e16cd-8229-4b7f-a7cf-15e63d8863ea"
);

export type PlanCode = "MONTHLY" | "YEARLY" | "LIFETIME";

/**
 * Payment provider selection & integration remain PENDING.
 * Credit allowances remain null (PENDING_APPROVAL) — do NOT invent unapproved numbers.
 * Lifetime credit renewal policy remains PENDING_APPROVAL.
 */
const PLAN_CATALOG: Record<
  PlanCode,
  { priceUsdCents: number; durationDays: number | null; usageLimit: number | null; maxDevices: number }
> = {
  MONTHLY: { priceUsdCents: 2000, durationDays: 30, usageLimit: null, maxDevices: 2 },
  YEARLY: { priceUsdCents: 9000, durationDays: 365, usageLimit: null, maxDevices: 3 },
  LIFETIME: { priceUsdCents: 35000, durationDays: null, usageLimit: null, maxDevices: 5 },
};

const ALL_PREMIUM_THEMES = [
  "ROYAL_GOLD",
  "HOLOGRAPHIC",
  "CRIMSON_CORE",
  "EMERALD_ELITE",
  "AURORA_DREAM",
  "COSMIC_NEXUS",
];

/** Constant-time HMAC-SHA256 verification for Safepay webhook raw body. */
export function verifySafepayHmac(rawBody: Buffer, signatureHeader: string, secret: string): boolean {
  if (!secret || !signatureHeader) return false;
  const expected = crypto.createHmac("sha256", secret).update(rawBody).digest("hex");
  const sigBuf = Buffer.from(signatureHeader.trim(), "utf8");
  const expBuf = Buffer.from(expected, "utf8");
  if (sigBuf.length !== expBuf.length) return false;
  return crypto.timingSafeEqual(sigBuf, expBuf);
}

/**
 * Idempotent entitlement activation strictly called AFTER cryptographic webhook verification.
 * Preserves Lifetime immunity: monthly/yearly events or expiry jobs can never downgrade a LIFETIME user.
 */
export async function applyVerifiedPaymentEvent(params: {
  eventId: string;
  provider: "stripe" | "safepay";
  eventType: "PAYMENT_SUCCEEDED" | "PAYMENT_FAILED" | "REFUNDED" | "SUBSCRIPTION_CANCELLED";
  firebaseUid: string;
  planCode: PlanCode;
  amountCents: number;
  currency: string;
  providerRef: string;
}) {
  const { eventId, provider, eventType, firebaseUid, planCode, amountCents, currency, providerRef } = params;
  const plan = PLAN_CATALOG[planCode];
  if (!firebaseUid || !plan) {
    throw new Error("Invalid firebaseUid or planCode in verified webhook event.");
  }

  const txRef = db.collection("payments").doc(`${provider}_${eventId}`);
  const subRef = db.collection("subscriptions").doc(firebaseUid);
  const entRef = db.collection("entitlements").doc(firebaseUid);

  await db.runTransaction(async (tx) => {
    // 1. Idempotency check
    const existingEvent = await tx.get(txRef);
    if (existingEvent.exists) {
      return;
    }

    const existingSub = await tx.get(subRef);
    const currentIsLifetime =
      existingSub.exists &&
      (existingSub.data()?.isLifetime === true || existingSub.data()?.planCode === "LIFETIME");

    // Record immutable audit/transaction log
    tx.set(txRef, {
      eventId,
      provider,
      eventType,
      firebaseUid,
      planCode,
      amountCents,
      currency,
      providerRef,
      verifiedAt: FieldValue.serverTimestamp(),
    });

    if (eventType === "PAYMENT_SUCCEEDED") {
      const now = Date.now();
      const isLifetime = planCode === "LIFETIME" || currentIsLifetime;
      const expiresAtMillis = isLifetime
        ? null
        : now + (plan.durationDays ?? 30) * 24 * 60 * 60 * 1000;

      tx.set(
        subRef,
        {
          planCode: isLifetime ? "LIFETIME" : planCode,
          status: isLifetime ? "LIFETIME_ACTIVE" : "ACTIVE",
          isLifetime,
          purchasedAtMillis: now,
          expiresAtMillis,
          usageLimit: isLifetime ? PLAN_CATALOG.LIFETIME.usageLimit : plan.usageLimit,
          maxDevices: isLifetime ? PLAN_CATALOG.LIFETIME.maxDevices : plan.maxDevices,
          provider,
          lastProviderRef: providerRef,
          updatedAt: FieldValue.serverTimestamp(),
        },
        { merge: true }
      );

      tx.set(
        entRef,
        {
          tier: isLifetime ? "LIFETIME" : planCode,
          planCode: isLifetime ? "LIFETIME" : planCode,
          premiumThemesUnlocked: true,
          unlockedThemeIds: ALL_PREMIUM_THEMES,
          usageLimit: isLifetime ? PLAN_CATALOG.LIFETIME.usageLimit : plan.usageLimit,
          maxDevices: isLifetime ? PLAN_CATALOG.LIFETIME.maxDevices : plan.maxDevices,
          updatedAt: FieldValue.serverTimestamp(),
        },
        { merge: true }
      );
      return;
    }

    // Never downgrade a LIFETIME user due to recurring event failure or cancellation
    if (currentIsLifetime && eventType !== "REFUNDED") {
      return;
    }

    if (eventType === "REFUNDED" || eventType === "SUBSCRIPTION_CANCELLED") {
      tx.set(
        subRef,
        {
          planCode: "NONE",
          status: eventType === "REFUNDED" ? "REVOKED" : "CANCELLED",
          isLifetime: false,
          expiresAtMillis: Date.now(),
          usageLimit: null,
          maxDevices: 1,
          updatedAt: FieldValue.serverTimestamp(),
        },
        { merge: true }
      );
      tx.set(
        entRef,
        {
          tier: "NONE",
          planCode: "NONE",
          premiumThemesUnlocked: false,
          unlockedThemeIds: [],
          usageLimit: null,
          maxDevices: 1,
          updatedAt: FieldValue.serverTimestamp(),
        },
        { merge: true }
      );
    } else if (eventType === "PAYMENT_FAILED") {
      tx.set(
        subRef,
        {
          status: "PAST_DUE",
          updatedAt: FieldValue.serverTimestamp(),
        },
        { merge: true }
      );
    }
  });
}

/**
 * Scheduled daily expiry job contract (never touches isLifetime === true / planCode === "LIFETIME").
 */
export async function expireElapsedSubscriptions(nowMillis = Date.now()) {
  const snap = await db
    .collection("subscriptions")
    .where("isLifetime", "==", false)
    .where("status", "==", "ACTIVE")
    .where("expiresAtMillis", "<=", nowMillis)
    .limit(500)
    .get();

  const batch = db.batch();
  for (const doc of snap.docs) {
    const data = doc.data();
    if (data.isLifetime === true || data.planCode === "LIFETIME") continue;
    const uid = doc.id;
    batch.set(
      doc.ref,
      {
        planCode: "NONE",
        status: "EXPIRED",
        usageLimit: null,
        maxDevices: 1,
        updatedAt: FieldValue.serverTimestamp(),
      },
      { merge: true }
    );
    batch.set(
      db.collection("entitlements").doc(uid),
      {
        tier: "NONE",
        planCode: "NONE",
        premiumThemesUnlocked: false,
        unlockedThemeIds: [],
        usageLimit: null,
        maxDevices: 1,
        updatedAt: FieldValue.serverTimestamp(),
      },
      { merge: true }
    );
  }
  await batch.commit();
}
