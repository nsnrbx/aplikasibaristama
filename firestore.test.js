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
const ADMIN_UID = "admin_789";

function authorizedAdminContext(uid = ALICE_UID) {
  return testEnv.authenticatedContext(uid, {
    email: "insanbarjui@gmail.com",
    email_verified: true,
  });
}

function unauthorizedUserContext(uid = BOB_UID) {
  return testEnv.authenticatedContext(uid, {
    email: "otheruser@gmail.com",
    email_verified: true,
  });
}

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

test("Unauthenticated users are denied reads and writes across all collections", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const past = new Date(Date.now() - 2000);
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("members").get()
  );
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("members")
      .doc("mem_1")
      .set({
        userId: ALICE_UID,
        nia: "22119-001",
        fullName: "Raka Pratama",
        gender: "Putra",
        className: "Kelas 5",
        regu: "Meong Congkok",
        roleInRegu: "Pinru",
        status: "Aktif",
        qrCode: "BARISTAMA:22119-001",
        createdAt: past,
        updatedAt: past,
      })
  );
});

test("UserWorkspace and ScoutMember Kotlin-mirrored create, list, and partial update succeed for owner", async () => {
  const aliceDb = authorizedAdminContext().firestore();
  const created = new Date(Date.now() - 10000);
  const updated = new Date(Date.now() - 1000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Pembina Kencana",
      email: "pembina@example.com",
      workspaceInitialized: true,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("members")
      .doc("mem_1")
      .set({
        userId: ALICE_UID,
        nia: "22119-001",
        fullName: "Raka Pratama",
        gender: "Putra",
        birthPlace: "Bandung",
        birthDate: "2015-04-12",
        className: "Kelas 5",
        regu: "Meong Congkok",
        roleInRegu: "Pinru",
        address: "Jl. Kencana Indah No. 12",
        parentName: "Budi Pratama",
        parentPhone: "081234567890",
        joinDate: "2024-07-15",
        status: "Aktif",
        qrCode: "BARISTAMA:22119-001",
        createdAt: created,
        updatedAt: created,
      })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("members").get()
  );

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("members")
      .doc("mem_1")
      .update({
        roleInRegu: "Wapinru",
        updatedAt: updated,
      })
  );

  // Reject @DocumentId "id" injection on create
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("members")
      .doc("mem_2")
      .set({
        id: "mem_2",
        userId: ALICE_UID,
        nia: "22119-002",
        fullName: "Siti Aisyah",
        gender: "Putri",
        className: "Kelas 5",
        regu: "Bougenville",
        roleInRegu: "Pinru",
        status: "Aktif",
        qrCode: "BARISTAMA:22119-002",
        createdAt: created,
        updatedAt: created,
      })
  );

  // Reject immutable createdAt modification on update
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("members")
      .doc("mem_1")
      .update({
        createdAt: updated,
        updatedAt: updated,
      })
  );

  // Reject shadow field injection
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("members")
      .doc("mem_1")
      .update({
        isVerified: true,
        updatedAt: updated,
      })
  );

  // Reject future timestamp tampering
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("members")
      .doc("mem_3")
      .set({
        userId: ALICE_UID,
        nia: "22119-003",
        fullName: "Bagas Putra",
        gender: "Putra",
        className: "Kelas 4",
        regu: "Meong Congkok",
        roleInRegu: "Anggota",
        status: "Aktif",
        qrCode: "BARISTAMA:22119-003",
        createdAt: new Date(Date.now() + 60000),
        updatedAt: new Date(Date.now() + 60000),
      })
  );
});

test("Cross-user isolation blocks Bob from reading or modifying Alice's data", async () => {
  const past = new Date(Date.now() - 5000);
  await testEnv.withSecurityRulesDisabled(async (context) => {
    const db = context.firestore();
    await db.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice",
      workspaceInitialized: true,
      createdAt: past,
      updatedAt: past,
    });
    await db
      .collection("users")
      .doc(ALICE_UID)
      .collection("members")
      .doc("mem_1")
      .set({
        userId: ALICE_UID,
        nia: "22119-001",
        fullName: "Raka Pratama",
        gender: "Putra",
        className: "Kelas 5",
        regu: "Meong Congkok",
        roleInRegu: "Pinru",
        status: "Aktif",
        qrCode: "BARISTAMA:22119-001",
        createdAt: past,
        updatedAt: past,
      });
  });

  const bobDb = unauthorizedUserContext().firestore();
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("members").get()
  );
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("members")
      .doc("mem_1")
      .update({ fullName: "Hijacked", updatedAt: new Date(Date.now() - 1000) })
  );
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("members")
      .doc("mem_1")
      .delete()
  );
  // Unauthorized Google email cannot even initialize its own admin workspace
  await assertFails(
    bobDb.collection("users").doc(BOB_UID).set({
      userId: BOB_UID,
      displayName: "Unauthorized User",
      email: "otheruser@gmail.com",
      workspaceInitialized: true,
      createdAt: past,
      updatedAt: past,
    })
  );
});

test("Email spoofing test: unverified admin email is rejected, verified admin succeeds", async () => {
  const past = new Date(Date.now() - 5000);
  await testEnv.withSecurityRulesDisabled(async (context) => {
    await context
      .firestore()
      .collection("users")
      .doc(ALICE_UID)
      .collection("announcements")
      .doc("ann_1")
      .set({
        userId: ALICE_UID,
        title: "Latihan Mingguan",
        body: "Hadir pukul 14.00",
        author: "Pembina",
        date: "2026-12-05",
        pinned: true,
        createdAt: past,
        updatedAt: past,
      });
  });

  const spoofedDb = testEnv
    .authenticatedContext("spoof_uid", {
      email: "InsanBarjui@gmail.com",
      email_verified: false,
    })
    .firestore();
  await assertFails(
    spoofedDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("announcements")
      .doc("ann_1")
      .get()
  );

  const verifiedAdminDb = testEnv
    .authenticatedContext(ADMIN_UID, {
      email: "InsanBarjui@gmail.com",
      email_verified: true,
    })
    .firestore();
  await assertSucceeds(
    verifiedAdminDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("announcements")
      .doc("ann_1")
      .get()
  );
});

test("All secondary collections accept valid Kotlin payloads and enforce constraints", async () => {
  const aliceDb = authorizedAdminContext().firestore();
  const base = aliceDb.collection("users").doc(ALICE_UID);
  const past = new Date(Date.now() - 3000);

  await assertSucceeds(
    base.collection("staffAccounts").doc("st_1").set({
      userId: ALICE_UID,
      username: "pembina1",
      pinCode: "1234",
      fullName: "Kak Andi",
      role: "PEMBINA",
      active: true,
      createdAt: past,
      updatedAt: past,
    })
  );

  await assertSucceeds(
    base.collection("attendanceSessions").doc("ses_1").set({
      userId: ALICE_UID,
      date: "2026-12-01",
      topic: "Semaphore & Tali Temali",
      reguFilter: "Semua",
      classFilter: "Semua",
      createdBy: "Kak Andi",
      createdAt: past,
      updatedAt: past,
    })
  );

  await assertSucceeds(
    base.collection("attendanceRecords").doc("rec_1").set({
      userId: ALICE_UID,
      sessionId: "ses_1",
      memberId: "mem_1",
      date: "2026-12-01",
      status: "HADIR",
      note: "",
      createdAt: past,
      updatedAt: past,
    })
  );

  await assertSucceeds(
    base.collection("learningMaterials").doc("mat_1").set({
      userId: ALICE_UID,
      title: "Dasa Darma Pramuka",
      category: "A. Pengetahuan Kepramukaan",
      description: "Sepuluh pedoman moral anggota Pramuka",
      objectives: "Memahami dan mengamalkan Dasa Darma",
      content: "1. Takwa kepada Tuhan Yang Maha Esa...",
      completed: false,
      createdBy: "Kak Andi",
      createdAt: past,
      updatedAt: past,
    })
  );

  await assertSucceeds(
    base.collection("quizQuestions").doc("q_1").set({
      userId: ALICE_UID,
      category: "Pengetahuan kepramukaan",
      questionType: "Pilihan Ganda",
      prompt: "Siapakah Bapak Pandu Dunia?",
      options: ["Baden-Powell", "Sri Sultan HB IX", "Ki Hajar Dewantara", "Soedirman"],
      correctAnswer: "Baden-Powell",
      explanation: "Robert Baden-Powell mendirikan gerakan kepanduan pada 1907.",
      createdAt: past,
      updatedAt: past,
    })
  );

  await assertSucceeds(
    base.collection("quizAttempts").doc("qa_1").set({
      userId: ALICE_UID,
      participantName: "Raka Pratama",
      category: "Pengetahuan kepramukaan",
      score: 90,
      totalQuestions: 10,
      durationSeconds: 120,
      createdAt: past,
    })
  );

  await assertSucceeds(
    base.collection("agendaEvents").doc("ag_1").set({
      userId: ALICE_UID,
      title: "Latihan Rutin Jumat",
      category: "Latihan rutin",
      date: "2026-12-04",
      time: "14:00 - 16:00",
      location: "Lapangan SDN Kencana Indah 02",
      picName: "Kak Andi",
      status: "Terjadwal",
      reminderEnabled: true,
      createdAt: past,
      updatedAt: past,
    })
  );

  await assertSucceeds(
    base.collection("assessments").doc("as_1").set({
      userId: ALICE_UID,
      memberId: "mem_1",
      date: "2026-12-01",
      periodLabel: "Semester Ganjil 2026",
      characterScores: { Kedisiplinan: 4, "Tanggung jawab": 3 },
      knowledgeScores: { "Pengetahuan kepramukaan": 4 },
      skillScores: { Semaphore: 3, Morse: 4 },
      averageScore: 3.6,
      coachNotes: "Sangat aktif dan disiplin",
      evaluatorName: "Kak Andi",
      createdAt: past,
      updatedAt: past,
    })
  );

  await assertSucceeds(
    base.collection("achievements").doc("ach_1").set({
      userId: ALICE_UID,
      title: "Juara 1 Lomba PBB",
      level: "Kwartir Ranting Rancaekek",
      date: "2026-10-18",
      participantOrRegu: "Regu Meong Congkok",
      competitionCategory: "PBB & Yel-Yel",
      rank: "Juara 1",
      createdAt: past,
      updatedAt: past,
    })
  );

  await assertSucceeds(
    base.collection("inventoryItems").doc("inv_1").set({
      userId: ALICE_UID,
      name: "Tenda Regu Kapasitas 8",
      category: "Perlengkapan perkemahan",
      quantity: 4,
      availableQty: 4,
      condition: "Baik",
      storageLocation: "Gudang Pramuka Gudep 22.119",
      createdAt: past,
      updatedAt: past,
    })
  );

  await assertSucceeds(
    base.collection("inventoryTransactions").doc("tx_1").set({
      userId: ALICE_UID,
      itemId: "inv_1",
      itemName: "Tenda Regu Kapasitas 8",
      txType: "PINJAM",
      quantity: 1,
      borrowerOrNote: "Regu Meong Congkok",
      date: "2026-12-01",
      createdAt: past,
    })
  );

  await assertSucceeds(
    base.collection("galleryPhotos").doc("gal_1").set({
      userId: ALICE_UID,
      title: "Latihan Pioneering",
      date: "2026-11-20",
      category: "Latihan rutin",
      presetKey: "activity",
      createdAt: past,
      updatedAt: past,
    })
  );

  // Reject inventory item where availableQty > quantity
  await assertFails(
    base.collection("inventoryItems").doc("inv_bad").set({
      userId: ALICE_UID,
      name: "Kompas Bidik",
      category: "Perlengkapan latihan",
      quantity: 2,
      availableQty: 5,
      condition: "Baik",
      storageLocation: "Lemari Alat",
      createdAt: past,
      updatedAt: past,
    })
  );
});

test("memberLogins allows owner/admin writes, unauthenticated single get, and denies unauthenticated list or tampering", async () => {
  const aliceDb = authorizedAdminContext().firestore();
  const bobDb = unauthorizedUserContext().firestore();
  const adminDb = testEnv
    .authenticatedContext(ADMIN_UID, {
      email: "InsanBarjui@gmail.com",
      email_verified: true,
    })
    .firestore();
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const past = new Date(Date.now() - 4000);
  const updated = new Date(Date.now() - 1000);
  const loginKey = "a1b2c3d4e5f6a1b2c3d4e5f6a1b2c3d4e5f6a1b2c3d4e5f6a1b2c3d4e5f6a1b2";

  // Owner creates memberLogin index document
  await assertSucceeds(
    aliceDb.collection("memberLogins").doc(loginKey).set({
      hostUserId: ALICE_UID,
      staffId: "st_student_1",
      username: "raka22",
      fullName: "Raka Pratama",
      role: "ANGGOTA",
      linkedMemberId: "mem_1",
      active: true,
      createdAt: past,
      updatedAt: past,
    })
  );

  // Unauthenticated student can fetch exact hashed loginKey (get), but cannot list collection
  await assertSucceeds(unauthDb.collection("memberLogins").doc(loginKey).get());
  await assertFails(unauthDb.collection("memberLogins").get());
  await assertFails(bobDb.collection("memberLogins").get());
  await assertSucceeds(adminDb.collection("memberLogins").get());

  // Unauthenticated or cross-user writes/deletes fail
  await assertFails(
    unauthDb.collection("memberLogins").doc(loginKey).update({
      active: false,
      updatedAt: updated,
    })
  );
  await assertFails(
    bobDb.collection("memberLogins").doc(loginKey).update({
      fullName: "Hijacked",
      updatedAt: updated,
    })
  );
  await assertFails(bobDb.collection("memberLogins").doc(loginKey).delete());

  // Owner updates and deletes cleanly
  await assertSucceeds(
    aliceDb.collection("memberLogins").doc(loginKey).update({
      fullName: "Raka Pratama Putra",
      linkedMemberId: "",
      updatedAt: updated,
    })
  );
  await assertSucceeds(aliceDb.collection("memberLogins").doc(loginKey).delete());
});

test("Verified online student portal allows scoped reads and quiz attempt creation while blocking admin rosters and writes", async () => {
  const past = new Date(Date.now() - 5000);
  await testEnv.withSecurityRulesDisabled(async (context) => {
    const db = context.firestore();
    await db.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Admin Gudep",
      workspaceInitialized: true,
      createdAt: past,
      updatedAt: past,
    });
    await db
      .collection("users")
      .doc(ALICE_UID)
      .collection("members")
      .doc("mem_1")
      .set({
        userId: ALICE_UID,
        nia: "22119-001",
        fullName: "Raka Pratama",
        gender: "Putra",
        className: "Kelas 5",
        regu: "Meong Congkok",
        roleInRegu: "Pinru",
        status: "Aktif",
        qrCode: "BARISTAMA:22119-001",
        createdAt: past,
        updatedAt: past,
      });
    await db
      .collection("users")
      .doc(ALICE_UID)
      .collection("staffAccounts")
      .doc("st_1")
      .set({
        userId: ALICE_UID,
        username: "raka22",
        pinCode: "1234",
        fullName: "Raka Pratama",
        role: "ANGGOTA",
        linkedMemberId: "mem_1",
        active: true,
        createdAt: past,
        updatedAt: past,
      });
    await db
      .collection("users")
      .doc(ALICE_UID)
      .collection("learningMaterials")
      .doc("mat_1")
      .set({
        userId: ALICE_UID,
        title: "Kode Morse",
        category: "B. Keterampilan & Teknik",
        description: "Dasar sandi morse",
        objectives: "Membaca huruf dasar morse",
        content: "A = .-",
        completed: false,
        createdBy: "Pembina",
        createdAt: past,
        updatedAt: past,
      });
    await db
      .collection("users")
      .doc(ALICE_UID)
      .collection("appConfig")
      .doc("default_config")
      .set({
        userId: ALICE_UID,
        appName: "Baristama",
        appSubtitle: "Sistem Pramuka",
        schoolName: "SDN Kencana Indah 02",
        gudepNumber: "22.119-22.120",
        kwarranName: "Rancaekek",
        reguPutraName: "Meong Congkok",
        reguPutriName: "Bougenville",
        tagline: "Pramuka Aktif",
        themeColorKey: "MERAH",
        themeMode: "SYSTEM",
        studentAllowLearning: true,
        studentAllowQuiz: true,
        studentAllowAgenda: true,
        studentAllowAssessment: true,
        studentAllowAchievements: true,
        studentAllowGallery: true,
        studentAllowQrCard: true,
        createdAt: past,
        updatedAt: past,
      });
  });

  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const aliceBase = unauthDb.collection("users").doc(ALICE_UID);

  // Scoped single member get succeeds (linked KTA), full roster list fails
  await assertSucceeds(aliceBase.collection("members").doc("mem_1").get());
  await assertFails(aliceBase.collection("members").get());

  // Admin-only collections remain strictly blocked
  await assertFails(aliceBase.collection("staffAccounts").get());
  await assertFails(aliceBase.collection("staffAccounts").doc("st_1").get());
  await assertFails(aliceBase.collection("inventoryItems").get());

  // Student-portal public workspace collections can be read when workspace exists
  await assertSucceeds(aliceBase.collection("learningMaterials").get());
  await assertSucceeds(aliceBase.collection("appConfig").get());
  await assertSucceeds(aliceBase.collection("agendaEvents").get());
  await assertSucceeds(aliceBase.collection("assessments").get());
  await assertSucceeds(aliceBase.collection("attendanceSessions").get());
  await assertSucceeds(aliceBase.collection("attendanceRecords").get());

  // Student can update own biodata + Base64 photoUri, but cannot alter className/status/roleInRegu
  await assertSucceeds(
    aliceBase.collection("members").doc("mem_1").update({
      birthPlace: "Bandung",
      birthDate: "15-04-2015",
      parentName: "Ibu Rina",
      parentPhone: "08123456789",
      address: "Rancaekek",
      photoUri: "data:image/jpeg;base64,AAAA",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(
    aliceBase.collection("members").doc("mem_1").update({
      status: "Alumni",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Student can submit QR check-in (HADIR only, matching sessionId_memberId & existing session)
  await testEnv.withSecurityRulesDisabled(async (context) => {
    await context
      .firestore()
      .collection("users")
      .doc(ALICE_UID)
      .collection("attendanceSessions")
      .doc("ses_live")
      .set({
        userId: ALICE_UID,
        date: "03-12-2026",
        topic: "Latihan Tali Temali",
        reguFilter: "Semua",
        classFilter: "Semua",
        createdBy: "Pembina",
        createdAt: past,
        updatedAt: past,
      });
  });

  await assertSucceeds(
    aliceBase.collection("attendanceRecords").doc("ses_live_mem_1").set({
      userId: ALICE_UID,
      sessionId: "ses_live",
      memberId: "mem_1",
      date: "03-12-2026",
      status: "HADIR",
      note: "Hadir via Scan QR (Raka Pratama)",
      createdAt: past,
      updatedAt: past,
    })
  );
  await assertFails(
    aliceBase.collection("attendanceRecords").doc("ses_live_mem_2").set({
      userId: ALICE_UID,
      sessionId: "ses_live",
      memberId: "mem_2",
      date: "03-12-2026",
      status: "ALPA",
      note: "Tampered",
      createdAt: past,
      updatedAt: past,
    })
  );

  // Student can submit quizAttempts, cannot update/delete or tamper with admin collections
  await assertSucceeds(
    aliceBase.collection("quizAttempts").doc("qa_student_1").set({
      userId: ALICE_UID,
      participantName: "Raka Pratama",
      category: "Pengetahuan kepramukaan",
      score: 80,
      totalQuestions: 10,
      durationSeconds: 95,
      createdAt: past,
    })
  );
  await assertFails(
    aliceBase.collection("quizAttempts").doc("qa_student_1").delete()
  );
  await assertFails(
    aliceBase.collection("learningMaterials").doc("mat_1").update({
      title: "Tampered",
      updatedAt: past,
    })
  );
  await assertFails(
    aliceBase.collection("appConfig").doc("default_config").update({
      appName: "Tampered",
      updatedAt: past,
    })
  );
});

test("PDF learning materials, pdfChunks, trophyCount, and 7 custom appConfig images succeed for owner", async () => {
  const aliceDb = authorizedAdminContext().firestore();
  const base = aliceDb.collection("users").doc(ALICE_UID);
  const past = new Date(Date.now() - 3000);

  await assertSucceeds(
    base.collection("learningMaterials").doc("mat_pdf").set({
      userId: ALICE_UID,
      title: "Buku Saku Penggalang",
      category: "A. Pengetahuan Kepramukaan",
      description: "Materi PDF resmi gudep",
      objectives: "Mempelajari SKU Penggalang",
      content: "Materi PDF: sku_penggalang.pdf",
      pdfFileName: "sku_penggalang.pdf",
      pdfPageCount: 12,
      pdfData: "",
      pdfChunkCount: 1,
      completed: false,
      createdBy: "Pembina",
      createdAt: past,
      updatedAt: past,
    })
  );

  await assertSucceeds(
    base
      .collection("learningMaterials")
      .doc("mat_pdf")
      .collection("pdfChunks")
      .doc("0")
      .set({
        userId: ALICE_UID,
        materialId: "mat_pdf",
        chunkIndex: 0,
        chunkData: "JVBERi0xLjQK",
        createdAt: past,
      })
  );

  await assertSucceeds(
    base.collection("achievements").doc("ach_multi").set({
      userId: ALICE_UID,
      title: "LT-II Kwarran Rancaekek",
      level: "Kwartir Ranting",
      date: "18-10-2026",
      participantOrRegu: "Regu Meong Congkok",
      competitionCategory: "LT-II",
      rank: "Juara Umum",
      trophyCount: 4,
      description: "Meraih 4 piala dari berbagai mata lomba",
      photoUri: "data:image/jpeg;base64,AAAA",
      certificateNote: "Piagam resmi",
      createdAt: past,
      updatedAt: past,
    })
  );

  await assertSucceeds(
    base.collection("appConfig").doc("main").set({
      userId: ALICE_UID,
      appName: "Baristama",
      appSubtitle: "Scout Management System",
      schoolName: "SDN Kencana Indah 02",
      gudepNumber: "22.119-22.120",
      kwarranName: "Rancaekek",
      reguPutraName: "Meong Congkok",
      reguPutriName: "Bougenville",
      tagline: "Aktif, Kreatif, Berkarakter.",
      heroBannerNote: "",
      customLogoUri: "data:image/jpeg;base64,AAAA",
      customHeroBannerUri: "data:image/jpeg;base64,BBBB",
      customLearningImageUri: "data:image/jpeg;base64,CCCC",
      customQuizImageUri: "data:image/jpeg;base64,DDDD",
      customAgendaImageUri: "data:image/jpeg;base64,EEEE",
      customAchievementsImageUri: "data:image/jpeg;base64,FFFF",
      customGalleryFallbackUri: "data:image/jpeg;base64,GGGG",
      themeColorKey: "MERAH",
      themeMode: "SYSTEM",
      studentAllowLearning: true,
      studentAllowQuiz: true,
      studentAllowAgenda: true,
      studentAllowAssessment: true,
      studentAllowAchievements: true,
      studentAllowGallery: true,
      studentAllowQrCard: true,
      appUpdateUrl: "https://drive.google.com/file/d/sample/view",
      latestAppVersionCode: 14,
      latestAppVersionName: "2.12",
      appApkFileName: "Baristama-v2.12.apk",
      appApkFileSizeBytes: 33554432,
      appApkChunkCount: 75,
      appApkUpdateId: "apk_14",
      createdAt: past,
      updatedAt: past,
    })
  );

  await assertFails(
    base.collection("appConfig").doc("main").update({
      latestAppVersionCode: 0,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  await assertSucceeds(
    base.collection("quizQuestions").doc("q_photo").set({
      userId: ALICE_UID,
      category: "Pengetahuan kepramukaan",
      questionType: "Pilihan Ganda",
      prompt: "Perhatikan foto simpul di bawah ini!",
      options: ["Simpul Mati", "Simpul Pangkal", "Simpul Jangkar"],
      correctAnswer: "Simpul Mati",
      explanation: "Digunakan untuk menyambung dua tali sama besar.",
      photoUri: "data:image/webp;base64,AAAA",
      createdAt: past,
      updatedAt: past,
    })
  );

  await assertSucceeds(
    base.collection("quizQuestions").doc("q_photo").update({
      photoUri: "",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Atomic attendance session + records WriteBatch create and subsequent batch update succeed", async () => {
  const aliceDb = authorizedAdminContext().firestore();
  const base = aliceDb.collection("users").doc(ALICE_UID);
  const past = new Date(Date.now() - 4000);
  const updated = new Date(Date.now() - 1000);

  // 1. Atomic WriteBatch for brand-new session + multiple attendance records
  const createBatch = aliceDb.batch();
  const sesRef = base.collection("attendanceSessions").doc("ses_batch");
  createBatch.set(sesRef, {
    userId: ALICE_UID,
    date: "04-12-2026",
    topic: "Latihan Semaphore & Sandi",
    reguFilter: "Semua",
    classFilter: "Semua",
    createdBy: "Kak Pembina",
    createdAt: past,
    updatedAt: past,
  });
  createBatch.set(base.collection("attendanceRecords").doc("ses_batch_mem_1"), {
    userId: ALICE_UID,
    sessionId: "ses_batch",
    memberId: "mem_1",
    date: "04-12-2026",
    status: "HADIR",
    note: "",
    createdAt: past,
    updatedAt: past,
  });
  createBatch.set(base.collection("attendanceRecords").doc("ses_batch_mem_2"), {
    userId: ALICE_UID,
    sessionId: "ses_batch",
    memberId: "mem_2",
    date: "04-12-2026",
    status: "IZIN",
    note: "Izin sakit perut",
    createdAt: past,
    updatedAt: past,
  });
  createBatch.set(base.collection("attendanceRecords").doc("ses_batch_mem_3"), {
    userId: ALICE_UID,
    sessionId: "ses_batch",
    memberId: "mem_3",
    date: "04-12-2026",
    status: "ALPA",
    note: "",
    createdAt: past,
    updatedAt: past,
  });
  await assertSucceeds(createBatch.commit());

  // 2. Subsequent edit: update existing session, batch update existing records + set newly added member
  await assertSucceeds(
    sesRef.update({
      topic: "Latihan Semaphore & Sandi (Revisi)",
      updatedAt: updated,
    })
  );

  const updateBatch = aliceDb.batch();
  updateBatch.update(base.collection("attendanceRecords").doc("ses_batch_mem_2"), {
    status: "HADIR",
    note: "Menyusul hadir",
    date: "04-12-2026",
    updatedAt: updated,
  });
  updateBatch.update(base.collection("attendanceRecords").doc("ses_batch_mem_3"), {
    status: "SAKIT",
    note: "Demam",
    date: "04-12-2026",
    updatedAt: updated,
  });
  updateBatch.set(base.collection("attendanceRecords").doc("ses_batch_mem_4"), {
    userId: ALICE_UID,
    sessionId: "ses_batch",
    memberId: "mem_4",
    date: "04-12-2026",
    status: "HADIR",
    note: "",
    createdAt: updated,
    updatedAt: updated,
  });
  await assertSucceeds(updateBatch.commit());

  const recSnap = await assertSucceeds(
    base.collection("attendanceRecords").where("sessionId", "==", "ses_batch").get()
  );
  if (recSnap.size !== 4) {
    throw new Error(`Expected 4 attendance records for ses_batch, got ${recSnap.size}`);
  }
});

test("memberPresence allows student heartbeat writes, Admin/owner reads, and blocks unauthenticated reads or deletes", async () => {
  const past = new Date(Date.now() - 4000);
  const updated = new Date(Date.now() - 1000);
  await testEnv.withSecurityRulesDisabled(async (context) => {
    await context.firestore().collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Admin Gudep",
      workspaceInitialized: true,
      createdAt: past,
      updatedAt: past,
    });
  });

  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const aliceDb = authorizedAdminContext().firestore();
  const bobDb = unauthorizedUserContext().firestore();
  const presenceRef = unauthDb.collection("users").doc(ALICE_UID).collection("memberPresence").doc("mem_1");

  await assertSucceeds(
    presenceRef.set({
      userId: ALICE_UID,
      memberId: "mem_1",
      staffId: "st_1",
      fullName: "Raka Pratama",
      online: true,
      lastActiveAt: past,
      updatedAt: past,
    })
  );

  await assertSucceeds(
    presenceRef.update({
      online: false,
      lastActiveAt: updated,
      updatedAt: updated,
    })
  );

  // Unauthenticated or other non-admin user cannot list/read/delete presence
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("memberPresence").get());
  await assertFails(presenceRef.get());
  await assertFails(presenceRef.delete());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("memberPresence").get());

  // Workspace owner (Admin) can list and delete presence
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("memberPresence").get());
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("memberPresence").doc("mem_1").delete()
  );
});

test("appUpdates and APK chunks allow Admin upload/delete, student workspace read, and block unauthorized writes", async () => {
  const past = new Date(Date.now() - 4000);
  await testEnv.withSecurityRulesDisabled(async (context) => {
    await context.firestore().collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Admin Gudep",
      workspaceInitialized: true,
      createdAt: past,
      updatedAt: past,
    });
  });

  const aliceDb = authorizedAdminContext().firestore();
  const bobDb = unauthorizedUserContext().firestore();
  const unauthDb = testEnv.unauthenticatedContext().firestore();

  const updateRef = aliceDb.collection("users").doc(ALICE_UID).collection("appUpdates").doc("apk_14");
  await assertSucceeds(
    updateRef.set({
      userId: ALICE_UID,
      updateId: "apk_14",
      fileName: "Baristama-2.12.apk",
      fileSizeBytes: 34000000,
      versionCode: 20261207,
      versionName: "2.12",
      chunkCount: 115,
      createdAt: past,
      updatedAt: past,
    })
  );

  await assertSucceeds(
    updateRef.collection("chunks").doc("114").set({
      userId: ALICE_UID,
      updateId: "apk_14",
      chunkIndex: 114,
      chunkData: "UEsDBBQAAAAIA",
      createdAt: past,
    })
  );

  // Admin can update appConfig/main with newly uploaded APK fields
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("appConfig").doc("main").set({
      userId: ALICE_UID,
      appName: "Baristama",
      appSubtitle: "Scout Management System",
      schoolName: "SDN Kencana Indah 02",
      gudepNumber: "22.119-22.120",
      kwarranName: "Rancaekek",
      reguPutraName: "Meong Congkok",
      reguPutriName: "Bougenville",
      tagline: "Aktif, Kreatif, Berkarakter.",
      themeColorKey: "MERAH",
      themeMode: "SYSTEM",
      studentAllowLearning: true,
      studentAllowQuiz: true,
      studentAllowAgenda: true,
      studentAllowAssessment: true,
      studentAllowAchievements: true,
      studentAllowGallery: true,
      studentAllowQrCard: true,
      latestAppVersionCode: 14,
      latestAppVersionName: "2.12",
      appApkFileName: "",
      appApkFileSizeBytes: 0,
      appApkChunkCount: 0,
      appApkUpdateId: "",
      createdAt: past,
      updatedAt: past,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("appConfig").doc("main").update({
      appName: "Baristama",
      appSubtitle: "Scout Management System",
      schoolName: "SDN Kencana Indah 02",
      gudepNumber: "22.119-22.120",
      kwarranName: "Rancaekek",
      reguPutraName: "Meong Congkok",
      reguPutriName: "Bougenville",
      tagline: "Aktif, Kreatif, Berkarakter.",
      heroBannerNote: "",
      customLogoUri: "",
      customHeroBannerUri: "",
      customLearningImageUri: "",
      customQuizImageUri: "",
      customAgendaImageUri: "",
      customAchievementsImageUri: "",
      customGalleryFallbackUri: "",
      themeColorKey: "MERAH",
      themeMode: "SYSTEM",
      studentAllowLearning: true,
      studentAllowQuiz: true,
      studentAllowAgenda: true,
      studentAllowAssessment: true,
      studentAllowAchievements: true,
      studentAllowGallery: true,
      studentAllowQrCard: true,
      learningCategories: ["A. Pengetahuan Kepramukaan"],
      quizCategories: ["Pengetahuan kepramukaan"],
      agendaCategories: ["Latihan rutin"],
      inventoryCategories: ["Perlengkapan perkemahan"],
      quizQuestionCounts: [5, 8, 12],
      appUpdateUrl: "",
      latestAppVersionCode: 20261207,
      latestAppVersionName: "2.12",
      appApkFileName: "Baristama-2.12.apk",
      appApkFileSizeBytes: 34000000,
      appApkChunkCount: 115,
      appApkUpdateId: "apk_14",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Student PIN session (workspaceExists) & public reader can download APK metadata and chunks
  await assertSucceeds(
    unauthDb.collection("users").doc(ALICE_UID).collection("appUpdates").doc("apk_14").get()
  );
  await assertSucceeds(
    unauthDb.collection("users").doc(ALICE_UID).collection("appUpdates").doc("apk_14").collection("chunks").doc("114").get()
  );

  // Also allow larger chunk count up to 1200 chunks (450 KB chunks -> up to 540 MB)
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("appUpdates").doc("apk_16").set({
      userId: ALICE_UID,
      updateId: "apk_16",
      fileName: "Baristama-2.14.apk",
      fileSizeBytes: 520000000,
      versionCode: 16,
      versionName: "2.14",
      chunkCount: 1156,
      createdAt: past,
      updatedAt: past,
    })
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("appUpdates").doc("apk_16").collection("chunks").doc("1155").set({
      userId: ALICE_UID,
      updateId: "apk_16",
      chunkIndex: 1155,
      chunkData: "UEsDBBQAAAAIA",
      createdAt: past,
    })
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("appConfig").doc("main").update({
      appApkFileName: "Baristama-2.14.apk",
      appApkFileSizeBytes: 520000000,
      appApkChunkCount: 1156,
      appApkUpdateId: "apk_16",
      studentAllowSkuSkk: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );
  // Exceeding 1200 chunks is still rejected by rules
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("appUpdates").doc("apk_bad").set({
      userId: ALICE_UID,
      updateId: "apk_bad",
      fileName: "TooBig.apk",
      fileSizeBytes: 550000000,
      versionCode: 99,
      versionName: "9.9",
      chunkCount: 1201,
      createdAt: past,
      updatedAt: past,
    })
  );

  // Unauthorized users / students cannot overwrite or delete APK updates
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("appUpdates").doc("apk_14").delete()
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("appUpdates").doc("apk_14").collection("chunks").doc("0").set({
      userId: ALICE_UID,
      updateId: "apk_14",
      chunkIndex: 0,
      chunkData: "AAAA",
      createdAt: past,
    })
  );

  // Admin can delete chunks & parent update doc
  await assertSucceeds(updateRef.collection("chunks").doc("114").delete());
  await assertSucceeds(updateRef.delete());
});

test("staffAccounts and memberLogins allow full Admin edit lifecycle (username, pin, role, active, linkedMemberId)", async () => {
  const aliceDb = authorizedAdminContext().firestore();
  const base = aliceDb.collection("users").doc(ALICE_UID);
  const created = new Date(Date.now() - 8000);
  const t1 = new Date(Date.now() - 4000);
  const t2 = new Date(Date.now() - 1000);

  // Create staff account without linkedMemberId
  const staffRef = base.collection("staffAccounts").doc("st_edit_1");
  await assertSucceeds(
    staffRef.set({
      userId: ALICE_UID,
      username: "raffa01",
      pinCode: "1234",
      fullName: "Raffa Pratama",
      role: "ANGGOTA",
      active: true,
      createdAt: created,
      updatedAt: created,
    })
  );

  const oldLoginRef = aliceDb.collection("memberLogins").doc("hash_old_key");
  await assertSucceeds(
    oldLoginRef.set({
      hostUserId: ALICE_UID,
      staffId: "st_edit_1",
      username: "raffa01",
      fullName: "Raffa Pratama",
      role: "ANGGOTA",
      linkedMemberId: "",
      active: true,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Update same memberLogins entry (e.g. linking member and toggling active)
  await assertSucceeds(
    oldLoginRef.update({
      staffId: "st_edit_1",
      username: "raffa01",
      fullName: "Raffa Pratama",
      role: "ANGGOTA",
      linkedMemberId: "mem_1",
      active: false,
      updatedAt: t1,
    })
  );

  // Update staffAccount: username, pinCode, fullName, role, linkedMemberId, active
  await assertSucceeds(
    staffRef.update({
      username: "raffabaru",
      pinCode: "9876",
      fullName: "Raffa Ahmad",
      role: "PEMBINA",
      linkedMemberId: "mem_1",
      active: true,
      updatedAt: t1,
    })
  );

  // Unlink linkedMemberId back to empty string and change role back to ANGGOTA
  await assertSucceeds(
    staffRef.update({
      username: "raffabaru",
      pinCode: "9876",
      fullName: "Raffa Ahmad",
      role: "ANGGOTA",
      linkedMemberId: "",
      active: true,
      updatedAt: t2,
    })
  );

  // Delete stale memberLogin and create new login key
  await assertSucceeds(oldLoginRef.delete());
  await assertSucceeds(
    aliceDb.collection("memberLogins").doc("hash_new_key").set({
      hostUserId: ALICE_UID,
      staffId: "st_edit_1",
      username: "raffabaru",
      fullName: "Raffa Ahmad",
      role: "ANGGOTA",
      linkedMemberId: "",
      active: true,
      createdAt: t2,
      updatedAt: t2,
    })
  );
});

test("skuSkkItems, pdfChunks, and skuSkkStatuses support Admin table management and student read-only sync", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, {
    email: "InsanBarjui@gmail.com",
    email_verified: true,
  }).firestore();
  const bobDb = unauthorizedUserContext().firestore();
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const created = new Date(Date.now() - 8000);
  const updated = new Date(Date.now() - 2000);

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Admin Gudep",
      workspaceInitialized: true,
      createdAt: created,
      updatedAt: created,
    });
  });

  const itemRef = aliceDb.collection("users").doc(ALICE_UID).collection("skuSkkItems").doc("sku_ramu_1");
  await assertSucceeds(
    itemRef.set({
      userId: ALICE_UID,
      orderNo: 1,
      pointTitle: "Mampu melafalkan Dasa Darma Pramuka dengan lancar",
      category: "SKU Ramu",
      materialNote: "Hafalan 10 butir Dasa Darma",
      pdfFileName: "dasa_darma.pdf",
      pdfPageCount: 4,
      pdfData: "JVBERi0xLjQK",
      pdfChunkCount: 0,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    itemRef.update({
      orderNo: 2,
      pointTitle: "Mampu mengirim isyarat Semaphore & Morse dasar",
      category: "SKU Rakit",
      materialNote: "Panduan lengkap Semaphore",
      pdfFileName: "semaphore_rakit.pdf",
      pdfPageCount: 14,
      pdfData: "",
      pdfChunkCount: 1,
      updatedAt: updated,
    })
  );

  await assertSucceeds(
    itemRef.collection("pdfChunks").doc("0").set({
      userId: ALICE_UID,
      itemId: "sku_ramu_1",
      chunkIndex: 0,
      chunkData: "JVBERi0xLjQK",
      createdAt: created,
    })
  );

  const skkRef = aliceDb.collection("users").doc(ALICE_UID).collection("skuSkkItems").doc("skk_1");
  await assertSucceeds(
    skkRef.set({
      userId: ALICE_UID,
      orderNo: 1,
      pointTitle: "SKK P3K tingkat Purwa",
      category: "SKK",
      materialNote: "Penanganan luka ringan",
      pdfFileName: "",
      pdfPageCount: 0,
      pdfData: "",
      pdfChunkCount: 0,
      createdAt: created,
      updatedAt: created,
    })
  );

  const statusRef = aliceDb.collection("users").doc(ALICE_UID).collection("skuSkkStatuses").doc("mem1_sku_1");
  await assertSucceeds(
    statusRef.set({
      userId: ALICE_UID,
      memberId: "mem1",
      itemId: "sku_ramu_1",
      passed: true,
      evaluatorName: "Kak Pembina",
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    statusRef.update({
      memberId: "mem1",
      itemId: "sku_ramu_1",
      passed: false,
      evaluatorName: "Kak Pembina",
      updatedAt: updated,
    })
  );

  // Student PIN session (workspaceExists) can read SKU/SKK rows, attached PDF chunks, and statuses
  await assertSucceeds(
    unauthDb.collection("users").doc(ALICE_UID).collection("skuSkkItems").get()
  );
  await assertSucceeds(
    unauthDb.collection("users").doc(ALICE_UID).collection("skuSkkItems").doc("sku_ramu_1").collection("pdfChunks").get()
  );
  await assertSucceeds(
    unauthDb.collection("users").doc(ALICE_UID).collection("skuSkkStatuses").get()
  );

  // Students & unauthorized users cannot edit or delete SKU/SKK rows, PDF chunks, or statuses
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("skuSkkItems").doc("sku_ramu_1").update({
      pointTitle: "Tampered",
      updatedAt: updated,
    })
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("skuSkkItems").doc("sku_ramu_1").collection("pdfChunks").doc("0").delete()
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("skuSkkStatuses").doc("mem1_sku_1").update({
      passed: true,
      updatedAt: updated,
    })
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("skuSkkItems").doc("sku_ramu_1").delete()
  );

  await assertSucceeds(itemRef.collection("pdfChunks").doc("0").delete());
  await assertSucceeds(statusRef.delete());
  await assertSucceeds(itemRef.delete());
  await assertSucceeds(skkRef.delete());
});
