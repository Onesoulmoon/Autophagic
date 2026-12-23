# AUTOPHAGIC 2.0 — change log

NOTE: written without an Android SDK. The pure logic (treemap, categories) is unit-tested; everything that
touches Android/Compose/Room is UNCOMPILED. Expect to fix a few compile errors on first build.
First thing to do: Build → Rebuild, then run `./gradlew test`.

## Bugs fixed (found by reading the v8 code)
1. Same file listed twice → "duplicates" of itself. MediaStore Images/Video/Audio/Downloads/Files were queried
   separately and share one _ID space; a photo in Download/ came back under two URIs, hashed identically, and
   was reported as an exact duplicate. Staging the "copy" would have trashed the only file. → one Files query.
2. Recycling never recycled. createTrashRequest() returns a PendingIntent that must be launched for the user to
   confirm; the code created it, discarded it, and reported "N ITEMS METABOLIZED — X RECLAIMED". → real
   confirmation flow (StartIntentSenderForResult); rows are removed and bytes counted only after confirmation.
   Trashed files are reported as "moved to trash" (space returns when Android empties it).
3. A failed or cancelled analysis left its cycle RUNNING forever; every later (incl. daily) run returned early.
   → cycles aborted on failure/cancel, stale ones expire after 6 h.
4. runNow() (expedited work) crashed on Android ≤ 11: getForegroundInfo() was not implemented.
5. Ledger "accumulated" was always 0 (compared the new scan to itself).
6. Every scan ran DELETE FROM biomass_items: hashes, ids and the review queue were lost; hashing then only
   processed the first 500 unhashed files and 100 images per scan, so most files were never compared.
   → incremental upsert, hash invalidated only when size/mtime change, all candidates processed.
7. Dedup read every file fully. → size groups → 64 KB head/tail hash → full SHA-256 only on matches.
8. Visual grouping re-inserted stale row copies: it wiped perceptual hashes and overwrote exact-duplicate groups.
   Threshold 10/64 bits grouped different screenshots of the same UI → 6/64; always a suggestion.
9. pHash decoded full-resolution images (OOM on 50–100 MP photos) and called cos() ~65k times per image.
10. A duplicate group could lose all its copies if every member was staged. → getStagedBatch() always keeps one.
11. Whole-table Flow<List<…>> reloaded every row on every change. → SQL GROUP BY aggregates.
12. Keystore recovery generated a new passphrase and then failed to open the OLD database (crash loop); the
    fallback passphrase was hard-coded in the APK. → database is recreated if it cannot be opened;
    fallback is a random per-device key.
13. allowBackup=true restored an encrypted DB whose key never travels → unopenable DB after restore. Disabled.
14. INTERNET permission removed (local-first). POST_NOTIFICATIONS is now actually requested on Android 13+.
15. fallbackToDestructiveMigration() would silently wipe history on any schema bump. → real migration 2→3.
16. DuplicateGroup.reclaimableBytes reported the whole group as reclaimable when members were not loaded.
17. Pending project clusters piled up on every scan.

## Upgrades (from the spec)
- Scan engine: real filesystem walk (java.nio) with All-files access, MediaStore fallback without it, scan modes
  Quick / Full / Custom / Media / Large, cancel, estimated progress, access errors listed, symlinks skipped.
- Room schema v3: scan_sessions, fs_nodes (recursive dir sizes), scan_issues; batched writes, no per-file UI objects.
- MAP: squarified treemap on Canvas (nested tiles, TYPE/DIR/AGE/SIZE colours, highlight search, pinch zoom,
  double-tap to enter a folder), breadcrumbs, paged explorer list, inspect sheet (open/share/copy path/hash).
- ANALYSIS: category + largest dirs, filtered file list (size/age/type/name), extension breakdown,
  rule-based findings (never "safe to delete"), duplicates, terminal-style report, TXT/CSV/JSON export.
- HISTORY: snapshots (pin/delete, last 6 kept), path-based comparison (new/removed/grown files, folder deltas).
- Review queue → explicit confirmation → trash (media) or permanent delete (stated clearly) → partial failures reported.
- Theme: violet/charcoal Material 3 scheme, semantic treemap palette (never dynamic), small radii.

## Not done yet (spec phases IV/VI)
Copy/move/rename, archive create/extract, archive inspector, media metadata, saved searches, SAF custom folders,
exact-duplicate detection across non-media files, secondary SD-card volumes in MEDIA mode.

## Known limits
- Android never exposes other apps' private data; Android/data is blocked even with All-files access on 11+.
- MANAGE_EXTERNAL_STORAGE needs Play Console justification if you publish there.
- libsqlcipher 4.5.4 is not 16 KB page-size aligned (required for Play on newer targets): upgrade when you raise targetSdk.

## v10 — crash hunt
- NEW: CrashReporter + CrashScreen. Any uncaught exception is written to app-private storage and shown on the
  next launch (SHARE REPORT / CONTINUE). Send me that text.
- FIX (definite crash): the Compare screen used the same LazyColumn key for added files and removed files
  (both are numbered from 1 in different scans) → "Key was already used". Keys are now unique.
- FIX (definite crash): explorer list paging could append the same page twice (or a page from the previous
  folder) → duplicate LazyColumn keys. Paging is now guarded, generation-checked and de-duplicated.
- FIX: background jobs in both ViewModels had no exception handler, so any failure killed the app. They now
  report an error message and log it instead.
- FIX: StorageViewModel opened the encrypted database on the main thread at startup (slow, ANR risk).
- FIX: database-open failures hid the real cause; it is now logged and included in the final exception.
- Your Float→Double fix in TreemapCanvas is kept.

## v11
- FIX (the startup crash): PeriodicWorkRequest combined setRequiresDeviceIdle(true) with setBackoffCriteria();
  WorkManager rejects that ("Cannot set backoff criteria on an idle mode job") and MainViewModel.<init> died.
  Backoff removed; schedule() can no longer throw into callers.

## v12
- Logo: adaptive launcher icon + header image on the SCAN tab (res/drawable-nodpi/ic_launcher_bg.png, autophagic_logo.png).
- NEW  ANALYSIS → APPS: per-app size (app + data + cache) from Android's StorageStatsManager, games filter,
       "Manage" opens the system App info page. Needs the user to allow Usage access. Read-only.
- NEW  SCAN: "Since last scan" card (only when the last two scans are the same mode), "Worth a look" top 3.
- NEW  Findings: Android's trash (.trashed-*) and temporary files (.tmp/.part/.crdownload).
- UI   Bigger type scale (+3 sp on small styles), lighter secondary text, roomier rows, SCAN screen reduced to one
       action + summary, Analysis reduced from 7 tabs to 5, duplicates tools grouped under one tab,
       types merged into Overview, export collapsed behind one button.
- FIX  Duplicate groups showed an internal id ("36683") instead of the file name.
- FIX  "Safe to metabolize" label on redundant files (a claim we cannot make) → "Review before removing".
- FIX  Largest folders no longer repeat the same size three times (Download → Quick Share → Terminus).
- FIX  Scan root shown as "Internal storage" instead of "0".
- FIX  StorageViewModel still opened the encrypted DB on the main thread via sessions/latest initialisers.
