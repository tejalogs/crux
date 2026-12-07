# Security policy

## Supported versions

Only the latest release on [GitHub Releases](https://github.com/tejalogs/crux/releases/latest) gets fixes. Please update before reporting.

## Reporting a vulnerability

Please do not open a public issue for a security problem. Report it privately through GitHub: open the repository's **Security** tab and choose **Report a vulnerability**. Include the Crux version, your Android and WebView versions, and the steps to reproduce.

You can expect a first reply within a week. Once a fix is released, the report is credited in the release notes unless you ask otherwise.

Never include passwords, cookies, session tokens or screenshots of your private feeds or messages in a report.

## Verifying a download

Every release ships a `SHA256SUMS` file and a GitHub build-provenance attestation. The APK is signed with this certificate:

`SHA-256 57:2E:CC:66:D3:0C:C3:56:F7:AF:0A:BE:5B:9B:D9:18:3E:F4:17:B4:1E:D1:9B:18:AF:7D:E6:9F:4D:98:1C:7C`

```bash
apksigner verify --print-certs app-release.apk
gh attestation verify app-release.apk -R tejalogs/crux
```

An APK signed with any other certificate is not an official Crux build.
