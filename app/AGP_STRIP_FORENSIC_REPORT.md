# P0 AGP STRIPPING FORENSIC AUDIT REPORT
## TX Terminal Community Edition

### 1. Repository SHA-256
`6b23c93ba7ac1c2db0d3a4e5a691a86c50113d4f6bae21b40ed6e0c9d0edccfa`

### 2. Stripped SHA-256
`49f43544e9d8e62f8e4d9c35aa9ba1b3b2bff1bbb8449369382a1516852bf406`

### 3. Binary Diff Summary
- **File Size:** Identical (`1589328` bytes).
- **Total Bytes Changed:** Exactly 143 bytes.
- **Location of Changes:** Starting at byte offset `1588229` through `1588627`.
- **Program Headers (`e_phoff = 64`):** Byte-for-byte identical.

### 4. ELF Section Diff
Both the Repository and Stripped binaries contain exactly 15 ELF sections.
The types, offsets, and sizes of every single section are **identical**.

The *only* changes introduced by `stripDebugDebugSymbols` are:
1. **`.shstrtab` (Section Header String Table):** Located at offset `1588227` (size 137). AGP's `llvm-strip` regenerated this table, rearranging the string order from `[.note.android.ident, .text, .rodata, ...]` to `[.preinit_array, .init_array, .fini_array, .text, ...]`.
2. **Section Header Table (SHT):** Located at offset `1588368`. Because the strings in `.shstrtab` were reordered, the 32-bit `sh_name` pointers in the Section Header Table were updated to point to the new string offsets.

### 5. Executable Code
- **Did `.text` change?** No.
- **Did `.rodata` change?** No.
- **Did `.data` change?** No.
- **Did program headers change?** No.
- **Did executable segments change?** No.
The actual executable code and logic are 100% byte-for-byte identical.

### 6. Does AGP Stripping Explain the Checksum Mismatch?
**Yes, entirely.** Even though the canonical `libbusybox.so` was already stripped of debug symbols, running it through the Android Gradle Plugin's native strip task reconstructs the ELF structure. The `llvm-strip` utility regenerates `.shstrtab` with a different string order and updates the Section Header Table accordingly. Because `RuntimeVerifier` hashes the entire file (including metadata), this harmless metadata layout change directly causes the SHA-256 mismatch.

### 7. RuntimeVerifier Target Verification
Because `RuntimeVerifier` computes a full-file hash, there are two valid paths forward:
1. **Verify the post-strip packaged binary hash** (`49f4...f406`), as that is the reality of what will be installed on the device.
2. **Disable `stripDebugDebugSymbols` for `libbusybox.so`**, which preserves the repository binary byte-for-byte (`6b23...ccfa`) into the APK.

*End of Forensic Investigation.*
