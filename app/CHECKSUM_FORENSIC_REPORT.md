# P0 CHECKSUM FORENSIC AUDIT REPORT
## TX Terminal Community Edition

### 1. Repository Hash
`app/src/main/jniLibs/arm64-v8a/libbusybox.so`
- **SHA-256:** `6b23c93ba7ac1c2db0d3a4e5a691a86c50113d4f6bae21b40ed6e0c9d0edccfa`
- **Size:** `1589328`

### 2. APK Hash
`app/build/outputs/apk/debug/app-debug.apk` -> `lib/arm64-v8a/libbusybox.so`
- **SHA-256:** `49f43544e9d8e62f8e4d9c35aa9ba1b3b2bff1bbb8449369382a1516852bf406`
- **Size:** `1589328`

### 3. Installed Hash
`context.applicationInfo.nativeLibraryDir/libbusybox.so`
- **SHA-256:** `49f43544e9d8e62f8e4d9c35aa9ba1b3b2bff1bbb8449369382a1516852bf406`

### 4. RuntimeVerifier Hash
- **Expected SHA-256 in code:** `6b23c93ba7ac1c2db0d3a4e5a691a86c50113d4f6bae21b40ed6e0c9d0edccfa`

### 5. Hash Identicality
- Are all four hashes identical? **NO**.
- Repository expected hash matches `RuntimeVerifier` expected hash.
- APK hash matches the Installed hash.
- The Repository/RuntimeVerifier hashes **diverge** from the APK/Installed hashes.

### 6. Binary Lifecycle Diagram & Divergence Point
```
1. Repository (app/src/main/jniLibs/arm64-v8a/libbusybox.so)
   SHA-256: 6b23...ccfa
          ↓
2. Gradle Input / Merged JNI Libs (app/build/intermediates/merged_jni_libs/.../libbusybox.so)
   SHA-256: 6b23...ccfa
          ↓
3. Gradle Native Libs Merged (app/build/intermediates/merged_native_libs/.../libbusybox.so)
   SHA-256: 6b23...ccfa
          ↓
[ DIVERGENCE POINT - Gradle Task: stripDebugDebugSymbols ]
          ↓
4. Stripped Native Libs (app/build/intermediates/stripped_native_libs/.../libbusybox.so)
   SHA-256: 49f4...f406  <-- FIRST POINT OF CHANGE
          ↓
5. APK Packaging (app-debug.apk -> lib/arm64-v8a/libbusybox.so)
   SHA-256: 49f4...f406
          ↓
6. Installed Binary (nativeLibraryDir/libbusybox.so)
   SHA-256: 49f4...f406
          ↓
7. RuntimeVerifier Target
   SHA-256: 49f4...f406
```

### 7. NativePty Executable Path
`context.applicationInfo.nativeLibraryDir/libbusybox.so`
This matches exactly the target path verified by `RuntimeVerifier`.

### 8. Root Cause of the Checksum Mismatch
The mismatch is caused by the Android Gradle Plugin (AGP) automatically modifying the binary during the build process. Specifically, the `stripDebugDebugSymbols` task runs the `llvm-strip` (or NDK strip) utility on all native `.so` files before packaging them into the APK. Although the file size remains exactly `1589328` bytes, this stripping process modifies 143 bytes near the end of the binary (starting at byte `1588229`).

As a result, the `libbusybox.so` packaged into the APK and installed on the device is cryptographically different from the canonical binary in the source repository, causing `RuntimeVerifier` (which expects the repository hash) to fail at runtime.

### 9. Exact Component Responsible
The Gradle Build System / Android Gradle Plugin (AGP), specifically the `:app:stripDebugDebugSymbols` task.

### 10. Mismatch Classification
The mismatch is caused by **Gradle (APK packaging modification)**.

### 11. Exact Minimal Fix Required (DO NOT IMPLEMENT)
To prevent the Android Gradle Plugin from modifying the binary and changing its hash, the `libbusybox.so` file must be excluded from the symbol stripping process in `build.gradle.kts` using the `packagingOptions` block:

```kotlin
android {
    packaging {
        jniLibs {
            keepDebugSymbols.add("**/libbusybox.so")
        }
    }
}
```
This forces Gradle to package the exact, unmodified byte-for-byte binary from the repository into the APK, ensuring the installed hash matches the expected canonical hash.
