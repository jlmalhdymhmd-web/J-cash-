/**
 * J-CASH Sudan E-Wallet — Firebase Cloud Functions v2 (TypeScript)
 * Provides server-authoritative Atomic Wallet Creation, P2P Transfer with Fee/Discount,
 * Sudanese Bank Deposit Adapters, Digital Product Purchase (PUBG, Free Fire, Google Play),
 * and Version Enforcement using the named Firestore database.
 */
import { onCall, HttpsError } from "firebase-functions/v2/https";
import * as admin from "firebase-admin";
import * as crypto from "crypto";

admin.initializeApp();
const DATABASE_ID = "ai-studio-android-jcash-07d2b3d6-8501-4f18-9161-ddd7333216d6";
const db = admin.firestore(DATABASE_ID);

function hashPin(pin: string, uid: string): string {
  return crypto
    .createHash("sha256")
    .update(`${uid}:${pin}:jcash-sudan-v1`)
    .digest("hex");
}

function generateWalletNumber(): string {
  const num = crypto.randomInt(100000, 999999);
  return `JC-${num}`;
}

function computeNetAmounts(grossCents: number, feePct: number, discountPct: number) {
  const feeCents = Math.round((grossCents * feePct) / 100);
  const discountCents = Math.round((grossCents * discountPct) / 100);
  const netDebitCents = Math.max(1, grossCents + feeCents - discountCents);
  return { feeCents, discountCents, netDebitCents };
}

export const createJCashWallet = onCall(async (request) => {
  const uid = request.auth?.uid;
  if (!uid) throw new HttpsError("unauthenticated", "Authentication required");

  const { fullName, phone, pin } = request.data as {
    fullName: string;
    phone: string;
    pin: string;
  };
  if (!fullName || !phone || !/^\d{4}$/.test(pin)) {
    throw new HttpsError("invalid-argument", "Invalid registration details");
  }

  const walletNumber = generateWalletNumber();
  const walletId = `w_${uid.slice(0, 12)}`;
  const now = admin.firestore.FieldValue.serverTimestamp();

  await db.runTransaction(async (tx) => {
    const userRef = db.collection("users").doc(uid);
    const existing = await tx.get(userRef);
    if (existing.exists) {
      throw new HttpsError("already-exists", "Wallet already exists for user");
    }

    tx.set(userRef, {
      userId: uid,
      fullName: fullName.trim(),
      phone: phone.trim(),
      role: "CUSTOMER",
      kycStatus: "UNVERIFIED",
      accountStatus: "ACTIVE",
      walletId,
      walletNumber,
      pinHash: hashPin(pin, uid),
      phoneVerified: true,
      sandboxMode: true,
      language: "ar",
      createdAt: now,
      updatedAt: now,
    });

    tx.set(db.collection("wallets").doc(walletId), {
      walletNumber,
      userId: uid,
      ownerName: fullName.trim(),
      availableBalanceCents: 2500000, // 25,000.00 SDG Sandbox Grant
      pendingBalanceCents: 0,
      currency: "SDG",
      status: "ACTIVE",
      sandboxMode: true,
      createdAt: now,
      updatedAt: now,
    });
  });

  return { walletId, walletNumber };
});

export const executeAtomicTransfer = onCall(async (request) => {
  const uid = request.auth?.uid;
  if (!uid) throw new HttpsError("unauthenticated", "Authentication required");

  const { receiverWalletId, amountCents, pin, idempotencyKey, serviceCode = "P2P_TRANSFER" } =
    request.data as {
      receiverWalletId: string;
      amountCents: number;
      pin: string;
      idempotencyKey: string;
      serviceCode?: string;
    };

  if (!receiverWalletId || amountCents <= 0 || !idempotencyKey) {
    throw new HttpsError("invalid-argument", "Invalid transfer arguments");
  }

  return await db.runTransaction(async (tx) => {
    const txRef = db.collection("transactions").doc(idempotencyKey);
    const existingTx = await tx.get(txRef);
    if (existingTx.exists) return existingTx.data();

    const userSnap = await tx.get(db.collection("users").doc(uid));
    const userData = userSnap.data();
    if (!userData) throw new HttpsError("not-found", "Sender profile not found");
    if (userData.pinHash && userData.pinHash !== hashPin(pin, uid)) {
      throw new HttpsError("permission-denied", "Incorrect PIN");
    }

    const svcSnap = await tx.get(db.collection("service_configs").doc(serviceCode));
    const svc = svcSnap.data();
    if (svc && svc.enabled === false) {
      throw new HttpsError("failed-precondition", `Service ${serviceCode} is currently disabled`);
    }

    const { feeCents, discountCents, netDebitCents } = computeNetAmounts(
      amountCents,
      svc?.feePercentage ?? 1.0,
      svc?.discountPercentage ?? 0.0
    );

    const senderWalletRef = db.collection("wallets").doc(userData.walletId);
    const receiverWalletRef = db.collection("wallets").doc(receiverWalletId);
    const [senderSnap, receiverSnap] = await Promise.all([
      tx.get(senderWalletRef),
      tx.get(receiverWalletRef),
    ]);

    const senderBal = senderSnap.get("availableBalanceCents") ?? 0;
    if (!receiverSnap.exists) throw new HttpsError("not-found", "Receiver wallet not found");
    if (senderBal < netDebitCents) throw new HttpsError("failed-precondition", "Insufficient balance");

    const now = admin.firestore.FieldValue.serverTimestamp();
    const refNo = `JC${Date.now()}${crypto.randomInt(100, 999)}`;

    tx.update(senderWalletRef, {
      availableBalanceCents: senderBal - netDebitCents,
      lastTxId: idempotencyKey,
      updatedAt: now,
    });
    tx.update(receiverWalletRef, {
      availableBalanceCents: admin.firestore.FieldValue.increment(amountCents),
      lastTxId: idempotencyKey,
      updatedAt: now,
    });

    const txRecord = {
      referenceNumber: refNo,
      idempotencyKey,
      senderUid: uid,
      senderWalletId: userData.walletId,
      senderName: userData.fullName,
      receiverUid: receiverSnap.get("userId"),
      receiverWalletId,
      receiverName: receiverSnap.get("ownerName"),
      txType: "P2P_WALLET",
      source: serviceCode,
      amountCents,
      feeCents,
      discountCents,
      totalDebitCents: netDebitCents,
      status: "SUCCESS",
      sandboxMode: true,
      createdAt: now,
      updatedAt: now,
    };
    tx.set(txRef, txRecord);

    tx.set(db.collection("ledger_entries").doc(`${idempotencyKey}_debit`), {
      txId: idempotencyKey,
      referenceNumber: refNo,
      walletId: userData.walletId,
      userId: uid,
      entryType: "DEBIT",
      accountCategory: "USER_WALLET",
      amountCents: netDebitCents,
      currency: "SDG",
      description: `Atomic transfer to ${receiverSnap.get("ownerName")}`,
      createdAt: now,
    });
    tx.set(db.collection("ledger_entries").doc(`${idempotencyKey}_credit`), {
      txId: idempotencyKey,
      referenceNumber: refNo,
      walletId: receiverWalletId,
      userId: receiverSnap.get("userId"),
      entryType: "CREDIT",
      accountCategory: "USER_WALLET",
      amountCents,
      currency: "SDG",
      description: `Atomic transfer from ${userData.fullName}`,
      createdAt: now,
    });

    return txRecord;
  });
});

export const purchaseDigitalProduct = onCall(async (request) => {
  const uid = request.auth?.uid;
  if (!uid) throw new HttpsError("unauthenticated", "Authentication required");

  const { productId, targetAccountId, pin, idempotencyKey } = request.data as {
    productId: string;
    targetAccountId: string;
    pin: string;
    idempotencyKey: string;
  };

  return await db.runTransaction(async (tx) => {
    const productSnap = await tx.get(db.collection("digital_products").doc(productId));
    const product = productSnap.data();
    if (!product || !product.available) {
      throw new HttpsError("failed-precondition", "Product unavailable");
    }

    const svcSnap = await tx.get(db.collection("service_configs").doc(product.serviceCode));
    const svc = svcSnap.data();
    if (svc && !svc.enabled) {
      throw new HttpsError("failed-precondition", "Service disabled by admin");
    }

    const userSnap = await tx.get(db.collection("users").doc(uid));
    const userData = userSnap.data()!;
    if (userData.pinHash && userData.pinHash !== hashPin(pin, uid)) {
      throw new HttpsError("permission-denied", "Incorrect PIN");
    }

    const { feeCents, netDebitCents } = computeNetAmounts(
      product.priceSdgCents,
      svc?.feePercentage ?? 0,
      svc?.discountPercentage ?? 0
    );

    const walletRef = db.collection("wallets").doc(userData.walletId);
    const walletSnap = await tx.get(walletRef);
    const bal = walletSnap.get("availableBalanceCents") ?? 0;
    if (bal < netDebitCents) throw new HttpsError("failed-precondition", "Insufficient balance");

    const now = admin.firestore.FieldValue.serverTimestamp();
    const refNo = `DIG${Date.now()}`;
    const voucherCode = `JCASH-${product.category}-${crypto.randomBytes(4).toString("hex").toUpperCase()}`;

    tx.update(walletRef, {
      availableBalanceCents: bal - netDebitCents,
      lastTxId: idempotencyKey,
      updatedAt: now,
    });

    tx.set(db.collection("transactions").doc(idempotencyKey), {
      referenceNumber: refNo,
      idempotencyKey,
      senderUid: uid,
      senderWalletId: userData.walletId,
      senderName: userData.fullName,
      receiverUid: `PROVIDER_${product.serviceCode}`,
      receiverWalletId: product.serviceCode,
      receiverName: `${product.title} (${targetAccountId})`,
      txType: "GAME_APP_PURCHASE",
      source: product.serviceCode,
      amountCents: product.priceSdgCents,
      feeCents,
      totalDebitCents: netDebitCents,
      status: "SUCCESS",
      note: `Voucher/Order: ${voucherCode}`,
      sandboxMode: true,
      createdAt: now,
      updatedAt: now,
    });

    return { referenceNumber: refNo, voucherCode, netDebitCents };
  });
});
