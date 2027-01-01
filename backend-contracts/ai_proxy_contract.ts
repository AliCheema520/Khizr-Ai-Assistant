/**
 * KHIZR AI — Authenticated Backend AI Proxy & Credit Enforcement Reference Contract
 *
 * DEPLOYMENT STATUS: NOT DEPLOYED (reference architecture only).
 * - Do NOT activate new paid APIs or deploy until approved by the project owner.
 * - Payment provider selection & integration remain PENDING.
 * - Credit allowances for MONTHLY ($20), YEARLY ($90), and LIFETIME ($350) remain
 *   PENDING_APPROVAL — do NOT hardcode unapproved allowance numbers.
 * - Lifetime credit renewal policy remains PENDING_APPROVAL.
 *
 * Purpose:
 * 1. Keep ALL AI/external API credentials strictly inside Cloud Secret Manager / server env
 *    so the Android APK never requires API keys or repeated debug token entry.
 * 2. Read dynamic model IDs and feature flags from `/config/app_config` so changing models
 *    or pricing metadata does not require rebuilding the APK.
 * 3. Enforce Firebase Auth ID Token verification, active paid subscription status
 *    (NO free customer plan), Owner unlimited access (verified against `/config/owner`),
 *    and atomic server-side credit deduction before forwarding requests.
 */

export type KhizrPlanCode = "MONTHLY" | "YEARLY" | "LIFETIME";

export type KhizrCreditPolicyStatus = "PENDING_APPROVAL" | "CONFIGURED";

export interface KhizrApprovedPricing {
  monthlyUsdCents: 2000;
  yearlyUsdCents: 9000;
  lifetimeUsdCents: 35000;
  customerFreePlanEnabled: false;
  paymentIntegrationStatus: "PENDING";
  lifetimeCreditRenewalPolicy: "PENDING_APPROVAL";
  creditAllowances: {
    MONTHLY: number | null;
    YEARLY: number | null;
    LIFETIME: number | null;
  };
}

export const APPROVED_PRICING_CONFIG: KhizrApprovedPricing = {
  monthlyUsdCents: 2000,
  yearlyUsdCents: 9000,
  lifetimeUsdCents: 35000,
  customerFreePlanEnabled: false,
  paymentIntegrationStatus: "PENDING",
  lifetimeCreditRenewalPolicy: "PENDING_APPROVAL",
  creditAllowances: {
    MONTHLY: null, // PENDING_APPROVAL — do not invent
    YEARLY: null, // PENDING_APPROVAL — do not invent
    LIFETIME: null, // PENDING_APPROVAL — do not invent
  },
};

export type AiProxyErrorCode =
  | "UNAUTHENTICATED"
  | "SUBSCRIPTION_REQUIRED"
  | "SUBSCRIPTION_EXPIRED"
  | "CREDIT_ALLOWANCE_PENDING"
  | "CREDITS_EXHAUSTED"
  | "RATE_LIMITED"
  | "UPSTREAM_UNAVAILABLE";

export interface AiProxyDecision {
  allowed: boolean;
  isOwner: boolean;
  unlimitedCredits: boolean;
  errorCode?: AiProxyErrorCode;
  message?: string;
}

/**
 * Pure policy evaluation helper (mirrors server middleware behavior):
 * - Owner (verified strictly via `/config/owner.ownerUid === decodedToken.uid`) always gets
 *   unlimited internal credits and no expiry.
 * - Non-owner customers require an active paid plan (no free customer plan).
 * - When credit allowances are not yet approved/configured (`null`), block silent guessing.
 * - When remaining balance is <= 0, pause AI cleanly with `CREDITS_EXHAUSTED`.
 */
export function evaluateAiProxyAccess(params: {
  authenticatedUid: string | null;
  ownerUidFromConfig: string | null;
  planCode: string | null;
  status: string | null;
  isLifetime: boolean;
  expiresAtMillis: number | null;
  creditBalance: number | null;
  creditAllowanceConfigured: boolean;
  nowMillis: number;
}): AiProxyDecision {
  const {
    authenticatedUid,
    ownerUidFromConfig,
    planCode,
    status,
    isLifetime,
    expiresAtMillis,
    creditBalance,
    creditAllowanceConfigured,
    nowMillis,
  } = params;

  if (!authenticatedUid) {
    return {
      allowed: false,
      isOwner: false,
      unlimitedCredits: false,
      errorCode: "UNAUTHENTICATED",
      message: "Sign in with Google to use KHIZR AI.",
    };
  }

  // Server-only Owner verification via `/config/owner`
  if (ownerUidFromConfig && authenticatedUid === ownerUidFromConfig) {
    return {
      allowed: true,
      isOwner: true,
      unlimitedCredits: true,
    };
  }

  const upperPlan = (planCode || "NONE").toUpperCase();
  const upperStatus = (status || "SUBSCRIPTION_REQUIRED").toUpperCase();

  if (
    upperPlan === "NONE" ||
    upperPlan === "FREE" ||
    upperStatus === "SUBSCRIPTION_REQUIRED"
  ) {
    return {
      allowed: false,
      isOwner: false,
      unlimitedCredits: false,
      errorCode: "SUBSCRIPTION_REQUIRED",
      message:
        "An active paid KHIZR plan (Monthly $20, Yearly $90, or Lifetime $350) is required.",
    };
  }

  const isRevoked = upperStatus === "REVOKED";
  const isBlockedStatus =
    upperStatus === "EXPIRED" ||
    upperStatus === "CANCELLED" ||
    upperStatus === "CANCELED";
  const isPastExpiry =
    !isLifetime &&
    upperPlan !== "LIFETIME" &&
    expiresAtMillis !== null &&
    expiresAtMillis <= nowMillis;

  if (isRevoked || (!isLifetime && (isBlockedStatus || isPastExpiry))) {
    return {
      allowed: false,
      isOwner: false,
      unlimitedCredits: false,
      errorCode: "SUBSCRIPTION_EXPIRED",
      message: "Your subscription is expired or inactive. Renew to resume AI.",
    };
  }

  if (!creditAllowanceConfigured || creditBalance === null) {
    return {
      allowed: false,
      isOwner: false,
      unlimitedCredits: false,
      errorCode: "CREDIT_ALLOWANCE_PENDING",
      message:
        "Credit allowance configuration is pending owner approval on the server.",
    };
  }

  if (creditBalance <= 0) {
    return {
      allowed: false,
      isOwner: false,
      unlimitedCredits: false,
      errorCode: "CREDITS_EXHAUSTED",
      message: "AI paused: credits exhausted. Add a top-up or wait for renewal.",
    };
  }

  return {
    allowed: true,
    isOwner: false,
    unlimitedCredits: false,
  };
}
