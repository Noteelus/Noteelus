# Security Policy

## Reporting a Vulnerability

If you discover a security vulnerability in Noteelus (for example in encrypted containers, local storage, Google Drive sync, the local MCP server, or desktop/mobile packaging), please report it privately before opening a public issue:

- **Email:** [noteelus-support@googlegroups.com](mailto:noteelus-support@googlegroups.com)
- **GitHub:** Use **Private Vulnerability Reporting** under the repository's **Security** tab (if enabled).

Please include:
1. The Noteelus version and platform (macOS, Windows, Android, or iOS).
2. Clear steps to reproduce the issue or a minimal proof of concept.
3. The potential impact on user data or local security.

We aim to acknowledge reports promptly and coordinate a fix before public disclosure.

## Supported Versions

Security fixes are delivered in the latest published release available on [GitHub Releases](https://github.com/Noteelus/noteelus.github.io/releases) and via the app's update checker.

## Security Model Notes

- **Local-first by default:** Notes, attachments, indexes, and automatic backups stay on device unless the user explicitly enables optional Google Drive sync or triggers an online lookup / `::api` block.
- **Encrypted containers:** Locked containers are encrypted client-side before disk persistence or Drive upload using a container password and a one-time recovery key.
- **No Noteelus backend:** Noteelus operates no proprietary sync server, telemetry pipeline, or user accounts.
- **Local MCP server:** Disabled unless enabled by the user and bound locally.
