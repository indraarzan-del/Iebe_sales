const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_retail_123";
const ALICE_AUTH = { email: "indraarzan@gmail.com", email_verified: true };
const BOB_UID = "bob_retail_456";
const BOB_AUTH = { email: "unregistered@gmail.com", email_verified: true };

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

function pastDate(msAgo = 2000) {
  return new Date(Date.now() - msAgo);
}

function futureDate(msAhead = 60000) {
  return new Date(Date.now() + msAhead);
}

function makeStorePayload(uid, overrides = {}) {
  const now = pastDate(5000);
  return {
    userId: uid,
    channel: "RAMAYANA",
    name: "R100 Cirebon",
    spgName: "Siti Rahma",
    city: "Cirebon",
    initialStock: 120,
    initialStockRegular: 80,
    initialStockNew: 40,
    targetRevenue: 50000000,
    targetQty: 300,
    active: true,
    createdAt: now,
    updatedAt: now,
    ...overrides,
  };
}

function makeDailyEntry(uid, overrides = {}) {
  const now = pastDate(5000);
  return {
    userId: uid,
    channel: "RAMAYANA",
    storeId: "store_depok",
    storeName: "Ramayana Depok",
    spgName: "Siti Rahma",
    dateKey: "2026-12-24",
    year: 2026,
    monthIndex: 12,
    qty: 1,
    unitPrice: 250000,
    discountLabel: "50+20%",
    discountAmount: 150000,
    productCategory: "SP",
    stockBucket: "REGULAR",
    revenue: 100000,
    status: "ACTUAL",
    note: "Weekend ramai",
    createdAt: now,
    updatedAt: now,
    ...overrides,
  };
}

test("Unauthenticated user cannot access stores or daily_sales", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("stores").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("daily_sales").get());
});

test("Stores outlet CRUD: owner allowed, cross-user denied, validation enforced", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, ALICE_AUTH).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID, BOB_AUTH).firestore();

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("stores")
      .doc("store_depok")
      .set(makeStorePayload(ALICE_UID))
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("stores").get()
  );

  // Cross-user isolation
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("stores").get()
  );
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("stores")
      .doc("store_depok")
      .delete()
  );

  // Reject invalid channel, missing active, or extra id field
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("stores")
      .doc("store_bad")
      .set(makeStorePayload(ALICE_UID, { channel: "LAIN" }))
  );
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("stores")
      .doc("store_id")
      .set(makeStorePayload(ALICE_UID, { id: "store_id" }))
  );

  // Update SPG name, split initial stock & active status
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("stores")
      .doc("store_depok")
      .update({
        spgName: "Rina Wulandari",
        initialStockRegular: 100,
        initialStockNew: 50,
        initialStock: 150,
        active: false,
        updatedAt: pastDate(500),
      })
  );

  // Reject negative split initial stock
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("stores")
      .doc("store_bad_reg")
      .set(makeStorePayload(ALICE_UID, { initialStockRegular: -10 }))
  );
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("stores")
      .doc("store_bad_new")
      .set(makeStorePayload(ALICE_UID, { initialStockNew: -5 }))
  );

  // Reject future timestamp
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("stores")
      .doc("store_future")
      .set(makeStorePayload(ALICE_UID, { createdAt: futureDate(), updatedAt: futureDate() }))
  );

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("stores")
      .doc("store_depok")
      .delete()
  );
});

test("Per-store SPG daily sales entries: create, update, legacy compatibility, and isolation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, ALICE_AUTH).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID, BOB_AUTH).firestore();

  // With storeId, storeName, spgName
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("daily_sales")
      .doc("entry_spg_1")
      .set(makeDailyEntry(ALICE_UID))
  );

  // Legacy entry without storeId/storeName/spgName still valid
  const now = pastDate(3000);
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("daily_sales")
      .doc("entry_legacy")
      .set({
        userId: ALICE_UID,
        channel: "MATAHARI",
        dateKey: "2026-12-23",
        year: 2026,
        monthIndex: 12,
        qty: 50,
        revenue: 9000000,
        status: "ACTUAL",
        createdAt: now,
        updatedAt: now,
      })
  );

  // Cross-user read/write blocked
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("daily_sales").get()
  );

  // Reject shadow ghost field
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("daily_sales")
      .doc("entry_ghost")
      .set(makeDailyEntry(ALICE_UID, { approved: true }))
  );

  // Reject negative discountAmount
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("daily_sales")
      .doc("entry_bad_disc")
      .set(makeDailyEntry(ALICE_UID, { discountAmount: -1000 }))
  );

  // Reject invalid productCategory and invalid stockBucket
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("daily_sales")
      .doc("entry_bad_cat")
      .set(makeDailyEntry(ALICE_UID, { productCategory: "UNKNOWN" }))
  );
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("daily_sales")
      .doc("entry_bad_bucket")
      .set(makeDailyEntry(ALICE_UID, { stockBucket: "OLD_OTHER" }))
  );

  // Reject negative initialStock
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("stores")
      .doc("store_bad_stock")
      .set(makeStorePayload(ALICE_UID, { initialStock: -5 }))
  );

  // Update store, spgName, unitPrice, discountLabel, discountAmount, productCategory, stockBucket, and net revenue
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("daily_sales")
      .doc("entry_spg_1")
      .update({
        spgName: "Dewi Lestari",
        qty: 2,
        unitPrice: 250000,
        discountLabel: "10+20%",
        discountAmount: 140000,
        productCategory: "NEW_PRODUCT",
        stockBucket: "NEW",
        revenue: 360000,
        updatedAt: pastDate(500),
      })
  );

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("daily_sales")
      .doc("entry_spg_1")
      .delete()
  );
});

test("Stock movements CRUD: warehouse receipt, transfer, return, validation, and isolation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, ALICE_AUTH).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID, BOB_AUTH).firestore();
  const now = pastDate(4000);

  const validMove = {
    userId: ALICE_UID,
    storeId: "store_depok",
    storeName: "Ramayana Depok",
    channel: "RAMAYANA",
    dateKey: "2026-12-24",
    year: 2026,
    monthIndex: 12,
    type: "IN_NEW",
    qty: 50,
    note: "SJ Gudang #102",
    createdAt: now,
    updatedAt: now,
  };

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("stock_movements")
      .doc("mov_1")
      .set(validMove)
  );

  // Transfer out with counterpart and stockBucket
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("stock_movements")
      .doc("mov_2")
      .set({
        ...validMove,
        type: "TRANSFER_OUT",
        stockBucket: "NEW",
        qty: 10,
        counterpartStoreId: "store_matahari",
        counterpartStoreName: "MATAHARI",
      })
  );

  // Reject invalid stockBucket on stock_movements
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("stock_movements")
      .doc("mov_bad_bucket")
      .set({ ...validMove, type: "TRANSFER_OUT", stockBucket: "UNKNOWN" })
  );

  // Return to HO old item
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("stock_movements")
      .doc("mov_3")
      .set({
        ...validMove,
        type: "RETURN_OLD",
        qty: 5,
      })
  );

  // Reject invalid type and zero qty
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("stock_movements")
      .doc("mov_bad_type")
      .set({ ...validMove, type: "ADJUST" })
  );
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("stock_movements")
      .doc("mov_zero")
      .set({ ...validMove, qty: 0 })
  );

  // Cross-user isolation
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("stock_movements").get()
  );

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("stock_movements")
      .doc("mov_1")
      .delete()
  );
});

test("RBAC Owner & SPG: invites, read-only dashboard, SPG allowed creates, denied edits/returns/spoofing", async () => {
  const OWNER_UID = "owner_indra_001";
  const OWNER_EMAIL = "indraarzan@gmail.com";
  const SPG_UID = "spg_siti_002";
  const SPG_EMAIL = "spg1@gmail.com";
  const STRANGER_UID = "stranger_999";

  const ownerDb = testEnv
    .authenticatedContext(OWNER_UID, { email: OWNER_EMAIL, email_verified: true })
    .firestore();
  const spgDb = testEnv
    .authenticatedContext(SPG_UID, { email: SPG_EMAIL, email_verified: true })
    .firestore();
  const spgUnverifiedDb = testEnv
    .authenticatedContext(SPG_UID, { email: SPG_EMAIL, email_verified: false })
    .firestore();
  const strangerDb = testEnv
    .authenticatedContext(STRANGER_UID, { email: "other@gmail.com", email_verified: true })
    .firestore();

  const now = pastDate(5000);

  // Owner creates profile with spgEmails and ownerEmail
  await assertSucceeds(
    ownerDb.collection("users").doc(OWNER_UID).set({
      userId: OWNER_UID,
      storeName: "KasirKu Pusat",
      displayName: "Indra",
      ownerEmail: OWNER_EMAIL,
      spgEmails: [SPG_EMAIL],
      dailyTarget: 10000000,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Owner creates invite doc
  await assertSucceeds(
    ownerDb.collection("spg_invites").doc(`${OWNER_UID}_spg1`).set({
      ownerUid: OWNER_UID,
      ownerEmail: OWNER_EMAIL,
      spgEmail: SPG_EMAIL,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Owner seeds store & monthly sheet
  await assertSucceeds(
    ownerDb.collection("users").doc(OWNER_UID).collection("stores").doc("store_r1")
      .set(makeStorePayload(OWNER_UID))
  );
  await assertSucceeds(
    ownerDb.collection("users").doc(OWNER_UID).collection("monthly_sheets").doc("RAMAYANA_12")
      .set({
        userId: OWNER_UID,
        channel: "RAMAYANA",
        monthIndex: 12,
        monthName: "DESEMBER",
        qty2024: 10, rev2024: 1000000,
        qty2025: 12, rev2025: 1200000,
        qty2026: 15, rev2026: 1500000,
        qty2027: 0, rev2027: 0,
        createdAt: now,
        updatedAt: now,
      })
  );

  // Assigned SPG can query their own invite
  await assertSucceeds(
    spgDb.collection("spg_invites").where("spgEmail", "==", SPG_EMAIL).get()
  );

  // Assigned SPG can read owner's profile, stores, daily_sales, stock_movements (NOT monthly_sheets dashboard)
  await assertSucceeds(spgDb.collection("users").doc(OWNER_UID).get());
  await assertSucceeds(spgDb.collection("users").doc(OWNER_UID).collection("stores").get());
  await assertFails(spgDb.collection("users").doc(OWNER_UID).collection("monthly_sheets").get());
  await assertSucceeds(spgDb.collection("users").doc(OWNER_UID).collection("daily_sales").get());
  await assertSucceeds(spgDb.collection("users").doc(OWNER_UID).collection("stock_movements").get());

  // Assigned SPG can create daily_sales with matching submittedByEmail
  await assertSucceeds(
    spgDb.collection("users").doc(OWNER_UID).collection("daily_sales").doc("spg_sale_1")
      .set(makeDailyEntry(OWNER_UID, { submittedByEmail: SPG_EMAIL }))
  );

  // Assigned SPG CANNOT spoof another user's email
  await assertFails(
    spgDb.collection("users").doc(OWNER_UID).collection("daily_sales").doc("spg_sale_spoof")
      .set(makeDailyEntry(OWNER_UID, { submittedByEmail: OWNER_EMAIL }))
  );

  // Assigned SPG can create receipt & transfer movements
  const baseMove = {
    userId: OWNER_UID,
    storeId: "store_r1",
    storeName: "R100 Cirebon",
    channel: "RAMAYANA",
    dateKey: "2026-12-24",
    year: 2026,
    monthIndex: 12,
    qty: 10,
    note: "[SJ-GD-2612-001]",
    submittedByEmail: SPG_EMAIL,
    createdAt: now,
    updatedAt: now,
  };
  await assertSucceeds(
    spgDb.collection("users").doc(OWNER_UID).collection("stock_movements").doc("spg_in_new")
      .set({ ...baseMove, type: "IN_NEW" })
  );
  await assertSucceeds(
    spgDb.collection("users").doc(OWNER_UID).collection("stock_movements").doc("spg_in_reg")
      .set({ ...baseMove, type: "IN_REGULAR" })
  );
  await assertSucceeds(
    spgDb.collection("users").doc(OWNER_UID).collection("stock_movements").doc("spg_tr_out")
      .set({ ...baseMove, type: "TRANSFER_OUT", counterpartStoreId: "s2", counterpartStoreName: "R101" })
  );
  await assertSucceeds(
    spgDb.collection("users").doc(OWNER_UID).collection("stock_movements").doc("spg_tr_in")
      .set({ ...baseMove, type: "TRANSFER_IN", counterpartStoreId: "s2", counterpartStoreName: "R101" })
  );

  // Assigned SPG DENIED creating RETURN_NEW or RETURN_OLD
  await assertFails(
    spgDb.collection("users").doc(OWNER_UID).collection("stock_movements").doc("spg_ret_new")
      .set({ ...baseMove, type: "RETURN_NEW" })
  );
  await assertFails(
    spgDb.collection("users").doc(OWNER_UID).collection("stock_movements").doc("spg_ret_old")
      .set({ ...baseMove, type: "RETURN_OLD" })
  );

  // Assigned SPG DENIED spoofing submittedByEmail on stock_movements
  await assertFails(
    spgDb.collection("users").doc(OWNER_UID).collection("stock_movements").doc("spg_mov_spoof")
      .set({ ...baseMove, type: "IN_NEW", submittedByEmail: OWNER_EMAIL })
  );

  // Assigned SPG DENIED updating/deleting daily_sales or stock_movements
  await assertFails(
    spgDb.collection("users").doc(OWNER_UID).collection("daily_sales").doc("spg_sale_1")
      .update({ qty: 99, updatedAt: pastDate(500) })
  );
  await assertFails(
    spgDb.collection("users").doc(OWNER_UID).collection("daily_sales").doc("spg_sale_1").delete()
  );
  await assertFails(
    spgDb.collection("users").doc(OWNER_UID).collection("stock_movements").doc("spg_in_new")
      .update({ qty: 99, updatedAt: pastDate(500) })
  );
  await assertFails(
    spgDb.collection("users").doc(OWNER_UID).collection("stock_movements").doc("spg_in_new").delete()
  );

  // Assigned SPG DENIED editing user profile, stores, or monthly_sheets
  await assertFails(
    spgDb.collection("users").doc(OWNER_UID).update({ dailyTarget: 1, updatedAt: pastDate(500) })
  );
  await assertFails(
    spgDb.collection("users").doc(OWNER_UID).update({ spgEmails: [], updatedAt: pastDate(500) })
  );
  await assertFails(
    spgDb.collection("users").doc(OWNER_UID).collection("stores").doc("store_r1")
      .update({ name: "Hacked", updatedAt: pastDate(500) })
  );
  await assertFails(
    spgDb.collection("users").doc(OWNER_UID).collection("stores").doc("store_spg")
      .set(makeStorePayload(OWNER_UID))
  );
  await assertFails(
    spgDb.collection("users").doc(OWNER_UID).collection("monthly_sheets").doc("RAMAYANA_12")
      .update({ qty2026: 999, updatedAt: pastDate(500) })
  );

  // Assigned SPG DENIED forging invite for ownerUid
  await assertFails(
    spgDb.collection("spg_invites").doc("forged_invite").set({
      ownerUid: OWNER_UID,
      ownerEmail: OWNER_EMAIL,
      spgEmail: "evil@gmail.com",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Unverified email & unassigned stranger DENIED access to owner workspace
  await assertFails(spgUnverifiedDb.collection("users").doc(OWNER_UID).get());
  await assertFails(spgUnverifiedDb.collection("users").doc(OWNER_UID).collection("stores").get());
  await assertFails(
    spgUnverifiedDb.collection("users").doc(OWNER_UID).collection("daily_sales").doc("unv_1")
      .set(makeDailyEntry(OWNER_UID))
  );
  await assertFails(strangerDb.collection("users").doc(OWNER_UID).get());
  await assertFails(strangerDb.collection("users").doc(OWNER_UID).collection("stores").get());
  await assertFails(
    strangerDb.collection("users").doc(OWNER_UID).collection("daily_sales").doc("str_1")
      .set(makeDailyEntry(OWNER_UID))
  );
  await assertFails(
    strangerDb.collection("spg_invites").where("spgEmail", "==", SPG_EMAIL).get()
  );

  // Unregistered stranger CANNOT create their own workspace or fake invites
  await assertFails(
    strangerDb.collection("users").doc(STRANGER_UID).set({
      userId: STRANGER_UID,
      storeName: "Toko Ilegal",
      ownerEmail: "other@gmail.com",
      spgEmails: [],
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(
    strangerDb.collection("spg_invites").doc("fake_stranger_invite").set({
      ownerUid: STRANGER_UID,
      ownerEmail: "other@gmail.com",
      spgEmail: "friend@gmail.com",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Owner CAN create return, edit & delete SPG's entries
  await assertSucceeds(
    ownerDb.collection("users").doc(OWNER_UID).collection("stock_movements").doc("owner_ret")
      .set({ ...baseMove, type: "RETURN_OLD", submittedByEmail: OWNER_EMAIL })
  );
  await assertSucceeds(
    ownerDb.collection("users").doc(OWNER_UID).collection("daily_sales").doc("spg_sale_1")
      .update({ qty: 5, updatedAt: pastDate(500) })
  );
  await assertSucceeds(
    ownerDb.collection("users").doc(OWNER_UID).collection("daily_sales").doc("spg_sale_1").delete()
  );
});

test("Store-locked SPG (R100): can read/write only R100, cannot read/list/write R101 or other stores", async () => {
  const OWNER_UID = "owner_indra_100";
  const OWNER_EMAIL = "indraarzan@gmail.com";
  const SPG_R100_UID = "spg_r100_uid";
  const SPG_R100_EMAIL = "spg.r100@gmail.com";
  const SPG_ALL_UID = "spg_all_uid";
  const SPG_ALL_EMAIL = "spg.all@gmail.com";

  const ownerDb = testEnv
    .authenticatedContext(OWNER_UID, { email: OWNER_EMAIL, email_verified: true })
    .firestore();
  const r100Db = testEnv
    .authenticatedContext(SPG_R100_UID, { email: SPG_R100_EMAIL, email_verified: true })
    .firestore();
  const allDb = testEnv
    .authenticatedContext(SPG_ALL_UID, { email: SPG_ALL_EMAIL, email_verified: true })
    .firestore();

  const now = pastDate(5000);

  // Owner creates profile mapping spg.r100@gmail.com -> R100 while keeping spg.all@gmail.com unrestricted
  await assertSucceeds(
    ownerDb.collection("users").doc(OWNER_UID).set({
      userId: OWNER_UID,
      storeName: "IE-BE Sales",
      displayName: "Indra",
      ownerEmail: OWNER_EMAIL,
      spgEmails: [SPG_R100_EMAIL, SPG_ALL_EMAIL],
      spgStoreMap: {
        [SPG_R100_EMAIL]: "R100",
      },
      dailyTarget: 0,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Owner creates spg_invites with assignedStoreId = R100 and rejects invalid ID format
  await assertSucceeds(
    ownerDb.collection("spg_invites").doc("invite_r100").set({
      ownerUid: OWNER_UID,
      ownerEmail: OWNER_EMAIL,
      spgEmail: SPG_R100_EMAIL,
      assignedStoreId: "R100",
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(
    ownerDb.collection("spg_invites").doc("invite_bad_store").set({
      ownerUid: OWNER_UID,
      ownerEmail: OWNER_EMAIL,
      spgEmail: SPG_R100_EMAIL,
      assignedStoreId: "R100/bad",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Owner creates stores R100 and R101
  await assertSucceeds(
    ownerDb.collection("users").doc(OWNER_UID).collection("stores").doc("R100")
      .set(makeStorePayload(OWNER_UID, { name: "R100" }))
  );
  await assertSucceeds(
    ownerDb.collection("users").doc(OWNER_UID).collection("stores").doc("R101")
      .set(makeStorePayload(OWNER_UID, { name: "R101" }))
  );

  // Owner creates daily_sales & stock_movements for R100, R101, and legacy (no storeId)
  await assertSucceeds(
    ownerDb.collection("users").doc(OWNER_UID).collection("daily_sales").doc("sale_r100")
      .set(makeDailyEntry(OWNER_UID, { storeId: "R100", storeName: "R100" }))
  );
  await assertSucceeds(
    ownerDb.collection("users").doc(OWNER_UID).collection("daily_sales").doc("sale_r101")
      .set(makeDailyEntry(OWNER_UID, { storeId: "R101", storeName: "R101" }))
  );
  await assertSucceeds(
    ownerDb.collection("users").doc(OWNER_UID).collection("daily_sales").doc("sale_legacy")
      .set({
        userId: OWNER_UID,
        channel: "RAMAYANA",
        dateKey: "2026-12-24",
        year: 2026,
        monthIndex: 12,
        qty: 1,
        revenue: 100000,
        status: "ACTUAL",
        createdAt: now,
        updatedAt: now,
      })
  );

  const baseMov = {
    userId: OWNER_UID,
    channel: "RAMAYANA",
    dateKey: "2026-12-24",
    year: 2026,
    monthIndex: 12,
    type: "IN_NEW",
    qty: 10,
    note: "[SJ-1]",
    createdAt: now,
    updatedAt: now,
  };
  await assertSucceeds(
    ownerDb.collection("users").doc(OWNER_UID).collection("stock_movements").doc("mov_r100")
      .set({ ...baseMov, storeId: "R100", storeName: "R100" })
  );
  await assertSucceeds(
    ownerDb.collection("users").doc(OWNER_UID).collection("stock_movements").doc("mov_r101")
      .set({ ...baseMov, storeId: "R101", storeName: "R101" })
  );

  // Store-locked SPG (R100) CAN read its own invite, profile, and store R100
  await assertSucceeds(r100Db.collection("spg_invites").where("spgEmail", "==", SPG_R100_EMAIL).get());
  await assertSucceeds(r100Db.collection("users").doc(OWNER_UID).get());
  await assertSucceeds(r100Db.collection("users").doc(OWNER_UID).collection("stores").doc("R100").get());

  // Store-locked SPG (R100) CANNOT read store R101 or list all stores
  await assertFails(r100Db.collection("users").doc(OWNER_UID).collection("stores").doc("R101").get());
  await assertFails(r100Db.collection("users").doc(OWNER_UID).collection("stores").get());

  // Store-locked SPG (R100) daily_sales: scoped read/create allowed, other/unfiltered denied
  await assertSucceeds(r100Db.collection("users").doc(OWNER_UID).collection("daily_sales").doc("sale_r100").get());
  await assertSucceeds(
    r100Db.collection("users").doc(OWNER_UID).collection("daily_sales").where("storeId", "==", "R100").get()
  );
  await assertFails(r100Db.collection("users").doc(OWNER_UID).collection("daily_sales").get());
  await assertFails(
    r100Db.collection("users").doc(OWNER_UID).collection("daily_sales").where("storeId", "==", "R101").get()
  );
  await assertFails(r100Db.collection("users").doc(OWNER_UID).collection("daily_sales").doc("sale_r101").get());
  await assertFails(r100Db.collection("users").doc(OWNER_UID).collection("daily_sales").doc("sale_legacy").get());
  await assertSucceeds(
    r100Db.collection("users").doc(OWNER_UID).collection("daily_sales").doc("r100_new_sale")
      .set(makeDailyEntry(OWNER_UID, { storeId: "R100", storeName: "R100", submittedByEmail: SPG_R100_EMAIL }))
  );
  await assertFails(
    r100Db.collection("users").doc(OWNER_UID).collection("daily_sales").doc("r101_forged_sale")
      .set(makeDailyEntry(OWNER_UID, { storeId: "R101", storeName: "R101", submittedByEmail: SPG_R100_EMAIL }))
  );

  // Store-locked SPG (R100) stock_movements: scoped read/create allowed, other/unfiltered denied
  await assertSucceeds(r100Db.collection("users").doc(OWNER_UID).collection("stock_movements").doc("mov_r100").get());
  await assertSucceeds(
    r100Db.collection("users").doc(OWNER_UID).collection("stock_movements").where("storeId", "==", "R100").get()
  );
  await assertFails(r100Db.collection("users").doc(OWNER_UID).collection("stock_movements").get());
  await assertFails(r100Db.collection("users").doc(OWNER_UID).collection("stock_movements").doc("mov_r101").get());
  await assertSucceeds(
    r100Db.collection("users").doc(OWNER_UID).collection("stock_movements").doc("r100_new_mov")
      .set({ ...baseMov, storeId: "R100", storeName: "R100", submittedByEmail: SPG_R100_EMAIL })
  );
  await assertFails(
    r100Db.collection("users").doc(OWNER_UID).collection("stock_movements").doc("r101_forged_mov")
      .set({ ...baseMov, storeId: "R101", storeName: "R101", submittedByEmail: SPG_R100_EMAIL })
  );

  // Unrestricted SPG (not in spgStoreMap) retains full list access across stores
  await assertSucceeds(allDb.collection("users").doc(OWNER_UID).collection("stores").get());
  await assertSucceeds(allDb.collection("users").doc(OWNER_UID).collection("daily_sales").get());
  await assertSucceeds(allDb.collection("users").doc(OWNER_UID).collection("stock_movements").get());
  await assertFails(allDb.collection("users").doc(OWNER_UID).collection("monthly_sheets").get());
});

test("Multi-store SPV/SPG can access and write to multiple mapped stores only", async () => {
  const OWNER_UID = "owner_indra_multi";
  const OWNER_EMAIL = "indraarzan@gmail.com";
  const SPV_UID = "spv-multi-uid";
  const SPV_EMAIL = "spv.multi@gmail.com";
  const LEGACY_SPG_UID = "spg-legacy-uid";
  const LEGACY_SPG_EMAIL = "spg.legacy@gmail.com";

  const ownerDb = testEnv
    .authenticatedContext(OWNER_UID, { email: OWNER_EMAIL, email_verified: true })
    .firestore();
  const spvDb = testEnv
    .authenticatedContext(SPV_UID, { email: SPV_EMAIL, email_verified: true })
    .firestore();
  const legacyDb = testEnv
    .authenticatedContext(LEGACY_SPG_UID, { email: LEGACY_SPG_EMAIL, email_verified: true })
    .firestore();

  const now = pastDate(5000);

  // Owner maps SPV to [R100, R21] (array) and legacy SPG to "R100" (string)
  await assertSucceeds(
    ownerDb.collection("users").doc(OWNER_UID).set({
      userId: OWNER_UID,
      storeName: "IE-BE Sales",
      displayName: "Indra",
      ownerEmail: OWNER_EMAIL,
      spgEmails: [SPV_EMAIL, LEGACY_SPG_EMAIL],
      spgStoreMap: {
        [SPV_EMAIL]: ["R100", "R21"],
        [LEGACY_SPG_EMAIL]: "R100",
      },
      dailyTarget: 0,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Valid assignedStoreIds invite succeeds; >30 IDs fails
  await assertSucceeds(
    ownerDb.collection("spg_invites").doc("invite_spv_multi").set({
      ownerUid: OWNER_UID,
      ownerEmail: OWNER_EMAIL,
      spgEmail: SPV_EMAIL,
      assignedStoreId: "R100",
      assignedStoreIds: ["R100", "R21"],
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(
    ownerDb.collection("spg_invites").doc("invite_spv_too_many").set({
      ownerUid: OWNER_UID,
      ownerEmail: OWNER_EMAIL,
      spgEmail: SPV_EMAIL,
      assignedStoreId: "S1",
      assignedStoreIds: Array.from({ length: 31 }, (_, i) => `S${i + 1}`),
      createdAt: now,
      updatedAt: now,
    })
  );

  // Seed R100, R21, R101 stores and sample daily_sales + stock_movements
  for (const id of ["R100", "R21", "R101"]) {
    await assertSucceeds(
      ownerDb.collection("users").doc(OWNER_UID).collection("stores").doc(id)
        .set(makeStorePayload(OWNER_UID, { name: id }))
    );
    await assertSucceeds(
      ownerDb.collection("users").doc(OWNER_UID).collection("daily_sales").doc(`sale_${id}`)
        .set(makeDailyEntry(OWNER_UID, { storeId: id, storeName: id }))
    );
    await assertSucceeds(
      ownerDb.collection("users").doc(OWNER_UID).collection("stock_movements").doc(`mov_${id}`)
        .set({
          userId: OWNER_UID,
          storeId: id,
          storeName: id,
          channel: "RAMAYANA",
          dateKey: "2026-12-24",
          year: 2026,
          monthIndex: 12,
          type: "IN_NEW",
          qty: 5,
          note: "[SJ-M]",
          createdAt: now,
          updatedAt: now,
        })
    );
  }

  // SPV can get R100 and R21 stores, cannot get R101 or list all stores
  await assertSucceeds(spvDb.collection("users").doc(OWNER_UID).collection("stores").doc("R100").get());
  await assertSucceeds(spvDb.collection("users").doc(OWNER_UID).collection("stores").doc("R21").get());
  await assertFails(spvDb.collection("users").doc(OWNER_UID).collection("stores").doc("R101").get());
  await assertFails(spvDb.collection("users").doc(OWNER_UID).collection("stores").get());

  // SPV can query daily_sales and stock_movements with whereIn(["R100", "R21"])
  await assertSucceeds(
    spvDb.collection("users").doc(OWNER_UID).collection("daily_sales")
      .where("storeId", "in", ["R100", "R21"]).get()
  );
  await assertSucceeds(
    spvDb.collection("users").doc(OWNER_UID).collection("stock_movements")
      .where("storeId", "in", ["R100", "R21"]).get()
  );

  // SPV CANNOT run unfiltered queries or include unauthorized store R101
  await assertFails(spvDb.collection("users").doc(OWNER_UID).collection("daily_sales").get());
  await assertFails(
    spvDb.collection("users").doc(OWNER_UID).collection("daily_sales")
      .where("storeId", "in", ["R100", "R101"]).get()
  );
  await assertFails(spvDb.collection("users").doc(OWNER_UID).collection("daily_sales").doc("sale_R101").get());
  await assertFails(spvDb.collection("users").doc(OWNER_UID).collection("stock_movements").doc("mov_R101").get());

  // SPV CAN create daily_sales and stock_movements for both R100 and R21, CANNOT for R101
  await assertSucceeds(
    spvDb.collection("users").doc(OWNER_UID).collection("daily_sales").doc("spv_sale_r100")
      .set(makeDailyEntry(OWNER_UID, { storeId: "R100", storeName: "R100", submittedByEmail: SPV_EMAIL }))
  );
  await assertSucceeds(
    spvDb.collection("users").doc(OWNER_UID).collection("daily_sales").doc("spv_sale_r21")
      .set(makeDailyEntry(OWNER_UID, { storeId: "R21", storeName: "R21", submittedByEmail: SPV_EMAIL }))
  );
  await assertFails(
    spvDb.collection("users").doc(OWNER_UID).collection("daily_sales").doc("spv_sale_r101")
      .set(makeDailyEntry(OWNER_UID, { storeId: "R101", storeName: "R101", submittedByEmail: SPV_EMAIL }))
  );
  await assertSucceeds(
    spvDb.collection("users").doc(OWNER_UID).collection("stock_movements").doc("spv_mov_r21")
      .set({
        userId: OWNER_UID,
        storeId: "R21",
        storeName: "R21",
        channel: "RAMAYANA",
        dateKey: "2026-12-24",
        year: 2026,
        monthIndex: 12,
        type: "TRANSFER_IN",
        qty: 3,
        counterpartStoreId: "R100",
        counterpartStoreName: "R100",
        note: "[SJ-M2]",
        submittedByEmail: SPV_EMAIL,
        createdAt: now,
        updatedAt: now,
      })
  );
  await assertFails(
    spvDb.collection("users").doc(OWNER_UID).collection("stock_movements").doc("spv_mov_r101")
      .set({
        userId: OWNER_UID,
        storeId: "R101",
        storeName: "R101",
        channel: "RAMAYANA",
        dateKey: "2026-12-24",
        year: 2026,
        monthIndex: 12,
        type: "IN_NEW",
        qty: 3,
        note: "[SJ-BAD]",
        submittedByEmail: SPV_EMAIL,
        createdAt: now,
        updatedAt: now,
      })
  );

  // Legacy single-string SPG mapping continues to work identically
  await assertSucceeds(legacyDb.collection("users").doc(OWNER_UID).collection("stores").doc("R100").get());
  await assertFails(legacyDb.collection("users").doc(OWNER_UID).collection("stores").doc("R21").get());
  await assertSucceeds(
    legacyDb.collection("users").doc(OWNER_UID).collection("daily_sales").where("storeId", "==", "R100").get()
  );
  await assertFails(
    legacyDb.collection("users").doc(OWNER_UID).collection("daily_sales").where("storeId", "in", ["R100", "R21"]).get()
  );
});

test("GUDANG role: allowed Mutasi & Retur only, denied warehouse receipts & daily_sales, default SPG preserved", async () => {
  const OWNER_UID = "owner_indra_gudang";
  const OWNER_EMAIL = "indraarzan@gmail.com";
  const GUDANG_UID = "gudang_user_001";
  const GUDANG_EMAIL = "gudang@gmail.com";
  const GUDANG_LOCKED_UID = "gudang_locked_002";
  const GUDANG_LOCKED_EMAIL = "gudang.r100@gmail.com";
  const DEFAULT_SPG_UID = "default_spg_003";
  const DEFAULT_SPG_EMAIL = "spg.default@gmail.com";

  const ownerDb = testEnv
    .authenticatedContext(OWNER_UID, { email: OWNER_EMAIL, email_verified: true })
    .firestore();
  const gudangDb = testEnv
    .authenticatedContext(GUDANG_UID, { email: GUDANG_EMAIL, email_verified: true })
    .firestore();
  const gudangLockedDb = testEnv
    .authenticatedContext(GUDANG_LOCKED_UID, { email: GUDANG_LOCKED_EMAIL, email_verified: true })
    .firestore();
  const defaultSpgDb = testEnv
    .authenticatedContext(DEFAULT_SPG_UID, { email: DEFAULT_SPG_EMAIL, email_verified: true })
    .firestore();

  const now = pastDate(5000);

  // Owner configures spgRoleMap with GUDANG roles while omitting DEFAULT_SPG_EMAIL (defaults to SPG)
  await assertSucceeds(
    ownerDb.collection("users").doc(OWNER_UID).set({
      userId: OWNER_UID,
      storeName: "IE-BE Sales",
      displayName: "Indra",
      ownerEmail: OWNER_EMAIL,
      spgEmails: [GUDANG_EMAIL, GUDANG_LOCKED_EMAIL, DEFAULT_SPG_EMAIL],
      spgStoreMap: {
        [GUDANG_LOCKED_EMAIL]: ["R100"],
      },
      spgRoleMap: {
        [GUDANG_EMAIL]: "GUDANG",
        [GUDANG_LOCKED_EMAIL]: "GUDANG",
      },
      dailyTarget: 0,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Valid GUDANG invite succeeds; invalid role rejected
  await assertSucceeds(
    ownerDb.collection("spg_invites").doc("invite_gudang").set({
      ownerUid: OWNER_UID,
      ownerEmail: OWNER_EMAIL,
      spgEmail: GUDANG_EMAIL,
      assignedStoreId: "",
      assignedStoreIds: [],
      role: "GUDANG",
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(
    ownerDb.collection("spg_invites").doc("invite_bad_role").set({
      ownerUid: OWNER_UID,
      ownerEmail: OWNER_EMAIL,
      spgEmail: GUDANG_EMAIL,
      role: "ADMIN",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Seed stores, daily_sales, and monthly_sheets
  for (const id of ["R100", "R101"]) {
    await assertSucceeds(
      ownerDb.collection("users").doc(OWNER_UID).collection("stores").doc(id)
        .set(makeStorePayload(OWNER_UID, { name: id }))
    );
    await assertSucceeds(
      ownerDb.collection("users").doc(OWNER_UID).collection("daily_sales").doc(`sale_${id}`)
        .set(makeDailyEntry(OWNER_UID, { storeId: id, storeName: id }))
    );
  }
  await assertSucceeds(
    ownerDb.collection("users").doc(OWNER_UID).collection("monthly_sheets").doc("RAMAYANA_12")
      .set({
        userId: OWNER_UID,
        channel: "RAMAYANA",
        monthIndex: 12,
        monthName: "DESEMBER",
        qty2024: 10, rev2024: 1000000,
        qty2025: 12, rev2025: 1200000,
        qty2026: 15, rev2026: 1500000,
        qty2027: 0, rev2027: 0,
        createdAt: now,
        updatedAt: now,
      })
  );

  // Unrestricted GUDANG CAN read profile, stores, and stock_movements
  await assertSucceeds(gudangDb.collection("users").doc(OWNER_UID).get());
  await assertSucceeds(gudangDb.collection("users").doc(OWNER_UID).collection("stores").get());
  await assertSucceeds(gudangDb.collection("users").doc(OWNER_UID).collection("stock_movements").get());

  // GUDANG CANNOT read or create daily_sales or monthly_sheets
  await assertFails(gudangDb.collection("users").doc(OWNER_UID).collection("daily_sales").get());
  await assertFails(gudangDb.collection("users").doc(OWNER_UID).collection("daily_sales").doc("sale_R100").get());
  await assertFails(
    gudangDb.collection("users").doc(OWNER_UID).collection("daily_sales").doc("gudang_sale_denied")
      .set(makeDailyEntry(OWNER_UID, { storeId: "R100", storeName: "R100", submittedByEmail: GUDANG_EMAIL }))
  );
  await assertFails(gudangDb.collection("users").doc(OWNER_UID).collection("monthly_sheets").get());

  // GUDANG CAN create TRANSFER_OUT, TRANSFER_IN, RETURN_OLD, RETURN_NEW
  const baseGudangMove = {
    userId: OWNER_UID,
    storeId: "R100",
    storeName: "R100",
    channel: "RAMAYANA",
    dateKey: "2026-12-26",
    year: 2026,
    monthIndex: 12,
    qty: 5,
    note: "[SJ-GDG]",
    submittedByEmail: GUDANG_EMAIL,
    createdAt: now,
    updatedAt: now,
  };
  await assertSucceeds(
    gudangDb.collection("users").doc(OWNER_UID).collection("stock_movements").doc("gdg_tr_out")
      .set({ ...baseGudangMove, type: "TRANSFER_OUT", counterpartStoreId: "R101", counterpartStoreName: "R101" })
  );
  await assertSucceeds(
    gudangDb.collection("users").doc(OWNER_UID).collection("stock_movements").doc("gdg_tr_in")
      .set({ ...baseGudangMove, type: "TRANSFER_IN", counterpartStoreId: "R101", counterpartStoreName: "R101" })
  );
  await assertSucceeds(
    gudangDb.collection("users").doc(OWNER_UID).collection("stock_movements").doc("gdg_ret_old")
      .set({ ...baseGudangMove, type: "RETURN_OLD" })
  );
  await assertSucceeds(
    gudangDb.collection("users").doc(OWNER_UID).collection("stock_movements").doc("gdg_ret_new")
      .set({ ...baseGudangMove, type: "RETURN_NEW" })
  );

  // GUDANG CAN create IN_NEW and IN_REGULAR (Penerimaan dari Supplier)
  await assertSucceeds(
    gudangDb.collection("users").doc(OWNER_UID).collection("stock_movements").doc("gdg_in_new")
      .set({ ...baseGudangMove, type: "IN_NEW", productCategory: "NEW_PRODUCT", unitPrice: 150000, subtotal: 750000 })
  );
  await assertSucceeds(
    gudangDb.collection("users").doc(OWNER_UID).collection("stock_movements").doc("gdg_in_reg")
      .set({ ...baseGudangMove, type: "IN_REGULAR", productCategory: "SP", unitPrice: 100000, subtotal: 500000 })
  );
  // GUDANG CANNOT spoof submittedByEmail
  await assertFails(
    gudangDb.collection("users").doc(OWNER_UID).collection("stock_movements").doc("gdg_spoof")
      .set({ ...baseGudangMove, type: "RETURN_OLD", submittedByEmail: OWNER_EMAIL })
  );

  // Store-locked GUDANG (R100 only) can create Mutasi/Retur for R100, denied R101 & daily_sales
  await assertSucceeds(gudangLockedDb.collection("users").doc(OWNER_UID).collection("stores").doc("R100").get());
  await assertFails(gudangLockedDb.collection("users").doc(OWNER_UID).collection("stores").doc("R101").get());
  await assertFails(gudangLockedDb.collection("users").doc(OWNER_UID).collection("daily_sales").where("storeId", "==", "R100").get());
  await assertSucceeds(
    gudangLockedDb.collection("users").doc(OWNER_UID).collection("stock_movements").doc("gdgl_ret_r100")
      .set({ ...baseGudangMove, storeId: "R100", submittedByEmail: GUDANG_LOCKED_EMAIL, type: "RETURN_OLD" })
  );
  await assertFails(
    gudangLockedDb.collection("users").doc(OWNER_UID).collection("stock_movements").doc("gdgl_ret_r101")
      .set({ ...baseGudangMove, storeId: "R101", submittedByEmail: GUDANG_LOCKED_EMAIL, type: "RETURN_OLD" })
  );

  // Backward compatibility: SPG omitted from spgRoleMap still behaves as SPG
  await assertSucceeds(defaultSpgDb.collection("users").doc(OWNER_UID).collection("daily_sales").get());
  await assertSucceeds(
    defaultSpgDb.collection("users").doc(OWNER_UID).collection("daily_sales").doc("spg_def_sale")
      .set(makeDailyEntry(OWNER_UID, { storeId: "R100", storeName: "R100", submittedByEmail: DEFAULT_SPG_EMAIL }))
  );
  await assertSucceeds(
    defaultSpgDb.collection("users").doc(OWNER_UID).collection("stock_movements").doc("spg_def_in")
      .set({ ...baseGudangMove, submittedByEmail: DEFAULT_SPG_EMAIL, type: "IN_NEW" })
  );
  await assertFails(
    defaultSpgDb.collection("users").doc(OWNER_UID).collection("stock_movements").doc("spg_def_ret")
      .set({ ...baseGudangMove, submittedByEmail: DEFAULT_SPG_EMAIL, type: "RETURN_OLD" })
  );
});

test("Gudang initial stock & recalculation edits: owner can set/update gudangInitialStock & edit/delete movements, non-owner denied", async () => {
  const OWNER_UID = "owner_indra_stock";
  const OWNER_EMAIL = "indraarzan@gmail.com";
  const GUDANG_UID = "gudang_stock_001";
  const GUDANG_EMAIL = "gudang.stock@gmail.com";

  const ownerDb = testEnv
    .authenticatedContext(OWNER_UID, { email: OWNER_EMAIL, email_verified: true })
    .firestore();
  const gudangDb = testEnv
    .authenticatedContext(GUDANG_UID, { email: GUDANG_EMAIL, email_verified: true })
    .firestore();

  const now = pastDate(5000);

  await assertSucceeds(
    ownerDb.collection("users").doc(OWNER_UID).set({
      userId: OWNER_UID,
      storeName: "IE-BE Sales",
      ownerEmail: OWNER_EMAIL,
      spgEmails: [GUDANG_EMAIL],
      spgRoleMap: { [GUDANG_EMAIL]: "GUDANG" },
      gudangInitialStock: 500,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Owner updates gudangInitialStock
  await assertSucceeds(
    ownerDb.collection("users").doc(OWNER_UID).update({
      gudangInitialStock: 750,
      updatedAt: pastDate(500),
    })
  );

  // Reject negative or out-of-range gudangInitialStock
  await assertFails(
    ownerDb.collection("users").doc(OWNER_UID).update({
      gudangInitialStock: -10,
      updatedAt: pastDate(500),
    })
  );

  // Non-owner (GUDANG) can read gudangInitialStock on user doc, cannot modify it
  await assertSucceeds(gudangDb.collection("users").doc(OWNER_UID).get());
  await assertFails(
    gudangDb.collection("users").doc(OWNER_UID).update({
      gudangInitialStock: 999,
      updatedAt: pastDate(500),
    })
  );

  // Owner can edit and delete stock_movements for recalculation
  await assertSucceeds(
    ownerDb.collection("users").doc(OWNER_UID).collection("stock_movements").doc("ho_sup_1").set({
      userId: OWNER_UID,
      storeId: "HO",
      storeName: "Gudang HO (Pusat Distribusi)",
      channel: "RAMAYANA",
      dateKey: "2026-12-26",
      year: 2026,
      monthIndex: 12,
      type: "IN_NEW",
      stockBucket: "NEW",
      qty: 100,
      counterpartStoreId: "SUPPLIER",
      counterpartStoreName: "Pabrik Bandung",
      productCategory: "NEW_PRODUCT",
      unitPrice: 120000,
      subtotal: 12000000,
      note: "[SJ-SUP-2612-001]",
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    ownerDb.collection("users").doc(OWNER_UID).collection("stock_movements").doc("ho_sup_1").update({
      qty: 120,
      subtotal: 14400000,
      updatedAt: pastDate(500),
    })
  );
  await assertSucceeds(
    ownerDb.collection("users").doc(OWNER_UID).collection("stock_movements").doc("ho_sup_1").delete()
  );
});

test("SPG receipt confirmation workflow: PENDING creation, CONFIRMED/DISPUTED/REJECTED transitions, double-confirm block, and isolation", async () => {
  const OWNER_UID = "owner_indra_confirm";
  const OWNER_EMAIL = "indraarzan@gmail.com";
  const GUDANG_UID = "gudang_conf_001";
  const GUDANG_EMAIL = "gudang.conf@gmail.com";
  const SPG_R21_UID = "spg_r21_001";
  const SPG_R21_EMAIL = "spg.r21@gmail.com";
  const SPG_R100_UID = "spg_r100_002";
  const SPG_R100_EMAIL = "spg.r100@gmail.com";

  const ownerDb = testEnv
    .authenticatedContext(OWNER_UID, { email: OWNER_EMAIL, email_verified: true })
    .firestore();
  const gudangDb = testEnv
    .authenticatedContext(GUDANG_UID, { email: GUDANG_EMAIL, email_verified: true })
    .firestore();
  const spgR21Db = testEnv
    .authenticatedContext(SPG_R21_UID, { email: SPG_R21_EMAIL, email_verified: true })
    .firestore();
  const spgR100Db = testEnv
    .authenticatedContext(SPG_R100_UID, { email: SPG_R100_EMAIL, email_verified: true })
    .firestore();

  const now = pastDate(5000);

  await assertSucceeds(
    ownerDb.collection("users").doc(OWNER_UID).set({
      userId: OWNER_UID,
      storeName: "IE-BE Sales",
      ownerEmail: OWNER_EMAIL,
      spgEmails: [GUDANG_EMAIL, SPG_R21_EMAIL, SPG_R100_EMAIL],
      spgStoreMap: {
        [SPG_R21_EMAIL]: ["R21"],
        [SPG_R100_EMAIL]: ["R100"],
      },
      spgRoleMap: {
        [GUDANG_EMAIL]: "GUDANG",
        [SPG_R21_EMAIL]: "SPG",
        [SPG_R100_EMAIL]: "SPG",
      },
      gudangInitialStock: 200,
      createdAt: now,
      updatedAt: now,
    })
  );

  for (const id of ["R21", "R100"]) {
    await assertSucceeds(
      ownerDb.collection("users").doc(OWNER_UID).collection("stores").doc(id)
        .set(makeStorePayload(OWNER_UID, { name: id }))
    );
  }

  // Gudang creates PENDING inbound TRANSFER_IN for R21, R21 partial, R21 reject, and IN_NEW for R21
  const makePendingDoc = (id, overrides = {}) => ({
    userId: OWNER_UID,
    storeId: "R21",
    storeName: "R. 21 BEKASI",
    channel: "RAMAYANA",
    dateKey: "2026-12-26",
    year: 2026,
    monthIndex: 12,
    type: "TRANSFER_IN",
    stockBucket: "REGULAR",
    qty: 20,
    counterpartStoreId: "HO",
    counterpartStoreName: "Gudang HO (Pusat Distribusi)",
    productCategory: "SP",
    unitPrice: 150000,
    subtotal: 3000000,
    note: "SJ-PB-2612-001 · Kiriman rutin",
    status: "PENDING",
    quantitySent: 20,
    quantityReceived: 0,
    referenceNo: "SJ-PB-2612-001",
    sentBy: GUDANG_EMAIL,
    sentAt: now,
    pairedTransferOutId: `out_${id}`,
    submittedByEmail: GUDANG_EMAIL,
    createdAt: now,
    updatedAt: now,
    ...overrides,
  });

  await assertSucceeds(
    gudangDb.collection("users").doc(OWNER_UID).collection("stock_movements").doc("pend_confirm")
      .set(makePendingDoc("pend_confirm"))
  );
  await assertSucceeds(
    gudangDb.collection("users").doc(OWNER_UID).collection("stock_movements").doc("pend_dispute")
      .set(makePendingDoc("pend_dispute", { referenceNo: "SJ-PB-2612-002", qty: 15, quantitySent: 15 }))
  );
  await assertSucceeds(
    gudangDb.collection("users").doc(OWNER_UID).collection("stock_movements").doc("pend_reject")
      .set(makePendingDoc("pend_reject", { type: "IN_NEW", stockBucket: "NEW", referenceNo: "SJ-GD-2612-003", qty: 10, quantitySent: 10 }))
  );

  // Store-locked SPG for R100 CANNOT confirm R21's PENDING shipment
  await assertFails(
    spgR100Db.collection("users").doc(OWNER_UID).collection("stock_movements").doc("pend_confirm").update({
      status: "CONFIRMED",
      quantityReceived: 20,
      qty: 20,
      previousStock: 120,
      finalStock: 140,
      confirmedBy: SPG_R100_EMAIL,
      confirmedAt: pastDate(500),
      confirmationNote: "",
      updatedAt: pastDate(500),
    })
  );

  // GUDANG CANNOT confirm an SPG receipt
  await assertFails(
    gudangDb.collection("users").doc(OWNER_UID).collection("stock_movements").doc("pend_confirm").update({
      status: "CONFIRMED",
      quantityReceived: 20,
      qty: 20,
      previousStock: 120,
      finalStock: 140,
      confirmedBy: GUDANG_EMAIL,
      confirmedAt: pastDate(500),
      confirmationNote: "",
      updatedAt: pastDate(500),
    })
  );

  // Assigned SPG for R21 CANNOT spoof confirmedBy or confirm wrong qty on CONFIRMED
  await assertFails(
    spgR21Db.collection("users").doc(OWNER_UID).collection("stock_movements").doc("pend_confirm").update({
      status: "CONFIRMED",
      quantityReceived: 20,
      qty: 20,
      previousStock: 120,
      finalStock: 140,
      confirmedBy: OWNER_EMAIL,
      confirmedAt: pastDate(500),
      confirmationNote: "",
      updatedAt: pastDate(500),
    })
  );
  await assertFails(
    spgR21Db.collection("users").doc(OWNER_UID).collection("stock_movements").doc("pend_confirm").update({
      status: "CONFIRMED",
      quantityReceived: 18,
      qty: 18,
      previousStock: 120,
      finalStock: 138,
      confirmedBy: SPG_R21_EMAIL,
      confirmedAt: pastDate(500),
      confirmationNote: "",
      updatedAt: pastDate(500),
    })
  );

  // Assigned SPG for R21 CAN confirm full receipt (CONFIRMED)
  await assertSucceeds(
    spgR21Db.collection("users").doc(OWNER_UID).collection("stock_movements").doc("pend_confirm").update({
      status: "CONFIRMED",
      quantityReceived: 20,
      qty: 20,
      previousStock: 120,
      finalStock: 140,
      confirmedBy: SPG_R21_EMAIL,
      confirmedAt: pastDate(500),
      confirmationNote: "",
      updatedAt: pastDate(500),
    })
  );

  // Double-confirm prevention: once CONFIRMED, SPG CANNOT confirm or alter it again
  await assertFails(
    spgR21Db.collection("users").doc(OWNER_UID).collection("stock_movements").doc("pend_confirm").update({
      status: "DISPUTED",
      quantityReceived: 10,
      qty: 10,
      previousStock: 120,
      finalStock: 130,
      confirmedBy: SPG_R21_EMAIL,
      confirmedAt: pastDate(200),
      confirmationNote: "Ubah ulang",
      updatedAt: pastDate(200),
    })
  );

  // DISPUTED requires confirmationNote >= 3 chars
  await assertFails(
    spgR21Db.collection("users").doc(OWNER_UID).collection("stock_movements").doc("pend_dispute").update({
      status: "DISPUTED",
      quantityReceived: 12,
      qty: 12,
      previousStock: 140,
      finalStock: 152,
      confirmedBy: SPG_R21_EMAIL,
      confirmedAt: pastDate(500),
      confirmationNote: "",
      updatedAt: pastDate(500),
    })
  );
  await assertSucceeds(
    spgR21Db.collection("users").doc(OWNER_UID).collection("stock_movements").doc("pend_dispute").update({
      status: "DISPUTED",
      quantityReceived: 12,
      qty: 12,
      previousStock: 140,
      finalStock: 152,
      confirmedBy: SPG_R21_EMAIL,
      confirmedAt: pastDate(500),
      confirmationNote: "Kurang 3 pcs saat unboxing dus",
      updatedAt: pastDate(500),
    })
  );

  // REJECTED requires quantityReceived == 0, qty unchanged, and confirmationNote >= 3 chars
  await assertFails(
    spgR21Db.collection("users").doc(OWNER_UID).collection("stock_movements").doc("pend_reject").update({
      status: "REJECTED",
      quantityReceived: 0,
      qty: 10,
      previousStock: 152,
      finalStock: 152,
      confirmedBy: SPG_R21_EMAIL,
      confirmedAt: pastDate(500),
      confirmationNote: "no",
      updatedAt: pastDate(500),
    })
  );
  await assertSucceeds(
    spgR21Db.collection("users").doc(OWNER_UID).collection("stock_movements").doc("pend_reject").update({
      status: "REJECTED",
      quantityReceived: 0,
      qty: 10,
      previousStock: 152,
      finalStock: 152,
      confirmedBy: SPG_R21_EMAIL,
      confirmedAt: pastDate(500),
      confirmationNote: "Salah kirim ke cabang Bekasi, harusnya Cirebon",
      updatedAt: pastDate(500),
    })
  );
});

test("STOK_AWAL warehouse initial stock: Owner & GUDANG can create/update with qty >= 0 and sku, negative & SPG denied", async () => {
  const OWNER_UID = "owner_stok_awal";
  const OWNER_EMAIL = "indraarzan@gmail.com";
  const GUDANG_UID = "gudang_stok_awal";
  const GUDANG_EMAIL = "gudang.awal@gmail.com";
  const SPG_UID = "spg_stok_awal";
  const SPG_EMAIL = "spg.awal@gmail.com";

  const ownerDb = testEnv
    .authenticatedContext(OWNER_UID, { email: OWNER_EMAIL, email_verified: true })
    .firestore();
  const gudangDb = testEnv
    .authenticatedContext(GUDANG_UID, { email: GUDANG_EMAIL, email_verified: true })
    .firestore();
  const spgDb = testEnv
    .authenticatedContext(SPG_UID, { email: SPG_EMAIL, email_verified: true })
    .firestore();

  const now = pastDate(5000);

  await assertSucceeds(
    ownerDb.collection("users").doc(OWNER_UID).set({
      userId: OWNER_UID,
      storeName: "IE-BE Sales",
      ownerEmail: OWNER_EMAIL,
      spgEmails: [GUDANG_EMAIL, SPG_EMAIL],
      spgRoleMap: {
        [GUDANG_EMAIL]: "GUDANG",
        [SPG_EMAIL]: "SPG",
      },
      createdAt: now,
      updatedAt: now,
    })
  );

  const makeStokAwal = (email, overrides = {}) => ({
    userId: OWNER_UID,
    storeId: "HO",
    storeName: "Gudang HO (Pusat Distribusi)",
    channel: "RAMAYANA",
    dateKey: "2026-12-01",
    year: 2026,
    monthIndex: 12,
    type: "STOK_AWAL",
    sku: "IEBE-SP-001",
    stockBucket: "REGULAR",
    productCategory: "SP",
    qty: 250,
    note: "Saldo awal cutoff Desember",
    status: "CONFIRMED",
    submittedByEmail: email,
    createdAt: now,
    updatedAt: now,
    ...overrides,
  });

  // Owner & GUDANG can create STOK_AWAL with qty > 0 or qty == 0
  await assertSucceeds(
    ownerDb.collection("users").doc(OWNER_UID).collection("stock_movements").doc("sa_owner_1")
      .set(makeStokAwal(OWNER_EMAIL))
  );
  await assertSucceeds(
    gudangDb.collection("users").doc(OWNER_UID).collection("stock_movements").doc("sa_gudang_1")
      .set(makeStokAwal(GUDANG_EMAIL, { sku: "IEBE-NEW-01", productCategory: "NEW_PRODUCT", stockBucket: "NEW", qty: 0 }))
  );

  // GUDANG can update existing STOK_AWAL document
  await assertSucceeds(
    gudangDb.collection("users").doc(OWNER_UID).collection("stock_movements").doc("sa_gudang_1")
      .update({
        qty: 120,
        sku: "IEBE-NEW-01",
        productCategory: "NEW_PRODUCT",
        stockBucket: "NEW",
        dateKey: "2026-12-02",
        year: 2026,
        monthIndex: 12,
        note: "Penyesuaian opname awal",
        submittedByEmail: GUDANG_EMAIL,
        updatedAt: pastDate(500),
      })
  );

  // Negative qty must fail
  await assertFails(
    gudangDb.collection("users").doc(OWNER_UID).collection("stock_movements").doc("sa_neg")
      .set(makeStokAwal(GUDANG_EMAIL, { qty: -1 }))
  );

  // GUDANG cannot create STOK_AWAL under non-HO storeId
  await assertFails(
    gudangDb.collection("users").doc(OWNER_UID).collection("stock_movements").doc("sa_non_ho")
      .set(makeStokAwal(GUDANG_EMAIL, { storeId: "R21", storeName: "R21" }))
  );

  // SPG cannot create STOK_AWAL
  await assertFails(
    spgDb.collection("users").doc(OWNER_UID).collection("stock_movements").doc("sa_spg_denied")
      .set(makeStokAwal(SPG_EMAIL))
  );
});

test("OUT_RETURN workflow: store-locked SPG can submit OUT_RETURN to HO with PENDING status, isolated per store, and SPV/Owner can approve", async () => {
  const OWNER_UID = "owner_out_return";
  const OWNER_EMAIL = "indraarzan@gmail.com";
  const SPG_R100_UID = "spg_ret_r100";
  const SPG_R100_EMAIL = "spg.ret.r100@gmail.com";

  const ownerDb = testEnv
    .authenticatedContext(OWNER_UID, { email: OWNER_EMAIL, email_verified: true })
    .firestore();
  const spgR100Db = testEnv
    .authenticatedContext(SPG_R100_UID, { email: SPG_R100_EMAIL, email_verified: true })
    .firestore();

  const now = pastDate(5000);

  await assertSucceeds(
    ownerDb.collection("users").doc(OWNER_UID).set({
      userId: OWNER_UID,
      storeName: "IE-BE Sales",
      ownerEmail: OWNER_EMAIL,
      spgEmails: [SPG_R100_EMAIL],
      spgStoreMap: { [SPG_R100_EMAIL]: ["R100"] },
      spgRoleMap: { [SPG_R100_EMAIL]: "SPG" },
      createdAt: now,
      updatedAt: now,
    })
  );

  const makeOutReturn = (storeId, overrides = {}) => ({
    userId: OWNER_UID,
    storeId,
    storeName: storeId,
    channel: "RAMAYANA",
    dateKey: "2026-12-27",
    year: 2026,
    monthIndex: 12,
    type: "OUT_RETURN",
    stockBucket: "REGULAR",
    qty: 6,
    counterpartStoreId: "HO",
    counterpartStoreName: "Gudang HO (Pusat Distribusi)",
    note: "SJ-RT-2612-001 · Barang cacat jahitan",
    status: "PENDING",
    quantitySent: 6,
    quantityReceived: 0,
    referenceNo: "SJ-RT-2612-001",
    sentBy: SPG_R100_EMAIL,
    sentAt: now,
    submittedByEmail: SPG_R100_EMAIL,
    createdAt: now,
    updatedAt: now,
    ...overrides,
  });

  // Store-locked SPG (R100) CAN submit OUT_RETURN for R100
  await assertSucceeds(
    spgR100Db.collection("users").doc(OWNER_UID).collection("stock_movements").doc("out_ret_r100")
      .set(makeOutReturn("R100"))
  );

  // Store-locked SPG (R100) CANNOT submit OUT_RETURN for R101
  await assertFails(
    spgR100Db.collection("users").doc(OWNER_UID).collection("stock_movements").doc("out_ret_r101")
      .set(makeOutReturn("R101"))
  );

  // Invalid qty (0) must fail validation
  await assertFails(
    spgR100Db.collection("users").doc(OWNER_UID).collection("stock_movements").doc("out_ret_zero")
      .set(makeOutReturn("R100", { qty: 0, quantitySent: 0 }))
  );

  // Owner CAN approve pending OUT_RETURN
  await assertSucceeds(
    ownerDb.collection("users").doc(OWNER_UID).collection("stock_movements").doc("out_ret_r100").update({
      status: "CONFIRMED",
      quantityReceived: 6,
      qty: 6,
      confirmedBy: OWNER_EMAIL,
      confirmedAt: pastDate(500),
      confirmationNote: "Diterima di Gudang HO",
      updatedAt: pastDate(500),
    })
  );
});

test("Saved return edit authorization: SPV & GUDANG can edit saved return movements, regular SPG & non-returns denied", async () => {
  const OWNER_UID = "owner_ret_edit";
  const OWNER_EMAIL = "indraarzan@gmail.com";
  const SPV_UID = "spv_ret_edit";
  const SPV_EMAIL = "spv.ret@gmail.com";
  const GUDANG_UID = "gudang_ret_edit";
  const GUDANG_EMAIL = "gudang.ret@gmail.com";
  const SPG_UID = "spg_ret_edit";
  const SPG_EMAIL = "spg.ret@gmail.com";

  const ownerDb = testEnv
    .authenticatedContext(OWNER_UID, { email: OWNER_EMAIL, email_verified: true })
    .firestore();
  const spvDb = testEnv
    .authenticatedContext(SPV_UID, { email: SPV_EMAIL, email_verified: true })
    .firestore();
  const gudangDb = testEnv
    .authenticatedContext(GUDANG_UID, { email: GUDANG_EMAIL, email_verified: true })
    .firestore();
  const spgDb = testEnv
    .authenticatedContext(SPG_UID, { email: SPG_EMAIL, email_verified: true })
    .firestore();

  const now = pastDate(5000);

  await assertSucceeds(
    ownerDb.collection("users").doc(OWNER_UID).set({
      userId: OWNER_UID,
      storeName: "IE-BE Sales",
      ownerEmail: OWNER_EMAIL,
      spgEmails: [SPV_EMAIL, GUDANG_EMAIL, SPG_EMAIL],
      spgStoreMap: {
        [SPV_EMAIL]: ["R100"],
        [GUDANG_EMAIL]: ["R100"],
        [SPG_EMAIL]: ["R100"],
      },
      spgRoleMap: {
        [SPV_EMAIL]: "SPV",
        [GUDANG_EMAIL]: "GUDANG",
        [SPG_EMAIL]: "SPG",
      },
      createdAt: now,
      updatedAt: now,
    })
  );

  // Valid SPV invite succeeds
  await assertSucceeds(
    ownerDb.collection("spg_invites").doc("inv_spv_edit").set({
      ownerUid: OWNER_UID,
      ownerEmail: OWNER_EMAIL,
      spgEmail: SPV_EMAIL,
      assignedStoreId: "R100",
      assignedStoreIds: ["R100"],
      role: "SPV",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Seed saved return movements (R100 & locked R101) and a non-return IN_NEW movement
  const makeMove = (id, overrides = {}) => ({
    userId: OWNER_UID,
    storeId: "R100",
    storeName: "R100",
    channel: "RAMAYANA",
    dateKey: "2026-12-27",
    year: 2026,
    monthIndex: 12,
    type: "OUT_RETURN",
    stockBucket: "REGULAR",
    productCategory: "SP",
    qty: 5,
    unitPrice: 150000,
    subtotal: 750000,
    note: "SJ-RT-2612-001 · Kemasan rusak",
    status: "PENDING",
    quantitySent: 5,
    quantityReceived: 0,
    referenceNo: "SJ-RT-2612-001",
    submittedByEmail: SPG_EMAIL,
    createdAt: now,
    updatedAt: now,
    ...overrides,
  });

  await assertSucceeds(
    ownerDb.collection("users").doc(OWNER_UID).collection("stock_movements").doc("ret_r100")
      .set(makeMove("ret_r100"))
  );
  await assertSucceeds(
    ownerDb.collection("users").doc(OWNER_UID).collection("stock_movements").doc("ret_old_r100")
      .set(makeMove("ret_old_r100", { type: "RETURN_OLD", status: "CONFIRMED", quantityReceived: 5 }))
  );
  await assertSucceeds(
    ownerDb.collection("users").doc(OWNER_UID).collection("stock_movements").doc("ret_r101")
      .set(makeMove("ret_r101", { storeId: "R101", storeName: "R101" }))
  );
  await assertSucceeds(
    ownerDb.collection("users").doc(OWNER_UID).collection("stock_movements").doc("in_r100")
      .set(makeMove("in_r100", { type: "IN_NEW", stockBucket: "NEW", status: "CONFIRMED", quantityReceived: 5 }))
  );

  // SPV CAN edit saved OUT_RETURN & RETURN_OLD in allowed store R100 (including SKU without category/bucket)
  await assertSucceeds(
    spvDb.collection("users").doc(OWNER_UID).collection("stock_movements").doc("ret_r100").update({
      sku: "KEMEJA-POLO-01",
      qty: 8,
      quantitySent: 8,
      quantityReceived: 0,
      unitPrice: 160000,
      subtotal: 1280000,
      note: "SJ-RT-2612-001 · Revisi qty SPV",
      referenceNo: "SJ-RT-2612-001",
      updatedAt: pastDate(500),
    })
  );
  await assertSucceeds(
    spvDb.collection("users").doc(OWNER_UID).collection("stock_movements").doc("ret_old_r100").update({
      type: "RETURN_NEW",
      stockBucket: "NEW",
      productCategory: "NEW_PRODUCT",
      qty: 7,
      quantitySent: 7,
      quantityReceived: 7,
      subtotal: 1050000,
      updatedAt: pastDate(500),
    })
  );

  // GUDANG CAN create & edit SKU-based OUT_RETURN and IN_REGULAR / TRANSFER_OUT without productCategory or stockBucket
  await assertSucceeds(
    gudangDb.collection("users").doc(OWNER_UID).collection("stock_movements").doc("ret_r100").update({
      sku: "KEMEJA-POLO-01-REV",
      qty: 6,
      quantitySent: 6,
      quantityReceived: 0,
      subtotal: 960000,
      note: "SJ-RT-2612-001 · Dicek fisik Gudang HO",
      updatedAt: pastDate(400),
    })
  );
  await assertSucceeds(
    gudangDb.collection("users").doc(OWNER_UID).collection("stock_movements").doc("gdg_multi_sku_sup").set({
      userId: OWNER_UID,
      storeId: "R100",
      storeName: "R100",
      channel: "RAMAYANA",
      dateKey: "2026-12-28",
      year: 2026,
      monthIndex: 12,
      type: "IN_REGULAR",
      sku: "CELANA-CHINO-M",
      qty: 20,
      unitPrice: 125000,
      subtotal: 2500000,
      counterpartStoreId: "SUPPLIER",
      counterpartStoreName: "Pabrik Bandung",
      referenceNo: "SJ-SUP-2612-010",
      note: "SJ-SUP-2612-010 · Multi SKU",
      submittedByEmail: GUDANG_EMAIL,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Regular SPG DENIED editing any saved return movement
  await assertFails(
    spgDb.collection("users").doc(OWNER_UID).collection("stock_movements").doc("ret_r100").update({
      qty: 9,
      quantitySent: 9,
      updatedAt: pastDate(300),
    })
  );
  await assertFails(
    spgDb.collection("users").doc(OWNER_UID).collection("stock_movements").doc("ret_old_r100").update({
      qty: 9,
      updatedAt: pastDate(300),
    })
  );

  // SPV & GUDANG DENIED editing unauthorized store R101, non-return IN_NEW, or tampering status/storeId
  await assertFails(
    spvDb.collection("users").doc(OWNER_UID).collection("stock_movements").doc("ret_r101").update({
      qty: 4,
      updatedAt: pastDate(300),
    })
  );
  await assertFails(
    gudangDb.collection("users").doc(OWNER_UID).collection("stock_movements").doc("in_r100").update({
      qty: 99,
      updatedAt: pastDate(300),
    })
  );
  await assertFails(
    spvDb.collection("users").doc(OWNER_UID).collection("stock_movements").doc("ret_r100").update({
      type: "IN_NEW",
      updatedAt: pastDate(300),
    })
  );
  await assertFails(
    gudangDb.collection("users").doc(OWNER_UID).collection("stock_movements").doc("ret_r100").update({
      status: "CONFIRMED",
      updatedAt: pastDate(300),
    })
  );
});

test("Discount schemes configuration: Owner & SPV CRUD allowed, SPG & GUDANG read-only, bounds & spoofing enforced", async () => {
  const OWNER_UID = "owner_disc_cfg";
  const OWNER_EMAIL = "indraarzan@gmail.com";
  const SPV_UID = "spv_disc_cfg";
  const SPV_EMAIL = "spv.disc@gmail.com";
  const SPG_UID = "spg_disc_cfg";
  const SPG_EMAIL = "spg.disc@gmail.com";
  const GUDANG_UID = "gudang_disc_cfg";
  const GUDANG_EMAIL = "gudang.disc@gmail.com";

  const ownerDb = testEnv
    .authenticatedContext(OWNER_UID, { email: OWNER_EMAIL, email_verified: true })
    .firestore();
  const spvDb = testEnv
    .authenticatedContext(SPV_UID, { email: SPV_EMAIL, email_verified: true })
    .firestore();
  const spgDb = testEnv
    .authenticatedContext(SPG_UID, { email: SPG_EMAIL, email_verified: true })
    .firestore();
  const gudangDb = testEnv
    .authenticatedContext(GUDANG_UID, { email: GUDANG_EMAIL, email_verified: true })
    .firestore();

  const now = pastDate(5000);

  await assertSucceeds(
    ownerDb.collection("users").doc(OWNER_UID).set({
      userId: OWNER_UID,
      storeName: "IE-BE Sales",
      ownerEmail: OWNER_EMAIL,
      spgEmails: [SPV_EMAIL, SPG_EMAIL, GUDANG_EMAIL],
      spgRoleMap: {
        [SPV_EMAIL]: "SPV",
        [SPG_EMAIL]: "SPG",
        [GUDANG_EMAIL]: "GUDANG",
      },
      createdAt: now,
      updatedAt: now,
    })
  );

  const makeScheme = (email, overrides = {}) => ({
    userId: OWNER_UID,
    label: "30+10%",
    firstPct: 30,
    secondPct: 10,
    description: "Promo akhir pekan Ramayana",
    active: true,
    sortOrder: 8,
    isDefault: false,
    updatedByEmail: email,
    createdAt: now,
    updatedAt: now,
    ...overrides,
  });

  // Owner & SPV CAN create, update, read, and delete discount schemes
  await assertSucceeds(
    ownerDb.collection("users").doc(OWNER_UID).collection("discount_schemes").doc("disc_owner")
      .set(makeScheme(OWNER_EMAIL, { label: "50+20%", firstPct: 50, secondPct: 20, sortOrder: 6 }))
  );
  await assertSucceeds(
    spvDb.collection("users").doc(OWNER_UID).collection("discount_schemes").doc("disc_spv")
      .set(makeScheme(SPV_EMAIL))
  );
  await assertSucceeds(
    spvDb.collection("users").doc(OWNER_UID).collection("discount_schemes").doc("disc_spv").update({
      label: "40+10%",
      firstPct: 40,
      secondPct: 10,
      active: false,
      updatedByEmail: SPV_EMAIL,
      updatedAt: pastDate(500),
    })
  );

  // SPV CANNOT spoof updatedByEmail or set out-of-range percentage (>100 or <0)
  await assertFails(
    spvDb.collection("users").doc(OWNER_UID).collection("discount_schemes").doc("disc_spoof")
      .set(makeScheme(OWNER_EMAIL))
  );
  await assertFails(
    spvDb.collection("users").doc(OWNER_UID).collection("discount_schemes").doc("disc_bad_pct")
      .set(makeScheme(SPV_EMAIL, { firstPct: 120 }))
  );
  await assertFails(
    ownerDb.collection("users").doc(OWNER_UID).collection("discount_schemes").doc("disc_neg_pct")
      .set(makeScheme(OWNER_EMAIL, { secondPct: -5 }))
  );

  // SPG & GUDANG CAN read active/inactive discount schemes, CANNOT create/update/delete
  await assertSucceeds(
    spgDb.collection("users").doc(OWNER_UID).collection("discount_schemes").get()
  );
  await assertSucceeds(
    gudangDb.collection("users").doc(OWNER_UID).collection("discount_schemes").get()
  );
  await assertFails(
    spgDb.collection("users").doc(OWNER_UID).collection("discount_schemes").doc("disc_spg")
      .set(makeScheme(SPG_EMAIL))
  );
  await assertFails(
    gudangDb.collection("users").doc(OWNER_UID).collection("discount_schemes").doc("disc_spv").update({
      active: false,
      updatedAt: pastDate(300),
    })
  );
  await assertFails(
    spgDb.collection("users").doc(OWNER_UID).collection("discount_schemes").doc("disc_owner").delete()
  );

  // SPV CAN read monthly_sheets (Dashboard) read-only, CANNOT modify monthly_sheets
  await assertSucceeds(
    spvDb.collection("users").doc(OWNER_UID).collection("monthly_sheets").get()
  );
  await assertFails(
    spvDb.collection("users").doc(OWNER_UID).collection("monthly_sheets").doc("RAMAYANA_12")
      .set({
        userId: OWNER_UID,
        channel: "RAMAYANA",
        monthIndex: 12,
        monthName: "DESEMBER",
        qty2024: 0, rev2024: 0, qty2025: 0, rev2025: 0,
        qty2026: 0, rev2026: 0, qty2027: 0, rev2027: 0,
        createdAt: now,
        updatedAt: now,
      })
  );

  // SPV CAN delete discount scheme
  await assertSucceeds(
    spvDb.collection("users").doc(OWNER_UID).collection("discount_schemes").doc("disc_spv").delete()
  );
});

test("StockMovement garment size validation: allows S..5XL across Gudang & return edit, rejects invalid sizes", async () => {
  const OWNER_UID = "owner_size_test";
  const OWNER_EMAIL = "indraarzan@gmail.com";
  const GUDANG_UID = "gudang_size_test";
  const GUDANG_EMAIL = "gudang.size@gmail.com";

  const ownerDb = testEnv
    .authenticatedContext(OWNER_UID, { email: OWNER_EMAIL, email_verified: true })
    .firestore();
  const gudangDb = testEnv
    .authenticatedContext(GUDANG_UID, { email: GUDANG_EMAIL, email_verified: true })
    .firestore();

  const now = pastDate(5000);

  await assertSucceeds(
    ownerDb.collection("users").doc(OWNER_UID).set({
      userId: OWNER_UID,
      storeName: "IE-BE Sales",
      ownerEmail: OWNER_EMAIL,
      spgEmails: [GUDANG_EMAIL],
      spgStoreMap: { [GUDANG_EMAIL]: ["HO", "R100"] },
      spgRoleMap: { [GUDANG_EMAIL]: "GUDANG" },
      createdAt: now,
      updatedAt: now,
    })
  );

  const validSizes = ["S", "M", "L", "2XL", "3XL", "4XL", "5XL"];
  for (let i = 0; i < validSizes.length; i++) {
    const sz = validSizes[i];
    await assertSucceeds(
      gudangDb.collection("users").doc(OWNER_UID).collection("stock_movements").doc(`mov_size_${i}`)
        .set({
          userId: OWNER_UID,
          storeId: "HO",
          storeName: "Gudang HO (Pusat Distribusi)",
          channel: "RAMAYANA",
          dateKey: "2026-12-29",
          year: 2026,
          monthIndex: 12,
          type: i % 2 === 0 ? "IN_REGULAR" : "TRANSFER_OUT",
          sku: "KAO-001",
          size: sz,
          qty: 5,
          unitPrice: 75000,
          subtotal: 375000,
          counterpartStoreId: i % 2 === 0 ? "SUPPLIER" : "R100",
          counterpartStoreName: i % 2 === 0 ? "PT Garment Jaya" : "Ramayana Bekasi",
          submittedByEmail: GUDANG_EMAIL,
          createdAt: now,
          updatedAt: now,
        })
    );
  }

  // Invalid sizes must fail creation
  for (const badSize of ["XS", "XL", "ALL", "XXL"]) {
    await assertFails(
      gudangDb.collection("users").doc(OWNER_UID).collection("stock_movements").doc(`mov_bad_${badSize}`)
        .set({
          userId: OWNER_UID,
          storeId: "HO",
          storeName: "Gudang HO (Pusat Distribusi)",
          channel: "RAMAYANA",
          dateKey: "2026-12-29",
          year: 2026,
          monthIndex: 12,
          type: "TRANSFER_OUT",
          sku: "KAO-001",
          size: badSize,
          qty: 5,
          submittedByEmail: GUDANG_EMAIL,
          createdAt: now,
          updatedAt: now,
        })
    );
  }

  // GUDANG can create and update size on OUT_RETURN and STOK_AWAL
  await assertSucceeds(
    gudangDb.collection("users").doc(OWNER_UID).collection("stock_movements").doc("ret_size_1")
      .set({
        userId: OWNER_UID,
        storeId: "R100",
        storeName: "Ramayana Bekasi",
        channel: "RAMAYANA",
        dateKey: "2026-12-29",
        year: 2026,
        monthIndex: 12,
        type: "OUT_RETURN",
        sku: "KAO-001",
        size: "2XL",
        qty: 3,
        unitPrice: 80000,
        subtotal: 240000,
        counterpartStoreId: "HO",
        counterpartStoreName: "Gudang HO (Pusat Distribusi)",
        referenceNo: "SJ-RT-2612-001",
        status: "PENDING",
        quantitySent: 3,
        quantityReceived: 0,
        submittedByEmail: GUDANG_EMAIL,
        createdAt: now,
        updatedAt: now,
      })
  );
  await assertSucceeds(
    gudangDb.collection("users").doc(OWNER_UID).collection("stock_movements").doc("ret_size_1")
      .update({
        size: "4XL",
        qty: 4,
        subtotal: 320000,
        updatedAt: pastDate(500),
      })
  );
  await assertFails(
    gudangDb.collection("users").doc(OWNER_UID).collection("stock_movements").doc("ret_size_1")
      .update({
        size: "XS",
        updatedAt: pastDate(400),
      })
  );
});




