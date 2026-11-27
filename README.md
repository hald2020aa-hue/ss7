# ميزانية بيتي V2 Ultimate — source build candidate

Native Android application (Kotlin, Compose Material 3, Room, Android Keystore AES-GCM). Package `com.beiti.budget`, min API 28, target API 34, compile API 35, version 2.0 / code 3. No WebView and no INTERNET permission requested by the app (merged dependency manifest should also be checked). Uses local data and system activities for voice, camera, and exports.

## Features implemented in source
- Native Arabic RTL navigation, neon dark theme, animated progress bars, interactive chart legends; wide layout uses a side navigation rail and two-column home screen at 600dp.
- Salary, allowances, fixed deductions, expected absence deductions, actual net salary; salary cycle dates, current and forecast balance, due installment reserve, budget warnings.
- Transactions with category, member, search, pagination, receipt capture or photo selection, edit/delete; voice recognition opens a reviewable draft.
- Calendar with expense and attendance indicators and daily detail; attendance, leave and absence records.
- Debts in both directions, installment amount, due date, payment history and edits. The user sets or updates the next due date manually; no automatic installment schedule is invented.
- Family budgets, category budgets, savings goals, monthly/yearly archive, six-month comparisons, reports as XLSX/PDF/CSV, JSON backup and restore.
- Room stores authenticated encrypted blocks of the complete ledger and compressed receipts. Local database saves are atomic; original V1 shared-preference ledger remains intact when migrated. Keys remain in Android Keystore. File exports/backup are **not encrypted** and must be handled privately. Captured photos temporarily exist in private cache until processing, then are deleted; stale cache files are cleaned on launch.
- Optional device authentication, biometric on supported devices; notification checks for due debts, budget limits and projected deficit around 20:00, subject to WorkManager/Android scheduling constraints.

## Validation status
- `tests/host-test.sh`: 12 pure Kotlin JVM checks passed locally (serialization annotation replaced only for this standalone test).
- Android manifest and XML resources parsed, CI workflow YAML parsed; Kotlin syntax checked without Android dependencies. This is not an Android compile.
- Full Gradle Android compile, lint, unit tests, emulator startup, encrypted Room round-trip and device tests **have not run locally** because Android SDK / Gradle dependencies are not available and external DNS is blocked. CI runs those checks and uploads the APK only if all succeed. Additional real-phone validation remains necessary for biometric, camera, voice, notification, foldable and export workflows.

## Upgrade from V1.1
First create an exported JSON backup in the installed V1.1 app and keep it privately. An APK must be signed with the same certificate as the installed app to update in place. GitHub Actions debug keys can differ between runs. Do not uninstall or clear data if installation fails. If the same signing key is unavailable, export/verify the V1 backup before removing the old app, then restore that backup in V2. The V2 import converts V1 money to integer minor units. On same-signature in-place upgrade, Room initializes from the encrypted V1 ledger automatically. The old ledger is not erased.

## Build
The included GitHub Actions workflow installs explicit SDK packages (no deprecated `tools` package), sets Java 17 and Gradle 8.9, runs compile/lint/JVM tests and API 34 emulator tests. Artifact: `BeitiBudget-V2-Ultimate-APK`. Debug signing only; for production release, use a private stable signing key, never commit it. This package is intended to replace the previous source tree, not overlay a second MainActivity or legacy receivers.

## Practical limits
Maximum full backup/database plaintext 32 MB, compressed receipt max 700 KB, at most 100,000 financial records subject to total monetary limits. Reports are local and include saved records, not bank account synchronization. Daily forecast is a simple linear projection of recorded spending and due debt reserves; it is not a financial guarantee. No OCR, automatic bank synchronization or cloud storage is claimed.
