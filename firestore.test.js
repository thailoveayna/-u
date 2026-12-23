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
  if (testEnv) {
    await testEnv.cleanup();
  }
});

beforeEach(async () => {
  if (testEnv) {
    await testEnv.clearFirestore();
  }
});

// --- USER SETTINGS TESTS ---

test("Unauthenticated user: denied all reads and writes", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const now = new Date(Date.now() - 1000);

  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice",
      customInstanceUrl: "",
      preferredQuality: "HIGH",
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("likedSongs").get()
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("playlists").get()
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("searchHistory").get()
  );
});

test("UserSettings: owner create, partial update, and security rejections", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 5000);

  // Valid create
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice",
      customInstanceUrl: "https://pipedapi.kavin.rocks",
      preferredQuality: "HIGH",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Valid partial update preserving userId & createdAt
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      customInstanceUrl: "https://pipedapi.adminforge.de",
      preferredQuality: "MEDIUM",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject shadow field
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject future timestamp
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      customInstanceUrl: "",
      updatedAt: new Date(Date.now() + 60000),
    })
  );

  // Reject immutable createdAt mutation
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject invalid enum
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      preferredQuality: "ULTRA_LOSSLESS",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Cross-user isolation
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).update({
      displayName: "Hacked",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

// --- LIKED SONGS TESTS ---

test("LikedSongs: owner CRUD, list query, and cross-user denial", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 2000);

  const likedRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("likedSongs")
    .doc("dQw4w9WgXcQ");

  // Mirror Kotlin map (no @DocumentId `id` field)
  await assertSucceeds(
    likedRef.set({
      trackId: "dQw4w9WgXcQ",
      title: "Midnight Neon Drive",
      artist: "Aura Synth",
      thumbnailUrl: "demo_cover_1",
      durationSec: 214,
      sourceType: "DEMO",
      streamUrl: "https://example.com/track.mp3",
      likedAt: now,
      updatedAt: now,
    })
  );

  // Mirror Kotlin SoundCloud liked song write (SOUNDCLOUD sourceType)
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("likedSongs")
      .doc("sc_123456")
      .set({
        trackId: "sc_123456",
        title: "Saigon Rain Remix",
        artist: "SoundCloud Vietnam",
        thumbnailUrl: "https://i1.sndcdn.com/artworks-example.jpg",
        durationSec: 245,
        sourceType: "SOUNDCLOUD",
        streamUrl: "https://soundcloud.com/example/track",
        likedAt: now,
        updatedAt: now,
      })
  );

  // Reject invalid sourceType enum
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("likedSongs")
      .doc("bad_source")
      .set({
        trackId: "bad_source",
        title: "Invalid Source",
        artist: "Unknown",
        thumbnailUrl: "",
        durationSec: 120,
        sourceType: "SPOTIFY_HACK",
        streamUrl: "",
        likedAt: now,
        updatedAt: now,
      })
  );

  // List subcollection with orderBy (matches Kotlin repository)
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("likedSongs")
      .orderBy("likedAt", "desc")
      .get()
  );

  // Reject extra `@DocumentId` id field on create
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("likedSongs")
      .doc("extra_id_song")
      .set({
        id: "extra_id_song",
        trackId: "extra_id_song",
        title: "Bad",
        artist: "Bad",
        thumbnailUrl: "",
        durationSec: 100,
        sourceType: "PIPED",
        streamUrl: "",
        likedAt: now,
        updatedAt: now,
      })
  );

  // Cross-user read/list/delete denied
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("likedSongs").get()
  );
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("likedSongs")
      .doc("dQw4w9WgXcQ")
      .delete()
  );

  // Owner delete succeeds
  await assertSucceeds(likedRef.delete());
});

// --- PLAYLISTS TESTS ---

test("Playlists: owner CRUD, track array bounds, and cross-user denial", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 4000);

  const plRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("playlists")
    .doc("pl_chill_01");

  await assertSucceeds(
    plRef.set({
      name: "Late Night Glass",
      description: "Ambient synth and chill beats",
      coverUrl: "demo_cover_2",
      tracks: [
        {
          trackId: "demo_1",
          title: "Velvet Horizon",
          artist: "Lumina",
          thumbnailUrl: "demo_cover_1",
          durationSec: 210,
          sourceType: "DEMO",
          streamUrl: "",
        },
      ],
      createdAt: created,
      updatedAt: created,
    })
  );

  // Update playlist name & tracks
  await assertSucceeds(
    plRef.update({
      name: "Late Night Glass Vol. 2",
      tracks: [],
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // List subcollection
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("playlists")
      .orderBy("updatedAt", "desc")
      .get()
  );

  // Reject empty playlist name
  await assertFails(
    plRef.update({
      name: "",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Cross-user denied
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("playlists").get()
  );
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("playlists")
      .doc("pl_chill_01")
      .delete()
  );

  await assertSucceeds(plRef.delete());
});

// --- SEARCH HISTORY TESTS ---

test("SearchHistory: owner create, bump timestamp, list, delete, and cross-user denial", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 3000);

  const entryRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("searchHistory")
    .doc("q_lofi_beats");

  await assertSucceeds(
    entryRef.set({
      query: "lofi beats",
      searchedAt: now,
    })
  );

  // Bump timestamp on repeat search
  await assertSucceeds(
    entryRef.update({
      searchedAt: new Date(Date.now() - 500),
    })
  );

  // Reject mutating immutable query field
  await assertFails(
    entryRef.update({
      query: "different query",
      searchedAt: new Date(Date.now() - 400),
    })
  );

  // List query matching Kotlin repository
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("searchHistory")
      .orderBy("searchedAt", "desc")
      .limit(15)
      .get()
  );

  // Cross-user denied
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("searchHistory").get()
  );

  await assertSucceeds(entryRef.delete());
});

// --- EDGE-CASE SECURITY TESTS ---

test("LikedSongs: update preserves immutable likedAt and rejects non-HTTP streamUrl", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const likedAt = new Date(Date.now() - 5000);
  const ref = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("likedSongs")
    .doc("track_update_test");

  await assertSucceeds(
    ref.set({
      trackId: "track_update_test",
      title: "Original",
      artist: "Aura",
      thumbnailUrl: "demo_cover_1",
      durationSec: 180,
      sourceType: "SOUNDCLOUD",
      streamUrl: "https://soundcloud.com/aura/original",
      likedAt,
      updatedAt: likedAt,
    })
  );

  // Valid update keeping trackId and likedAt
  await assertSucceeds(
    ref.update({
      title: "Remastered",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject mutating likedAt
  await assertFails(
    ref.update({
      likedAt: new Date(Date.now() - 2000),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject non-HTTP(S) streamUrl
  await assertFails(
    ref.update({
      streamUrl: "javascript:alert(1)",
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Playlists: reject > 100 tracks and non-map trailing track entry", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = new Date(Date.now() - 2000);
  const sampleTrack = { id: "t1", title: "Track", artist: "Artist", thumbnailUrl: "", durationSec: 120 };

  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("playlists")
      .doc("pl_too_big")
      .set({
        name: "Huge Playlist",
        description: "",
        coverUrl: "",
        tracks: Array.from({ length: 101 }, () => sampleTrack),
        createdAt: now,
        updatedAt: now,
      })
  );

  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("playlists")
      .doc("pl_bad_tail")
      .set({
        name: "Bad Tail",
        description: "",
        coverUrl: "",
        tracks: [sampleTrack, "not_a_map"],
        createdAt: now,
        updatedAt: now,
      })
  );
});

test("UserSettings: reject invalid customInstanceUrl scheme", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = new Date(Date.now() - 2000);

  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice",
      customInstanceUrl: "file:///etc/passwd",
      preferredQuality: "HIGH",
      createdAt: now,
      updatedAt: now,
    })
  );
});

