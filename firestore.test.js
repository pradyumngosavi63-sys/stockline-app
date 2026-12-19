const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_chef_01";
const BOB_UID = "bob_barista_02";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function pastDate(offsetMs = 5000) {
  return new Date(Date.now() - offsetMs);
}

function validInventoryPayload(userId = ALICE_UID, overrides = {}) {
  const ts = pastDate(10000);
  return {
    userId,
    name: "Barista Oat Milk",
    sku: "0190222000124",
    category: "DAIRY",
    storageLocation: "WALK_IN",
    quantity: 12,
    parLevel: 24,
    reorderPoint: 6,
    unit: "L",
    unitCost: 3.45,
    dateType: "BEST_BEFORE",
    expiryDateMillis: Date.now() + 3 * 86400000,
    vendorId: "vendor_1",
    vendorName: "Nordic Dairy Co.",
    notes: "Keep below 4C",
    createdAt: ts,
    updatedAt: ts,
    ...overrides,
  };
}

function validVendorPayload(userId = ALICE_UID, overrides = {}) {
  const ts = pastDate(10000);
  return {
    userId,
    name: "RoastCraft Coffee Roasters",
    contactName: "Elena Vance",
    phone: "+1-555-0192",
    email: "orders@roastcraft.example",
    category: "Coffee & Tea",
    leadTimeDays: 2,
    notes: "Order before 2pm for next-day roast",
    createdAt: ts,
    updatedAt: ts,
    ...overrides,
  };
}

function validPoPayload(userId = ALICE_UID, overrides = {}) {
  const ts = pastDate(10000);
  return {
    userId,
    poNumber: "PO-2026-1001",
    vendorId: "vendor_1",
    vendorName: "Nordic Dairy Co.",
    status: "DRAFT",
    lines: [
      {
        itemId: "item_1",
        itemName: "Barista Oat Milk",
        sku: "0190222000124",
        unit: "L",
        quantity: 12,
        unitCost: 3.45,
      },
    ],
    totalAmount: 41.4,
    notes: "Deliver to back kitchen dock",
    createdAt: ts,
    updatedAt: ts,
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

// --- INVENTORY ITEMS ---

test("Unauthenticated user cannot read or write inventory_items", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("inventory_items").get()
  );
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("inventory_items")
      .doc("item_1")
      .set(validInventoryPayload(ALICE_UID))
  );
});

test("Owner can create, list, quick-adjust, edit, and delete inventory_items", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const col = aliceDb.collection("users").doc(ALICE_UID).collection("inventory_items");

  // Empty subcollection list succeeds
  await assertSucceeds(col.get());

  // Create with expiryDateMillis
  await assertSucceeds(col.doc("item_1").set(validInventoryPayload(ALICE_UID)));

  // Create non-perishable without expiryDateMillis key (mirrors Kotlin .filterValues { it != null })
  const nonPerishable = validInventoryPayload(ALICE_UID, {
    name: "12oz Kraft Cups",
    category: "SUPPLIES",
    storageLocation: "DRY_STORAGE",
    dateType: "NONE",
  });
  delete nonPerishable.expiryDateMillis;
  await assertSucceeds(col.doc("item_2").set(nonPerishable));

  // Quick stock adjustment (quantity + updatedAt only)
  await assertSucceeds(
    col.doc("item_1").update({
      quantity: 8.5,
      updatedAt: pastDate(1000),
    })
  );

  // Full edit preserving createdAt and userId
  await assertSucceeds(
    col.doc("item_1").update({
      name: "Barista Oat Milk (Case)",
      sku: "0190222000124",
      category: "DAIRY",
      storageLocation: "WALK_IN",
      quantity: 10,
      parLevel: 24,
      reorderPoint: 6,
      unit: "L",
      unitCost: 3.6,
      dateType: "EXPIRY",
      expiryDateMillis: Date.now() + 5 * 86400000,
      vendorId: "vendor_1",
      vendorName: "Nordic Dairy Co.",
      notes: "New batch",
      updatedAt: pastDate(500),
    })
  );

  // List succeeds
  await assertSucceeds(col.get());

  // Delete succeeds
  await assertSucceeds(col.doc("item_2").delete());
});

test("Inventory rules reject cross-user access, ghost fields, immutable edits, and future timestamps", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const aliceCol = aliceDb.collection("users").doc(ALICE_UID).collection("inventory_items");
  const bobOnAliceCol = bobDb.collection("users").doc(ALICE_UID).collection("inventory_items");

  await assertSucceeds(aliceCol.doc("item_1").set(validInventoryPayload(ALICE_UID)));

  // Cross-user denial
  await assertFails(bobOnAliceCol.get());
  await assertFails(bobOnAliceCol.doc("item_1").get());
  await assertFails(
    bobOnAliceCol.doc("item_1").update({ quantity: 0, updatedAt: pastDate(1000) })
  );
  await assertFails(bobOnAliceCol.doc("item_1").delete());

  // Ghost field & @DocumentId 'id' rejection
  await assertFails(
    aliceCol.doc("item_bad_id").set({ ...validInventoryPayload(ALICE_UID), id: "item_bad_id" })
  );
  await assertFails(
    aliceCol.doc("item_ghost").set({ ...validInventoryPayload(ALICE_UID), isAdmin: true })
  );

  // Immutable createdAt mutation rejected
  await assertFails(
    aliceCol.doc("item_1").update({
      createdAt: pastDate(500),
      updatedAt: pastDate(500),
    })
  );

  // Future timestamp rejected
  await assertFails(
    aliceCol.doc("item_future").set(
      validInventoryPayload(ALICE_UID, {
        createdAt: new Date(Date.now() + 120000),
        updatedAt: new Date(Date.now() + 120000),
      })
    )
  );

  // Negative quantity rejected
  await assertFails(
    aliceCol.doc("item_1").update({ quantity: -1, updatedAt: pastDate(1000) })
  );
});

// --- VENDORS ---

test("Owner can CRUD vendors; cross-user and invalid payloads denied", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const col = aliceDb.collection("users").doc(ALICE_UID).collection("vendors");

  await assertSucceeds(col.get());
  await assertSucceeds(col.doc("vendor_1").set(validVendorPayload(ALICE_UID)));
  await assertSucceeds(
    col.doc("vendor_1").update({
      leadTimeDays: 3,
      phone: "+1-555-9999",
      updatedAt: pastDate(1000),
    })
  );

  // Cross-user read/write denied
  const bobCol = bobDb.collection("users").doc(ALICE_UID).collection("vendors");
  await assertFails(bobCol.get());
  await assertFails(bobCol.doc("vendor_1").get());

  // Invalid leadTimeDays rejected
  await assertFails(
    col.doc("vendor_1").update({ leadTimeDays: 500, updatedAt: pastDate(500) })
  );

  await assertSucceeds(col.doc("vendor_1").delete());
});

// --- PURCHASE ORDERS ---

test("Purchase orders enforce lifecycle, terminal state locking, and isolation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const col = aliceDb.collection("users").doc(ALICE_UID).collection("purchase_orders");

  await assertSucceeds(col.get());

  // Create DRAFT PO
  await assertSucceeds(col.doc("po_1").set(validPoPayload(ALICE_UID)));

  // Cannot create PO directly as RECEIVED
  await assertFails(
    col.doc("po_bad_status").set(validPoPayload(ALICE_UID, { status: "RECEIVED" }))
  );

  // Edit draft PO lines & notes succeeds
  await assertSucceeds(
    col.doc("po_1").update({
      notes: "Urgent morning drop",
      totalAmount: 55.2,
      updatedAt: pastDate(2000),
    })
  );

  // Transition DRAFT -> SENT succeeds
  await assertSucceeds(
    col.doc("po_1").update({
      status: "SENT",
      updatedAt: pastDate(1500),
    })
  );

  // Editing notes while SENT (non-DRAFT) fails
  await assertFails(
    col.doc("po_1").update({
      notes: "Changed after sent",
      updatedAt: pastDate(1200),
    })
  );

  // Transition SENT -> RECEIVED succeeds
  await assertSucceeds(
    col.doc("po_1").update({
      status: "RECEIVED",
      updatedAt: pastDate(1000),
    })
  );

  // Terminal state locking: cannot update after RECEIVED
  await assertFails(
    col.doc("po_1").update({
      status: "CANCELLED",
      updatedAt: pastDate(500),
    })
  );

  // Cross-user isolation
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("purchase_orders").get()
  );
});
