# P0 TX PACKAGE MANAGER FORENSIC AUDIT
## TX Terminal Community Edition

### 1. How is "pkg" resolved at runtime?
- It is resolved as a **shell function**.
- It is not a standalone binary, an alias, or a JNI wrapper.
- The function is defined in `$PREFIX/lib/tx/tx-core.sh`, which is dynamically sourced into the interactive shell via the `.ashrc` file during startup.

### 2. Physical File Implementation
- When the user types `pkg`, the shell function delegates to `tx_main`, which executes `. "$PREFIX/lib/tx/tx" "$@"`.
- The actual implementation executing is a **shell script** located at `/data/user/0/<package_name>/files/usr/lib/tx/tx` (copied directly from `app/src/main/assets/tx-pkg/lib/tx`).

### 3. Comparison with "tx-pkg" Source Code
- The running implementation is a byte-for-byte copy of `app/src/main/assets/tx-pkg/lib/tx`.
- It relies entirely on standard shell utilities (awk, grep, curl, wget, tar) to parse JSON files and extract tarballs into the `$PREFIX` directory. 

### 4. Is TX Terminal Shipping an Outdated Package Manager Binary?
- **No.** TX Terminal does not ship *any* package manager binary. There is no ELF binary for `apt`, `dpkg`, or `pkg`.
- The entire package manager is a custom, lightweight shell script (`tx-pkg`) designed to avoid the I/O overhead and architectural complexities of compiling and extracting a traditional `apt/dpkg` ecosystem on Android.

### 5. Runtime PATH and Executable Search Order
- **PATH:** `${nativeLibraryDir}:${PREFIX}/bin:/system/bin`
- **Search Order:** The shell first resolves functions, aliases, and builtins before searching `PATH`.
- Because `pkg` is injected as a shell function in the current environment via `.ashrc`, it intercepts the command before the shell ever looks in `$PATH`.

### 6. Where the Runtime Expects the Executable
- The runtime architecture inherently bypasses binary resolution for `pkg`. It expects the shell script to live at `$PREFIX/lib/tx/tx` and relies on `.ashrc` to map the `pkg` command to it.
- Prior versions of the app might have expected binaries, as `PackageManager.kt` contains legacy cleanup code deleting old binaries: `listOf("tx", "pkg", "apt", "about", "help", "repo", "storage")`.

### 7. Why `command -v pkg` Returns "pkg"
- In ash/bash, when `command -v` is queried against a shell function, it simply returns the name of the function (i.e., `pkg`). It only returns an absolute path when the command resolves to an executable file in the `$PATH`.

### 8. Why `ls -l $(command -v pkg)` Fails
- The command evaluates to `ls -l pkg`.
- Since there is no file literally named `pkg` in the user's current working directory, `ls` fails with `No such file or directory`. 

### 9. Why `pkg doctor` Reports "Busybox path: FAIL"
- The `doctor` script (`tx`, lines 371-372) runs:
  `BBP=$(which busybox 2>/dev/null || echo "$PREFIX/../lib/libbusybox.so")`
- `which busybox` fails because the actual binary in the `PATH` (`nativeLibraryDir`) is named `libbusybox.so`, not `busybox`.
- The fallback path `$PREFIX/../lib/libbusybox.so` resolves to `/data/user/0/<packageName>/files/lib/libbusybox.so`.
- However, modern Android extracts JNI libraries into the application's `nativeLibraryDir` (e.g., `/data/app/~~<hash>/<packageName>-<hash>/lib/arm64`), not into the internal data directory (`files/lib`).
- Thus, the fallback path points to a non-existent file, the executable test `[ -x "$BBP" ]` fails, and it reports `FAIL`, even though the terminal successfully uses `nativeLibraryDir/libbusybox.so` for the PTY.

### 10. Exhaustive Location Report of Package Manager References
1. **Source Assets:**
   - `app/src/main/assets/tx-pkg/lib/tx` (Core package manager script)
   - `app/src/main/assets/tx-pkg/lib/tx-core.sh` (Function definitions for `pkg`, `apt`, `tx`, etc.)
   - `app/src/main/assets/tx-pkg/core/Packages.json` (Offline repository index)
2. **Runtime Code:**
   - `app/src/main/java/com/example/terminal/PackageManager.kt` (Handles extraction of `tx-pkg` assets to `$PREFIX/lib/tx` and `$PREFIX/share/tx-pkg/core`, and provides Kotlin bridges for querying `status.json`).
   - `app/src/main/java/com/example/terminal/EnvironmentBuilder.kt` (Builds the `.ashrc` file that sources `tx-core.sh` during shell initialization).
   - `app/src/main/java/com/example/terminal/SettingsDialog.kt` (Reads `tx-pkg` installed packages via `PackageManager` to populate the Android UI).
3. **Extracted Runtime Files (Device):**
   - `$PREFIX/lib/tx/tx`
   - `$PREFIX/lib/tx/tx-core.sh`
   - `$PREFIX/share/tx-pkg/core/Packages.json`
   - `$HOME/.config/tx-pkg/status.json`
   - `$HOME/.config/tx-pkg/repo.conf`
   - `$HOME/.cache/tx-pkg/`
   - `$HOME/.ashrc` (The shell profile that bridges the shell to the scripts)
