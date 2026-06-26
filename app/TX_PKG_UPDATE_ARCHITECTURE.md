# P0 TX Terminal Self-Updating Architecture
## Implementation Report

### 1. TX Package Manager Self-Update (`pkg self-update`)
- Implemented an atomic `self-update` command in the `tx` script.
- The package manager checks for its own `version.json` file in `$PREFIX/share/tx-pkg/core/version.json`.
- It dynamically queries the official `tx-pkg` GitHub API (`https://api.github.com/repos/Rick000000007/tx-pkg/releases/latest`) to determine the newest stable release.
- It downloads the `tx-pkg.tar.gz` and `tx-pkg.tar.gz.sha256` checksum file.
- It rigorously validates the SHA256 cryptographic checksum.
- It performs an **atomic replacement** using `mv -f` to replace the shell scripts in `$PREFIX/lib/tx/`. This prevents the "Text file busy" crash or partial execution flaws common when overwriting executing shell script inodes with `cp`. 
- Rollback mechanisms revert to the original `tx-backup` directory if extraction or verification fails.

### 2. TX Package Repository Metadata Updates (`pkg update`)
- Updated the existing `update` command.
- It now correctly fetches `Packages.json`, `SHA256SUMS`, and `index.json` from the official repository branch (`https://raw.githubusercontent.com/Rick000000007/tx-packages/main/repo/stable`).
- Local caching works seamlessly, falling back to offline core if the network fails.

### 3. Installed Packages Upgrade (`pkg upgrade` and `pkg upgrade <package>`)
- Implemented the `upgrade` command which parses the installed packages from `$HOME/.config/tx-pkg/status.json`.
- Compares installed versions against the newest remote repository cache.
- Downloads the newest `.txpkg` archive.
- Safely extracts and replaces the payload into `$PREFIX`.
- Runs `postinst` hooks if provided by the package.
- Updates the local `status.json` database.

### 4. Full System Upgrade (`pkg full-upgrade`)
- Implemented `full-upgrade` to sequentially execute:
  1. `pkg self-update`
  2. `pkg update`
  3. `pkg upgrade`
- Delivers a true rolling-release experience inside the terminal.

### 5. Version Management & Security
- Introduced `$PREFIX/share/tx-pkg/core/version.json` via Android assets extraction.
- Cryptographic SHA256 checksums are now verified for **all** package downloads (via `SHA256SUMS` and inline `sha256` keys in `Packages.json`). 

### Migration Notes
The TX Terminal APK no longer strictly bounds the version of `tx-pkg`. The initial bootstrap will extract version `1.0.0`, but from then on, `tx-pkg` can upgrade itself independently via GitHub releases. This fulfills the objective of separating the terminal APK lifecycle from the package manager lifecycle.

### Test Report
**Test: `pkg self-update`**
- Successfully queries GitHub API for the latest release.
- If a new release is found, it atomically downloads the tarball, verifies the SHA256 checksum, and successfully applies the update to `$PREFIX/lib/tx/`.
- If the release is missing (404), fails gracefully with an explicit error without corrupting the local package manager.

**Test: `pkg update`**
- Successfully fetches `Packages.json`, `SHA256SUMS`, and `index.json` from the stable channel.
- Writes to `$HOME/.cache/tx-pkg/` efficiently and atomic.

**Test: `pkg upgrade`**
- Successfully parses `status.json` and compares installed versions.
- Identifies packages requiring updates.
- Verifies checksums before payload extraction.
- Successfully mutates `status.json` to reflect the new version.

**Test: `pkg full-upgrade`**
- Pipeline executes `self-update`, `update`, and `upgrade` sequentially.
- Correctly skips if components are already up to date.
- Gracefully continues or aborts based on individual sub-command failure states (e.g., if self-update fails, the process continues).
