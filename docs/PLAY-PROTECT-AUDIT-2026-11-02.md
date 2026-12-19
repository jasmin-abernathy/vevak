# Play Protect investigation — 2 November 2026

Status: installation block unresolved. These hardening changes are not a Play Protect fix.

The user reports that an earlier GitHub APK was accepted after an optional Play Protect scan, whereas builds after cellular fallback are blocked outright. The exact previously installed binary remains unconfirmed.

## Retrieved binary comparison

| Property | Published pre-cellular candidate | Blocked tester build |
| --- | --- | --- |
| Source | beta release, 0a75d41 | Actions run 41310301005, f31dd05 |
| SHA-256 | 5df3ecf5c84011dfd0aa1507abf2de96ddda44831c2e0598f90cc0522c8da854 | af3f1cbef76c49e9f2b20dbc8c34e2fef92b181e85c5c0d1e7776098927e7d6f |
| Package | com.vevak.app.debug | com.vevak.app.beta |
| Version | 0.3.15-debug | 0.3.15-beta |
| Target SDK | 36 | 36 |
| Debuggable | true | false (attribute absent) |
| Signing certificate SHA-256 | 51b20649ce049e5bbd4dee246ac001a26b669f2e1373a2c8bf3dcecbc2d13a73 | e854afbd29e57dbe7576c4fd0ec131df05e6198b276cae97f0c8a44e47087d85 |

Decoded with Androguard. Certificate extraction is not cryptographic APK signature verification. Android permissions match exactly; the app-specific DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION follows the package name. SMS, background/fine/coarse location, Internet, network/Wi-Fi state, boot, notifications and vibration already existed. No READ_SMS, accessibility service or notification-listener permission was added.

## Code findings and corrections

Cellular fallback adds a consent-gated POST of serving-cell identifiers to beaconDB. It defaults off, requires Android location to be enabled, rejects stale observations, and is excluded from periodic background refresh. This changes data transmission despite an unchanged permission list.

The HTTP client previously allowed automatic redirects and read an unbounded response body. Explicitly reject redirects, cap the response at 16 KiB, check coroutine cancellation before transmission and propagate CancellationException. These are network/privacy robustness improvements, not evidence that Google flagged these defects.

## Remaining diagnosis

Google documents the exact screenshot warning under Internet-sideloaded applications requesting sensitive permissions including RECEIVE_SMS:
https://developers.google.com/android/play-protect/warning-dev-guidance

This differs from an optional unknown-app scan. Neither the timing nor identical permissions proves a particular classification cause. Package, certificate, build mode, code and Google's classification can differ.

Do not remove SMS from the complete product, rotate the persistent key, change package identity again, disable Play Protect, or overwrite/uninstall the old installation. No stable release or merge is authorized here.

Next device evidence: identify the installed older version/package, and establish whether its original APK is still accepted today under the same installation route. If it is, compare a controlled build using the same beta identity with only the cellular implementation excluded; do not treat a no-SMS diagnostic as a full-product fix. If the full app remains blocked, prepare a Google Play Protect appeal with the APK hash, certificate, consent flow and intended SMS behavior. Submission requires the owner's instruction.
