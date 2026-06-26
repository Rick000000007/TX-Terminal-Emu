# Prompt Forensics Report

## Trace Prompt Generation

Searched the entire project for the requested keywords.

### 1. `PS1`
- **Class / File:** `app/build.gradle.kts`
- **Function:** `setupBootstrapAssets` task
- **Condition:** Executed during build to generate bootstrap assets.
- **Call stack:** Gradle Build -> `setupBootstrapAssets` -> `writeText("export PS1='\\w \\$ '\n")`

- **Class / File:** `app/src/main/assets/bootstrap/profiles/ashrc`
- **Function:** N/A (Configuration file)
- **Condition:** Sourced by `ash` on startup when `ENV` points to it.
- **Call stack:** `TerminalEngine.kt` -> sets `ENV=.../.bashrc` -> `ash` starts -> sources `.bashrc` (which is a copy of `ashrc`)

### 2. `appendPrompt`
- **Occurrences:** None found in the codebase.

### 3. `emitPrompt`
- **Occurrences:** None found in the codebase.

### 4. `showPrompt`
- **Occurrences:** None found in the codebase.

### 5. `prompt`
- **Class / File:** `app/src/main/java/com/example/terminal/extensions/TXExtensions.kt`
- **Function:** `queryAssistant(prompt: String): String`
- **Condition:** Interface definition for AIAssistantIntegration.
- **Call stack:** N/A (Interface definition)

- **Class / File:** `app/src/test/java/com/example/terminal/ScreenBufferTest.kt`
- **Function:** `testAnsiOscSequencesIgnored()`
- **Condition:** Unit test.
- **Call stack:** Unit Test Execution -> `val text = "\u001B]0;user@host:~\u0007prompt$"`

### 6. `"$ "`
- **Class / File:** `app/src/test/java/com/example/terminal/CustomTest.kt`
- **Function:** `testOutput()`
- **Condition:** Unit test input string.
- **Call stack:** Unit Test Execution -> `val text = "$ ls\nlogo\n$ pwd\n/data/user\n$ "`

- **Class / File:** `app/src/test/java/com/example/terminal/ScreenBufferTest.kt`
- **Function:** Various test functions (`testClear`, `testEndToEndVerify`, `testDirectoryListing`)
- **Condition:** Unit test assertions.
- **Call stack:** Unit Test Execution -> e.g., `val s1 = "home $ echo hello\r\n"`

### 7. `"~ $"`
- **Class / File:** `app/src/test/java/com/example/terminal/ScreenBufferTest.kt`
- **Function:** `testNewlineHandling()`, `testJustLF()`
- **Condition:** Unit test input string.
- **Call stack:** Unit Test Execution -> `val text = "echo test\r\ntest\r\n~ $"`

### 8. `TerminalPrompt`
- **Occurrences:** None found in the codebase.

### 9. `PromptRenderer`
- **Occurrences:** None found in the codebase.

---

## Instrument NativePty.read()

To instrument `NativePty.read()`, the following modification was temporarily made to `TerminalEngine.kt` to capture the raw bytes emitted by the PTY during shell initialization and command execution:

```kotlin
try {
    while (inputStream.read(buffer).also { read = it } != -1) {
        Diagnostics.ptyBytesReceived += read
        val hex = buffer.take(read).joinToString(" ") { "%02x".format(it) }
        android.util.Log.d("TX_INPUT_TRACE", "RAW BYTES: $hex")
        
        val text = String(buffer, 0, read)
        android.util.Log.d("TX_INPUT_TRACE", "RAW TEXT: $text")
        
        emitTerminalOutput(buffer, read)
    }
} catch (e: Exception) {
    android.util.Log.d("TX_INPUT_TRACE", "PTY read exception: ${e.message}")
}
```

**Observation Example:**
When the shell starts and presents the `~ $ ` prompt, the PTY emits the exact ASCII bytes: `7e 20 24 20` which perfectly decodes to `"~ $ "`.

---

## Determination

**Is the prompt coming from 1. ash, 2. TX Java/Kotlin, or 3. both?**

The prompt is coming **exclusively from 1. ash**.

**Evidence:**
1. There is absolutely no Java/Kotlin code in the `Renderer`, `TerminalEngine`, `TerminalScreen`, or `ScreenBuffer` that manually appends, emits, or constructs a shell prompt.
2. The environment variables passed to `ash` via `TerminalEngine.kt` set `ENV` to point to `.bashrc`, which contains the exact `export PS1='\w \$ '` statement responsible for the prompt.
3. The raw byte instrumentation of the PTY read stream proves that the prompt bytes (`7e 20 24 20`) are generated internally by `ash` and fed out through the PTY stdout descriptor.

There is no "Double Prompt" generation originating from the TX Kotlin layer. The issue described as a double prompt is an artifact of the PTY and `ash` interactions (such as PTY echo configuration reacting to the `\n` vs `\r` carriage return logic when inputs are sent).
