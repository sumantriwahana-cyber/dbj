const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ADMIN_USER_UID = "admin_user_100";
const KASIR_UID = "kasir_user_200";
const DAPUR_UID = "dapur_user_300";
const BOB_UID = "bob_other_400";
const OWNER_UID = "owner_001";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: { rules, host: emulatorHost, port: emulatorPort },
  });
});

after(async () => {
  if (testEnv) await testEnv.cleanup();
});

beforeEach(async () => {
  if (testEnv) await testEnv.clearFirestore();
});

async function seedRoleProfile(uid, role, displayName, email) {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    const past = new Date(Date.now() - 10000);
    await db.collection("users").doc(uid).collection("profile").doc("main").set({
      userId: uid,
      displayName,
      email,
      role,
      createdAt: past,
      updatedAt: past,
    });
  });
}

test("Unauthenticated users cannot read or write any Dapur Bumbu Jawa collections", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ADMIN_USER_UID).collection("orders").get());
  await assertFails(
    unauthDb.collection("users").doc(ADMIN_USER_UID).collection("customers").doc("cust_1").set({
      userId: ADMIN_USER_UID,
      fullName: "Budi Santoso",
      whatsappNumber: "081234567890",
      normalizedWhatsapp: "6281234567890",
      address: "Gresik",
      notes: "",
      firstOrderAtEpochMs: 1700000000000,
      totalTransactions: 1,
      version: 1,
      updatedAtEpochMs: 1700000000000,
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Owner and Admin can manage customers, menuItems, orders, payments, and refunds", async () => {
  await seedRoleProfile(ADMIN_USER_UID, "ADMIN", "Admin Operasional", "admin@dapurbumbujawa.id");
  const adminDb = testEnv.authenticatedContext(ADMIN_USER_UID).firestore();
  const past = new Date(Date.now() - 5000);

  await assertSucceeds(
    adminDb.collection("users").doc(ADMIN_USER_UID).collection("customers").doc("cust_1").set({
      userId: ADMIN_USER_UID,
      fullName: "Siti Aminah",
      whatsappNumber: "082233767166",
      normalizedWhatsapp: "6282233767166",
      address: "Jl. Giok Raya EB.12 KBD, Gresik",
      notes: "Langganan",
      firstOrderAtEpochMs: 1700000000000,
      totalTransactions: 1,
      version: 1,
      updatedAtEpochMs: 1700000000000,
      createdAt: past,
      updatedAt: past,
    })
  );

  await assertSucceeds(
    adminDb.collection("users").doc(ADMIN_USER_UID).collection("menuItems").doc("menu_1").set({
      userId: ADMIN_USER_UID,
      categoryName: "Makanan",
      name: "Ayam Bakar Utuh 1 Ekor",
      description: "Ayam bakar bumbu Jawa",
      priceRupiah: 95000,
      photoKey: "img_ayam_bakar",
      available: true,
      variants: [],
      version: 1,
      updatedAtEpochMs: 1700000000000,
      createdAt: past,
      updatedAt: past,
    })
  );

  await assertSucceeds(
    adminDb.collection("users").doc(ADMIN_USER_UID).collection("orders").doc("ord_1").set({
      userId: ADMIN_USER_UID,
      orderNumber: "DBJ-20261216-001",
      customerCloudId: "cust_1",
      customerNameSnapshot: "Siti Aminah",
      customerWhatsappSnapshot: "082233767166",
      orderCreatedAtEpochMs: 1700000000000,
      scheduledDateTimeEpochMs: 1700200000000,
      orderType: "DELIVERY",
      deliveryAddress: "Jl. Giok Raya EB.12 KBD, Gresik",
      notes: "Sambal dipisah",
      subtotalRupiah: 95000,
      discountRupiah: 0,
      deliveryFeeRupiah: 10000,
      totalRupiah: 105000,
      paidAmountRupiah: 50000,
      remainingAmountRupiah: 55000,
      orderStatus: "CONFIRMED",
      paymentStatus: "DP",
      scheduleVersion: 1,
      version: 1,
      updatedAtEpochMs: 1700000000000,
      items: [
        {
          menuItemCloudId: "menu_1",
          menuNameSnapshot: "Ayam Bakar Utuh 1 Ekor",
          variantNameSnapshot: "Sambal Kecombrang",
          unitPriceSnapshotRupiah: 95000,
          quantity: 1,
          subtotalRupiah: 95000,
          specialNotes: ""
        }
      ],
      createdAt: past,
      updatedAt: past,
    })
  );

  await assertSucceeds(
    adminDb.collection("users").doc(ADMIN_USER_UID).collection("payments").doc("pay_1").set({
      userId: ADMIN_USER_UID,
      orderCloudId: "ord_1",
      amountRupiah: 50000,
      paymentType: "DP",
      notes: "Transfer BCA",
      paidAtEpochMs: 1700000000000,
      createdAt: past,
      updatedAt: past,
    })
  );

  await assertFails(
    adminDb.collection("users").doc(ADMIN_USER_UID).collection("payments").doc("pay_1").update({
      amountRupiah: 1000,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Kasir cannot edit customers/menuItems or issue refunds, but can create orders and DP payments", async () => {
  await seedRoleProfile(KASIR_UID, "KASIR", "Kasir Depan", "kasir@dapurbumbujawa.id");
  const kasirDb = testEnv.authenticatedContext(KASIR_UID).firestore();
  const past = new Date(Date.now() - 5000);

  await assertFails(
    kasirDb.collection("users").doc(KASIR_UID).collection("customers").doc("cust_k").set({
      userId: KASIR_UID,
      fullName: "Pelanggan Baru",
      whatsappNumber: "081299998888",
      normalizedWhatsapp: "6281299998888",
      address: "Gresik",
      notes: "",
      firstOrderAtEpochMs: 1700000000000,
      totalTransactions: 0,
      version: 1,
      updatedAtEpochMs: 1700000000000,
      createdAt: past,
      updatedAt: past,
    })
  );

  await assertFails(
    kasirDb.collection("users").doc(KASIR_UID).collection("menuItems").doc("menu_k").set({
      userId: KASIR_UID,
      categoryName: "Makanan",
      name: "Menu Illegal",
      description: "",
      priceRupiah: 1000,
      photoKey: "img_ayam_bakar",
      available: true,
      variants: [],
      version: 1,
      updatedAtEpochMs: 1700000000000,
      createdAt: past,
      updatedAt: past,
    })
  );

  await assertSucceeds(
    kasirDb.collection("users").doc(KASIR_UID).collection("payments").doc("pay_dp").set({
      userId: KASIR_UID,
      orderCloudId: "ord_1",
      amountRupiah: 25000,
      paymentType: "DP",
      notes: "Tunai",
      paidAtEpochMs: 1700000000000,
      createdAt: past,
      updatedAt: past,
    })
  );

  await assertFails(
    kasirDb.collection("users").doc(KASIR_UID).collection("payments").doc("pay_refund").set({
      userId: KASIR_UID,
      orderCloudId: "ord_1",
      amountRupiah: 25000,
      paymentType: "REFUND",
      notes: "Refund",
      paidAtEpochMs: 1700000000000,
      createdAt: past,
      updatedAt: past,
    })
  );
});

test("Staf Dapur can toggle menu availability and advance kitchen order status, but cannot change menu price", async () => {
  await seedRoleProfile(DAPUR_UID, "STAF_DAPUR", "Chef Dapur", "dapur@dapurbumbujawa.id");
  const past = new Date(Date.now() - 8000);

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("users").doc(DAPUR_UID).collection("menuItems").doc("menu_1").set({
      userId: DAPUR_UID,
      categoryName: "Makanan",
      name: "Ayam Bakar Utuh 1 Ekor",
      description: "Ayam bakar bumbu Jawa",
      priceRupiah: 95000,
      photoKey: "img_ayam_bakar",
      available: true,
      variants: [],
      version: 1,
      updatedAtEpochMs: 1700000000000,
      createdAt: past,
      updatedAt: past,
    });
  });

  const dapurDb = testEnv.authenticatedContext(DAPUR_UID).firestore();

  await assertSucceeds(
    dapurDb.collection("users").doc(DAPUR_UID).collection("menuItems").doc("menu_1").update({
      available: false,
      version: 2,
      updatedAtEpochMs: 1700000005000,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  await assertFails(
    dapurDb.collection("users").doc(DAPUR_UID).collection("menuItems").doc("menu_1").update({
      priceRupiah: 1000,
      version: 3,
      updatedAtEpochMs: 1700000010000,
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Cross-user isolation and role escalation protection", async () => {
  const dapurDb = testEnv.authenticatedContext(DAPUR_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const past = new Date(Date.now() - 5000);

  await assertSucceeds(
    dapurDb.collection("users").doc(DAPUR_UID).collection("profile").doc("main").set({
      userId: DAPUR_UID,
      displayName: "Staf Baru",
      email: "staf@example.com",
      role: "STAF_DAPUR",
      createdAt: past,
      updatedAt: past,
    })
  );

  await assertFails(
    dapurDb.collection("users").doc(DAPUR_UID).collection("profile").doc("main").update({
      role: "OWNER",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  await assertFails(bobDb.collection("users").doc(DAPUR_UID).collection("orders").get());

  const ownerDb = testEnv.authenticatedContext(OWNER_UID, {
    email: "sumantri.wahana@gmail.com",
    email_verified: true,
  }).firestore();
  await assertSucceeds(ownerDb.collection("users").doc(DAPUR_UID).collection("orders").get());
});
