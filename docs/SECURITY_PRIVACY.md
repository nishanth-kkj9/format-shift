# Security & Privacy Architecture — FormatShift

## Offline-Only Contract

- `android.permission.INTERNET` is explicitly removed in `app/src/main/AndroidManifest.xml` using `tools:node="remove"`.
- No cloud conversion backend, analytics SDK, ad SDK, or remote telemetry is included.
- Enforced by automated test: `FormatShiftRobolectricTest.manifestSecurity_neverContainsInternetPermission`.

## Exported Components & Intent Validation

- `MainActivity`: Exported launcher activity (`launchMode="singleTop"`).
- `ShareReceiverAlias`: Exported alias accepting `ACTION_SEND`, `ACTION_SEND_MULTIPLE`, and `ACTION_VIEW` for supported media, text, JSON, and octet-stream types.
- `FormatShiftViewModel.handleIncomingIntent` enforces an allow-list of `content://` and `file://` URI schemes and bounds multi-file imports to 50 items per intent.
- `ConversionForegroundService`: `exported="false"`, `foregroundServiceType="mediaProcessing"`, immutable `PendingIntent`s.
- `FileProvider`: `exported="false"`, `grantUriPermissions="true"`, scoped to `cache/converted/`, `cache/zips/`, and `files/converted/` via `res/xml/file_paths.xml`.

## Backup & Data Extraction Rules

- Configured explicitly via `res/xml/backup_rules.xml` and `res/xml/data_extraction_rules.xml`.
- Includes user UI preferences (`datastore/formatshift_prefs.preferences_pb`) while excluding local Room databases, ephemeral task journals, and temporary cache paths.

## Untrusted File Hardening

- **Text & Data streaming**: `ConversionRouter.readTextBounded` stops reading beyond `10,000,000` characters to prevent out-of-memory crashes on oversized files.
- **CSV / URL sanitization**: `DataDocumentConverter` prefixes spreadsheet formula triggers (including leading whitespace/control characters followed by `=`, `+`, `-`, `@`) with `'`, and strips ASCII control chars/whitespace before validating URL schemes (`http`, `https`, `mailto`).
- **XML validation**: `OutputValidator` parses generated XML with a hardened `DocumentBuilderFactory` (DTDs, external entities, XInclude, and external schemas disabled).
- **SVG safety**: `SvgAdapter` rejects scripts and external resource references.
- **ZIP export**: `ZipPolicy` prevents path traversal, deduplicates archive entry names, and checks available disk space before writing; partial archives are deleted on cancellation or error.
- **Temporary cleanup**: `TempCleanupWorker` sweeps `staging`, `zips`, `converted`, `shared`, and `exports` files older than 12 hours while protecting paths referenced by active/interrupted task journal entries.

## Remaining Release Checks

- Re-verify the merged release manifest permissions and signature after R8 shrinking.
- Perform physical-device verification of SAF permissions, revoked URI grants, and foreground service timeout handling.
