# TX Terminal Architecture: Modernizing for Android 14+ (targetSdkVersion 36)

## 1. The Core Problem: The `W^X` Security Policy
Starting in Android 10 (targetSdkVersion 29), Android introduced a strict `W^X` (Write XOR Execute) enforcement policy. The OS and SELinux explicitly forbid executing files located in writable application storage (e.g., `/data/user/0/<packageName>/files/`, `getFilesDir()`, `getCacheDir()`).
The `execute_no_trans` SELinux denial blocks `execve()` calls on anything not installed by the package manager into the application's read-only `nativeLibraryDir` (`/data/app/~~<hash>/<packageName>-<hash>/lib/arm64`).

Termux historically bypassed this by clamping its `targetSdkVersion` to 28 (Android 9). However, Google Play Store now requires `targetSdkVersion` 34+, and this project is aiming for 36. This forces a complete architectural paradigm shift.

---

## 2. Current TX Design vs Modern Android-Compliant Design

### A. Current TX Design (Legacy `targetSdkVersion` 28 Style)
- **Startup:** The app starts, checks if `/data/data/.../files/runtime` exists.
- **Bootstrap:** Extracts a `.tar` payload from assets into the writable `files/runtime` directory. Extracts `busybox-arm64-v8a` into `usr/bin/`, marks it executable via `chmod`, and creates symlinks (like `bash -> busybox`).
- **Shell Loading:** `TerminalEngine` calls the native PTY library, sets up environment variables (like `PATH`), and uses `execve()` on `/data/user/0/.../files/runtime/usr/bin/bash`.
- **PTY Spawning:** Standard `fork()` and `execve()`.
- **Result on targetSdk 36:** `execve()` returns `errno = 13 (Permission denied)` instantly due to SELinux blocking execution from a writable path.

### B. Modern Android-Compliant Design (targetSdk 36 Style)
- **Startup:** The app starts, but instead of relying on writable storage for the core shell executable, it relies on the Android Package Manager (APK) deployment.
- **Bootstrap:** Core binaries are packaged inside the APK as native JNI libraries (e.g., `libbusybox.so`) packed inside `lib/arm64-v8a/` inside the APK. The Android OS automatically extracts them into the read-only `nativeLibraryDir` with proper SELinux contexts and execution permissions.
- **Shell Loading:** The PTY spawner loads the shell from `applicationInfo.nativeLibraryDir + "/libbusybox.so"`. Since this directory is read-only and managed by the OS, SELinux allows `execve()` on it.
- **PTY Spawning:** `fork()` and `execve()` proceed successfully on `libbusybox.so`. The native executable can then execute scripts (which do not require `execve` on binary code) or use PROOT to intercept syscalls if full userspace simulation is needed.

---

## 3. Evaluation of Execution Strategies

Based on the prompt, here is the technical evaluation of the proposed modern execution strategies:

### Strategy 1: Package Executables as `jniLibs` `(Recommended)`
**How it works:** We rename `busybox-arm64-v8a` to `libbusybox.so` and place it in `app/src/main/jniLibs/arm64-v8a/`. Gradle bundles it. Upon installation, Android extracts it to `context.applicationInfo.nativeLibraryDir` with correct `r-x` permissions and SELinux contexts.
- **Pros:** 100% compliant with Android 10+. `execve()` works natively. No native loader hacks required. Easy to update via Play Store APK updates.
- **Cons:** Binaries are read-only. Package managers (like `apt` or `pkg`) cannot directly place new executable ELF binaries in the `nativeLibraryDir` dynamically.

### Strategy 2: Embed BusyBox/Bash as Native Libraries via `NativeShellLoader`
**How it works:** Core shells are compiled as shared `*.so` libraries that expose an initialization JNI function. The Java application uses `System.loadLibrary()`, and the C++ code invokes the shell's `main()` function internally without a `fork()/execve()` boundary.
- **Pros:** High performance. Bypasses `execve()` completely.
- **Cons:** Does not allow arbitrary process spanning because we can't `fork()` effectively from the JVM process without breaking Android lifecycle invariants. Managing stdin/stdout loops in the same memory partition as the Android UI introduces severe stability risks.

### Strategy 3: Implement `libtxruntime.so` to Dispatch Applets
**How it works:** Instead of spawning new processes, `libtxruntime.so` intercepts `fork`/`exec` requests and dynamically links against applets formatted as shared objects (e.g. `libls.so`).
- **Pros:** Complete control.
- **Cons:** Exceptionally high engineering overhead. Every single Linux CLI tool would need to be rewritten/recompiled as a position-independent shared object (`.so`).

### Strategy 4: Use `execve()` Only on Allowed OS Locations
**How it works:** The only place we execute binaries from is `context.applicationInfo.nativeLibraryDir`. Any dynamically downloaded code (scripts) runs through the core native shell (Python, Bash, Ash) loaded from `nativeLibraryDir`.
- **Pros:** Keeps standard Linux process architecture (processes are real OS processes).
- **Cons:** Dynamic binary package managers (e.g., `apt install htop`) are broken because `htop` would be downloaded to writable data, and SELinux would block executing it.

---

## 4. Modernizing Package Management and Proot (The Termux Future)

Because SELinux prevents executing dynamically downloaded ELF binaries from writable storage on `targetSdkVersion` 34+, we will face issues when building a package manager.

**How UserLAnd / Modern Termux handles this:**
1. **PROOT (PRoot):** We package a statically linked `libproot.so` via `jniLibs`.
2. **Execution Hook:** We execute `libproot.so` (which is allowed since it's in `nativeLibraryDir`).
3. **Syscall Interception:** PROOT uses `ptrace` to intercept all `execve()` system calls made by the guest userspace.
4. **Bypass:** When the user types `./my_downloaded_executable`, PROOT intercepts the `execve`. Since the kernel natively blocks it, PROOT instead loads a statically compiled Linux loader (`libld.so`), manually maps the ELF sections of `./my_downloaded_executable` into memory, and jumps to its entry point.

### The TX Terminal Production Plan

To build a fully compliant Android 13/14/15 terminal:

#### Stage 1: Core Shell (Immediate Priority)
- Package a `libbusybox.so` (and ideally `libbash.so`) in `jniLibs`.
- `TerminalEngine` invokes `execve(nativeLibraryDir + "/libbusybox.so", ["ash", ...])`.
- This provides an immediate, functional, robust internal shell using standard Android API rules.

#### Stage 2: Userspace & Symlinks
- The shell script initialization (e.g., `.bashrc`) sets `PATH=nativeLibraryDir:$PATH`.
- For BusyBox applets, we can no longer rely on symlinking `ls -> busybox` in a writable folder and calling `execve("ls")` (since `ls` would live in writable space, `W^X` kills it).
- Instead, we run applets natively via `libbusybox.so ls`, or use shell command wrappers instead of symlinks.

#### Stage 3: PROOT & Dynamic Packaging
- To support `apt` and dynamic package dropping: We package `libproot.so` alongside `libbusybox.so`.
- The terminal session actually initiates PRoot. PRoot intercepts `execve`, loading dynamically downloaded binaries entirely in userspace using a custom ELF loader or `memfd_create` patterns if supported.

---

## Conclusion

The legacy `targetSdkVersion` 28 hack is dead. TX Terminal must pivot to the **`jniLibs` Execution Strategy**.

**Next Actionable Steps for Implementation:**
1. Place a compiled `busybox-arm64-v8a` binary into `app/src/main/jniLibs/arm64-v8a/libbusybox.so`.
2. Update `BootstrapInstaller` to locate `context.applicationInfo.nativeLibraryDir`.
3. Update `TerminalEngine` to execute `libbusybox.so` instead of extracting it to `runtime/usr/bin`.
4. Modify `PATH` and initial PTY environments to leverage the `nativeLibraryDir`.
