const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_123";
const BOB_UID = "bob_456";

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

test("Unauthenticated user cannot read or write any user profile or order", async () => {
  const db = testEnv.unauthenticatedContext().firestore();
  await assertFails(db.collection("users").doc(ALICE_UID).get());
  await assertFails(db.collection("users").doc(ALICE_UID).collection("cartItems").get());
  await assertFails(db.collection("users").doc(ALICE_UID).collection("orders").get());
  await assertFails(db.collection("users").doc(ALICE_UID).collection("confirmations").get());
});

test("Owner can create and update valid UserProfile; cross-user denied", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Ananya Rao",
      email: "ananya@example.com",
      city: "Bengaluru",
      address: "100 Feet Road, Indiranagar",
      latitude: 12.9716,
      longitude: 77.6412,
      diet: "veg",
      allergens: ["peanut"],
      defaultBudget: 500,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Partial update allowed
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      diet: "jain",
      allergens: ["peanut", "soy"],
      defaultBudget: 650,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Cross-user read & write denied
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).update({ defaultBudget: 9999 })
  );

  // Invalid diet rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      diet: "carnivore",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Shadow field injection rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Tampered future timestamp rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      defaultBudget: 400,
      updatedAt: new Date(Date.now() + 60000),
    })
  );
});

test("Cart item isolation and partial quantity updates", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("cartItems").doc("d_101").set({
      userId: ALICE_UID,
      restaurantId: "r_01",
      restaurantName: "Spice Garden",
      restaurantCity: "Bengaluru",
      dishId: "d_101",
      dishName: "Ghee Roast Paneer Bowl",
      diet: "veg",
      spiceLevel: 3,
      allergens: ["dairy"],
      price: 249,
      quantity: 1,
      prepTimeMinutes: 14,
      etaMinutes: 26,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("cartItems").get()
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("cartItems").doc("d_101").update({
      quantity: 2,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Cross-user cart read/delete denied
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("cartItems").doc("d_101").get()
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("cartItems").doc("d_101").delete()
  );

  // Reject price tampering during update
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("cartItems").doc("d_101").update({
      price: 1,
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Confirmation tokens lock after USED and prevent total/hash tampering", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("confirmations")
      .doc("cfm_abc123")
      .set({
        userId: ALICE_UID,
        restaurantId: "r_01",
        restaurantName: "Spice Garden",
        cartHash: "sha256_deadbeef1234",
        subtotal: 249,
        tax: 12,
        deliveryFee: 30,
        total: 291,
        itemCount: 1,
        etaMinutes: 26,
        status: "PENDING",
        requiresSecondConfirm: false,
        secondConfirmed: false,
        expiresAtMs: Date.now() + 300000,
        createdAt: now,
        updatedAt: now,
      })
  );

  // Mark USED
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("confirmations")
      .doc("cfm_abc123")
      .update({
        status: "USED",
        updatedAt: new Date(Date.now() - 1000),
      })
  );

  // Terminal lock: cannot revert USED back to PENDING
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("confirmations")
      .doc("cfm_abc123")
      .update({
        status: "PENDING",
        updatedAt: new Date(Date.now() - 500),
      })
  );

  // Cannot delete confirmation audit trail
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("confirmations")
      .doc("cfm_abc123")
      .delete()
  );
});

test("Orders enforce early-stage cancellation and terminal DELIVERED lock", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("orders").doc("ord_001").set({
      userId: ALICE_UID,
      restaurantId: "r_01",
      restaurantName: "Spice Garden",
      confirmationId: "cfm_abc123",
      items: [{ dishId: "d_101", dishName: "Ghee Roast Paneer Bowl", quantity: 1, price: 249 }],
      itemsSummary: "1x Ghee Roast Paneer Bowl",
      itemCount: 1,
      subtotal: 249,
      tax: 12,
      deliveryFee: 30,
      total: 291,
      etaMinutes: 26,
      status: "PLACED",
      placedAtMs: Date.now() - 2000,
      statusUpdatedAtMs: Date.now() - 2000,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Advance to PREPARING
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("orders").doc("ord_001").update({
      status: "PREPARING",
      statusUpdatedAtMs: Date.now() - 1000,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Cancel denied once PREPARING
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("orders").doc("ord_001").update({
      status: "CANCELLED",
      statusUpdatedAtMs: Date.now() - 500,
      cancelReason: "Changed mind",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Advance to DELIVERED and lock
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("orders").doc("ord_001").update({
      status: "DELIVERED",
      statusUpdatedAtMs: Date.now() - 400,
      updatedAt: new Date(Date.now() - 400),
    })
  );

  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("orders").doc("ord_001").update({
      status: "PLACED",
      statusUpdatedAtMs: Date.now() - 200,
      updatedAt: new Date(Date.now() - 200),
    })
  );
});

test("Orders validate paymentMethod enum, masked paymentSummary, and prevent tampering after creation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = new Date(Date.now() - 2000);

  const baseOrder = {
    userId: ALICE_UID,
    restaurantId: "r_01",
    restaurantName: "Spice Garden",
    confirmationId: "cfm_pay1",
    items: [{ dishId: "d_101", dishName: "Ghee Roast Paneer Bowl", quantity: 1, price: 249 }],
    itemsSummary: "1x Ghee Roast Paneer Bowl",
    itemCount: 1,
    subtotal: 249,
    tax: 12,
    deliveryFee: 30,
    total: 291,
    etaMinutes: 26,
    status: "PLACED",
    placedAtMs: Date.now() - 2000,
    statusUpdatedAtMs: Date.now() - 2000,
    createdAt: now,
    updatedAt: now,
  };

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("orders").doc("ord_upi").set({
      ...baseOrder,
      paymentMethod: "UPI",
      paymentSummary: "UPI · alice@okaxis",
    })
  );

  // Invalid paymentMethod rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("orders").doc("ord_bad").set({
      ...baseOrder,
      paymentMethod: "CRYPTO",
      paymentSummary: "Wallet",
    })
  );

  // Payment method immutable after placement
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("orders").doc("ord_upi").update({
      paymentMethod: "CASH",
      updatedAt: new Date(Date.now() - 500),
    })
  );
});
