const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_uid_1";
const BOB_UID = "bob_uid_2";
const ADMIN_UID = "admin_uid_0";
const ALICE_WALLET = "wallet_alice_1";
const BOB_WALLET = "wallet_bob_2";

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
  if (testEnv) await testEnv.cleanup();
});

beforeEach(async () => {
  if (testEnv) await testEnv.clearFirestore();
});

test("Unauthenticated users cannot read or write wallets, users, or transactions", async () => {
  const unauth = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauth.collection("wallets").get());
  await assertFails(unauth.collection("users").doc(ALICE_UID).get());
  await assertFails(unauth.collection("transactions").get());
  await assertFails(unauth.collection("ledger_entries").get());
});

test("User profile creation, strict isolation, and shadow update rejection", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 2000);

  // Valid Kotlin-aligned user profile creation (no `id` field)
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      fullName: "أحمد محمد عثمان",
      phone: "+249912345678",
      email: "ahmed@example.com",
      role: "CUSTOMER",
      kycStatus: "UNVERIFIED",
      accountStatus: "ACTIVE",
      walletId: ALICE_WALLET,
      walletNumber: "JC-SD-100001",
      pinHash: "sha256_hash_demo",
      phoneVerified: true,
      sandboxMode: true,
      language: "ar",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Role escalation on create must fail
  await assertFails(
    bobDb.collection("users").doc(BOB_UID).set({
      userId: BOB_UID,
      fullName: "Bob Escalator",
      phone: "+249911111111",
      role: "ADMIN",
      kycStatus: "UNVERIFIED",
      accountStatus: "ACTIVE",
      walletId: BOB_WALLET,
      walletNumber: "JC-SD-100002",
      phoneVerified: true,
      sandboxMode: true,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Cross-user read & update must fail
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).update({
      fullName: "Hijacked",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Shadow update adding role escalation must fail
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      role: "ADMIN",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Valid partial update of profile settings succeeds
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      language: "en",
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Wallets: owner isolation, no cross-user balance read, and atomic double-entry P2P transfer", async () => {
  const now = new Date(Date.now() - 5000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("wallets").doc(ALICE_WALLET).set({
      walletNumber: "JC-SD-100001",
      userId: ALICE_UID,
      ownerName: "أحمد محمد",
      availableBalanceCents: 2500000,
      pendingBalanceCents: 0,
      currency: "SDG",
      status: "ACTIVE",
      sandboxMode: true,
      createdAt: now,
      updatedAt: now,
    });
    await db.collection("wallets").doc(BOB_WALLET).set({
      walletNumber: "JC-SD-100002",
      userId: BOB_UID,
      ownerName: "سارة علي",
      availableBalanceCents: 1000000,
      pendingBalanceCents: 0,
      currency: "SDG",
      status: "ACTIVE",
      sandboxMode: true,
      createdAt: now,
      updatedAt: now,
    });
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();

  // Alice cannot read Bob's wallet balance directly
  await assertFails(aliceDb.collection("wallets").doc(BOB_WALLET).get());
  // Unfiltered wallets list query fails
  await assertFails(aliceDb.collection("wallets").get());
  // Owner-filtered query succeeds
  await assertSucceeds(
    aliceDb.collection("wallets").where("userId", "==", ALICE_UID).get()
  );

  // Alice cannot credit Bob's wallet outside an atomic transaction
  await assertFails(
    aliceDb.collection("wallets").doc(BOB_WALLET).update({
      availableBalanceCents: 1500000,
      lastTxId: "fake_tx_1",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Atomic batch: debit Alice, credit Bob, create Transaction + 3 Double-Entry Ledger rows
  const txId = "tx_atomic_001";
  const txTime = new Date(Date.now() - 1000);
  const batch = aliceDb.batch();
  batch.update(aliceDb.collection("wallets").doc(ALICE_WALLET), {
    availableBalanceCents: 1995000,
    lastTxId: txId,
    updatedAt: txTime,
  });
  batch.update(aliceDb.collection("wallets").doc(BOB_WALLET), {
    availableBalanceCents: 1500000,
    lastTxId: txId,
    updatedAt: txTime,
  });
  batch.set(aliceDb.collection("transactions").doc(txId), {
    referenceNumber: "JC20261130001",
    idempotencyKey: "idem_001",
    senderUid: ALICE_UID,
    senderWalletId: ALICE_WALLET,
    senderName: "أحمد محمد",
    receiverUid: BOB_UID,
    receiverWalletId: BOB_WALLET,
    receiverName: "سارة علي",
    txType: "P2P_WALLET",
    source: "JCASH_WALLET",
    amountCents: 500000,
    feeCents: 5000,
    totalDebitCents: 505000,
    status: "SUCCESS",
    note: "تحويل تجريبي",
    sandboxMode: true,
    createdAt: txTime,
    updatedAt: txTime,
  });
  batch.set(aliceDb.collection("ledger_entries").doc(`${txId}_debit`), {
    txId,
    referenceNumber: "JC20261130001",
    walletId: ALICE_WALLET,
    userId: ALICE_UID,
    entryType: "DEBIT",
    accountCategory: "USER_WALLET",
    amountCents: 505000,
    currency: "SDG",
    description: "P2P Transfer Debit",
    createdAt: txTime,
  });
  batch.set(aliceDb.collection("ledger_entries").doc(`${txId}_credit`), {
    txId,
    referenceNumber: "JC20261130001",
    walletId: BOB_WALLET,
    userId: BOB_UID,
    entryType: "CREDIT",
    accountCategory: "USER_WALLET",
    amountCents: 500000,
    currency: "SDG",
    description: "P2P Transfer Credit",
    createdAt: txTime,
  });
  batch.set(aliceDb.collection("ledger_entries").doc(`${txId}_fee`), {
    txId,
    referenceNumber: "JC20261130001",
    walletId: "SYSTEM_TREASURY",
    userId: "SYSTEM_TREASURY",
    entryType: "CREDIT",
    accountCategory: "FEE_REVENUE",
    amountCents: 5000,
    currency: "SDG",
    description: "Transfer Fee Revenue",
    createdAt: txTime,
  });

  await assertSucceeds(batch.commit());

  // Ledger entries are immutable
  await assertFails(
    aliceDb.collection("ledger_entries").doc(`${txId}_debit`).update({
      amountCents: 100,
    })
  );
  await assertFails(
    aliceDb.collection("ledger_entries").doc(`${txId}_debit`).delete()
  );
});

test("Agents, Telecom, Support Tickets, and Admin RBAC enforcement", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 1000);

  // Agent application starts as PENDING
  await assertSucceeds(
    aliceDb.collection("agents").doc("agent_alice").set({
      userId: ALICE_UID,
      agentCode: "AG-KRT-101",
      businessName: "مركز النيل للخدمات",
      city: "الخرطوم",
      tier: "STANDARD",
      kycVerified: false,
      commissionRateBps: 50,
      floatBalanceCents: 0,
      totalCommissionCents: 0,
      status: "PENDING",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Non-admin cannot self-approve agent status
  await assertFails(
    aliceDb.collection("agents").doc("agent_alice").update({
      status: "APPROVED",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Admin can approve agent
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("admins").doc(ADMIN_UID).set({
      uid: ADMIN_UID,
      email: "mr7853026@gmail.com",
      role: "ADMIN",
      active: true,
      createdAt: now,
    });
  });

  const adminDb = testEnv.authenticatedContext(ADMIN_UID, {
    email: "mr7853026@gmail.com",
    email_verified: true,
  }).firestore();

  await assertSucceeds(
    adminDb.collection("agents").doc("agent_alice").update({
      status: "APPROVED",
      kycVerified: true,
      tier: "CERTIFIED",
      updatedAt: new Date(Date.now() - 200),
    })
  );

  // Telecom order creation & isolation
  await assertSucceeds(
    aliceDb.collection("telecom_services").doc("tel_1").set({
      userId: ALICE_UID,
      provider: "ZAIN",
      serviceType: "AIRTIME",
      phoneNumber: "+249912345678",
      bundleName: "رصيد زين 1000 ج.س",
      amountCents: 100000,
      feeCents: 0,
      referenceNumber: "TEL-001",
      adapterMode: "SANDBOX",
      status: "SUCCESS",
      createdAt: now,
    })
  );
  await assertFails(bobDb.collection("telecom_services").doc("tel_1").get());

  // Unverified email spoofing admin must fail
  const spoofedAdminDb = testEnv.authenticatedContext("spoof_uid", {
    email: "mr7853026@gmail.com",
    email_verified: false,
  }).firestore();
  await assertFails(
    spoofedAdminDb.collection("system_settings").doc("global").set({
      p2pFeeBps: 100,
      minP2pFeeCents: 500,
      maxSingleTxCents: 50000000,
      sandboxEnabled: true,
      maintenanceMode: false,
      updatedAt: now,
    })
  );
});

test("Profile avatar update, Service Configs, Digital Products, and Game/App purchase rules", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const adminDb = testEnv.authenticatedContext(ADMIN_UID, {
    email: "mr7853026@gmail.com",
    email_verified: true,
  }).firestore();
  const now = new Date(Date.now() - 2000);

  // Alice creates profile and updates compressed avatarBase64
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      fullName: "أحمد محمد عثمان",
      phone: "+249912345678",
      role: "CUSTOMER",
      kycStatus: "UNVERIFIED",
      accountStatus: "ACTIVE",
      walletId: ALICE_WALLET,
      walletNumber: "JC-849201",
      pinHash: "sha256_hash_demo",
      phoneVerified: true,
      sandboxMode: true,
      language: "ar",
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      avatarBase64: "dGVzdF9hdmF0YXJfYmFzZTY0",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Non-admin cannot create or modify service_configs or digital_products
  await assertFails(
    aliceDb.collection("service_configs").doc("PUBG_MOBILE").set({
      serviceCode: "PUBG_MOBILE",
      serviceName: "PUBG Mobile UC",
      category: "GAMES",
      enabled: true,
      feePercentage: 0,
      discountPercentage: 2,
      minVersionRequired: "1.0.0",
      updatedAt: now,
    })
  );
  await assertFails(
    aliceDb.collection("digital_products").doc("pubg_60_uc").set({
      productId: "pubg_60_uc",
      providerProductId: "PUBG_UC_60",
      serviceCode: "PUBG_MOBILE",
      title: "PUBG Mobile 60 UC",
      category: "PUBG",
      priceSdgCents: 190000,
      available: true,
      updatedAt: now,
    })
  );

  // Admin can manage service_configs and digital_products; signed-in user can read them
  await assertSucceeds(
    adminDb.collection("service_configs").doc("PUBG_MOBILE").set({
      serviceCode: "PUBG_MOBILE",
      serviceName: "PUBG Mobile UC",
      category: "GAMES",
      enabled: true,
      feePercentage: 0,
      discountPercentage: 5,
      minVersionRequired: "1.0.0",
      updatedAt: now,
    })
  );
  await assertSucceeds(
    adminDb.collection("digital_products").doc("pubg_60_uc").set({
      productId: "pubg_60_uc",
      providerProductId: "PUBG_UC_60",
      serviceCode: "PUBG_MOBILE",
      title: "PUBG Mobile 60 UC",
      category: "PUBG",
      priceSdgCents: 190000,
      available: true,
      updatedAt: now,
    })
  );
  await assertSucceeds(aliceDb.collection("service_configs").get());
  await assertSucceeds(aliceDb.collection("digital_products").get());

  // GAME_APP_PURCHASE transaction with discountCents and GAMES notification succeeds
  await assertSucceeds(
    aliceDb.collection("transactions").doc("tx_game_001").set({
      referenceNumber: "DIG2026113001",
      idempotencyKey: "idem_game_001",
      senderUid: ALICE_UID,
      senderWalletId: ALICE_WALLET,
      senderName: "أحمد محمد عثمان",
      receiverUid: "PROVIDER_PUBG_MOBILE",
      receiverWalletId: "PUBG_MOBILE",
      receiverName: "PUBG Mobile 60 UC (512345678)",
      txType: "GAME_APP_PURCHASE",
      source: "PUBG_MOBILE",
      amountCents: 190000,
      feeCents: 0,
      discountCents: 9500,
      totalDebitCents: 180500,
      status: "SUCCESS",
      note: "Voucher: JCASH-PUBG-99A1",
      sandboxMode: true,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    aliceDb.collection("notifications").doc("notif_game_001").set({
      userId: ALICE_UID,
      title: "تم شراء PUBG Mobile 60 UC",
      body: "كود الشحن: JCASH-PUBG-99A1",
      category: "GAMES",
      referenceId: "tx_game_001",
      read: false,
      createdAt: now,
    })
  );
});
