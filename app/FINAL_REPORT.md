# P0 CANONICAL BUSYBOX FORENSIC AUDIT REPORT
## TX Terminal Community Edition

### 1. Files Removed (Duplicate & Dynamic Management Cleanup)
The following duplicate binaries, corrupted files, and dynamically downloaded archives were removed from the repository:
- `app/src/main/assets/bootstrap/busybox/arm64-v8a/busybox`
- `app/src/main/assets/bootstrap/busybox/armeabi-v7a/busybox`
- `app/src/main/assets/bootstrap/busybox/x86/busybox`
- `app/src/main/assets/bootstrap/busybox/x86_64/busybox`
- `app/src/main/assets/bootstrap/busybox-arm64-v8a`
- `app/src/main/assets/bootstrap/busybox-x86`
- `app/src/main/assets/bootstrap/busybox-x86_64`
- `app/src/main/jniLibs/x86_64/libbusybox.so`
- `busybox` (in project root)
- `busybox-1.36.1.tar.bz2`
- `busybox2.zip`
- `busybox_aarch64`
- `busybox_armv8l`
- `src/main/assets/bootstrap/busybox-arm64-v8a`
- `src/main/assets/bootstrap/busybox-armeabi-v7a`
- `src/main/assets/bootstrap/busybox-x86`
- `src/main/assets/bootstrap/busybox-x86_64`
- `tx_busybox_bundle.tar.gz`
- Also removed script `app/download.js` and `app/applet/download.js` which caused the original file corruption.

### 2. Final Repository Layout
The BusyBox binary logic is now completely deterministic and immutable.
- Dynamic downloading logic (`downloadFile()`) has been removed from `build.gradle.kts`.
- Task `setupBusyboxAndroidArm64` has been removed.
- Task `testExtraction` has been removed.
- Task `verifyBusyBox` has been implemented to guarantee the binary is intact during the build.

### 3. Final BusyBox Location
`app/src/main/jniLibs/arm64-v8a/libbusybox.so`
There is exactly **ONE** BusyBox binary present in the entire project.

### 4. Final SHA-256
`6b23c93ba7ac1c2db0d3a4e5a691a86c50113d4f6bae21b40ed6e0c9d0edccfa`

### 5. Final File Size
`1589328` bytes

### 6. Final ELF Metadata
- **Class:** `ELF64` (2)
- **Machine:** `EM_AARCH64` (183)

### 7. Build Verification Implementation
A custom task `VerifyBusyBoxTask` has been added to `build.gradle.kts`. It acts as a prerequisite to `preBuild`.
It reads the binary and asserts:
- Size equals `1589328` bytes.
- SHA-256 equals `6b23c93ba7ac1c2db0d3a4e5a691a86c50113d4f6bae21b40ed6e0c9d0edccfa`.
- ELF machine evaluates to `183` (EM_AARCH64).

If any of these conditions are false, the Gradle build will immediately abort with a `GradleException`. This guarantees a corrupted binary cannot be built or shipped.

### 8. Runtime Verification Implementation
`RuntimeVerifier` was inspected and found to be properly enforcing read-only validations. It checks for:
- Existence of `libbusybox.so` in `nativeLibraryDir`.
- The 24-byte ELF Header, specifically ensuring it is a 64-bit ELF (Class 2) and an ARM64 binary (Machine 183).
- SHA-256 identical to the exact Meefik hash `6b23...ccfa`.

No attempts to fix, re-download, overwrite, or recover are implemented within the scope of BusyBox validation. If validation fails, `RuntimeVerifier` throws a `RuntimeVerificationException`, halting app initialization.

### 9. Runtime Ownership Map
- **Repository:** Owns and stores the official, immutable BusyBox binary.
- **Gradle:** Validates the binary hashes during `VerifyBusyBoxTask` execution before packaging it in the `.apk`.
- **Android Package Manager:** Responsible for extracting the ELF executable to `context.applicationInfo.nativeLibraryDir` upon installation on the target device.
- **RuntimeVerifier:** Asserts that the runtime environment contains the verified ELF binary with correct hash and architecture.
- **NativePty:** Forks and executes `execve` on the read-only binary located in `nativeLibraryDir`.

### 10. Startup Flow Diagram
1. **Application Launch** (`TerminalViewModel` initialization)
2. **Runtime Initialization** (`RuntimeManager.initialize`)
3. **BusyBox Verification** (`RuntimeVerifier.verify`)
   - If corrupted: UI displays error message, process halted.
4. **Session Recovery / Creation** (`createNewSession` / `restoreSessions`)
5. **PTY Creation** (`ShellLauncher`)
6. **Execution** (`fork()` & `execve()`)
7. **Interactive Shell Ready**
