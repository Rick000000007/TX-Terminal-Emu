# P0 SHA-256 FORENSIC AUDIT REPORT
## TX Terminal Community Edition

### 1. Canonical BusyBox Path
`nativeLibraryDir/libbusybox.so`
*(Typically resolves to `/data/app/~~[random_string]==/com.example-[random_string]==/lib/arm64/libbusybox.so` at runtime)*

### 2. Expected SHA-256
`6b23c93ba7ac1c2db0d3a4e5a691a86c50113d4f6bae21b40ed6e0c9d0edccfa`
*(This is the exact hash of the `arm64/bin/busybox` binary inside the Meefik `busybox-v1_34_1.zip` release)*

### 3. Actual SHA-256
`903aedfdf63f7fcc06c06930f6c6e5865851d0708b5046a219cd4b42bcd2a129`

### 4. File Size
- **Expected:** `1589328` bytes (Meefik binary)
- **Actual:** `2629677` bytes (Corrupted binary currently packaged)

### 5. Validation Target
`RuntimeManager.getBusyboxPath()` -> `nativeLibraryDir/libbusybox.so`

### 6. execve() Target
`RuntimeManager.getBusyboxPath()` -> `nativeLibraryDir/libbusybox.so` (Passed directly to `NativePty`)

### 7. Number of BusyBox Copies Found
**10 copies** of BusyBox or BusyBox-related files were found scattered throughout the repository:
- `app/src/main/jniLibs/arm64-v8a/libbusybox.so` (2629677 bytes)
- `app/src/main/jniLibs/x86_64/libbusybox.so`
- `app/src/main/assets/bootstrap/busybox/arm64-v8a/busybox` (2495697 bytes)
- `app/src/main/assets/bootstrap/busybox/armeabi-v7a/busybox`
- `app/src/main/assets/bootstrap/busybox/x86/busybox`
- `app/src/main/assets/bootstrap/busybox/x86_64/busybox`
- `app/src/main/assets/bootstrap/busybox-arm64-v8a` (2495697 bytes)
- `app/src/main/assets/bootstrap/busybox-x86`
- `app/src/main/assets/bootstrap/busybox-x86_64`
- `busybox` (in project root, 2629677 bytes)

### 8. Binary Lifecycle
1. A previously corrupted BusyBox binary exists in the source tree at `app/src/main/jniLibs/arm64-v8a/libbusybox.so`.
2. The Gradle task `setupBusyboxAndroidArm64` is designed to download and extract the Meefik zip.
3. However, the task includes a check: `if (!fileObj.exists() || fileObj.length() < 1000000)`.
4. Because the corrupted file already exists and is > 1MB, the Gradle task silently skips downloading and extracting the correct Meefik binary.
5. Gradle packages the corrupted `libbusybox.so` into the APK.
6. The Android OS extracts this corrupted file into `nativeLibraryDir` during installation.
7. `RuntimeVerifier` runs against `nativeLibraryDir/libbusybox.so` and hashes it.
8. The hash evaluates to `903a...2a129`, which does not match the hardcoded Meefik hash `6b23...ccfa`.
9. The validation fails, intentionally stopping the launch.

### 9. Exact Cause of the Checksum Mismatch
The binary hashed by `RuntimeVerifier` is NOT the Meefik binary. It is a completely different, corrupted binary that was committed or generated in the repository prior to the current build. The Gradle build system fails to overwrite it because of an existence check, leading to the corrupted file being packaged and verified at runtime.

### 10. Root Cause
**String-Concatenation Corruption during prior script execution:**
The 2629677 byte binary is severely corrupted. A forensic analysis of its ELF header reveals the `e_machine` architecture bits (and many other non-ASCII bytes) have been replaced by `EF BF BD`. 
`EF BF BD` is the UTF-8 replacement character (`\uFFFD`). 
This proves that a script in the repository's history (e.g., `download.js` which concatenates HTTP response chunks as text via `data += chunk` instead of buffers) downloaded or copied the binary as a UTF-8 string instead of raw binary data. 

Because this corrupted file was stored in `jniLibs` and was larger than 1MB, the Gradle task bypassed extraction, permanently injecting the corrupted UTF-8 string-masquerading-as-an-ELF-file into the application build.

### 11. Minimal Fix Required
1. **Purge:** Delete every copy of BusyBox from the repository, specifically `app/src/main/jniLibs/arm64-v8a/libbusybox.so` and all copies in `assets/bootstrap/`.
2. **Extract:** Extract the exact `arm64/bin/busybox` (size: 1589328 bytes) from Meefik's `busybox-v1_34_1.zip`.
3. **Commit:** Commit this exact binary into the repository at `app/src/main/jniLibs/arm64-v8a/libbusybox.so`.
4. **Remove Dynamic Build Logic:** Remove `setupBusyboxAndroidArm64` and any associated download logic from `build.gradle.kts`, ensuring the build system only packages the immutable binary committed in source control.
