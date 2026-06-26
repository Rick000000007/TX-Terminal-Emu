# Backspace Investigation: Forensic Trace

## Event Flow Trace
The bug (two characters removed for one backspace press) is caused by duplicate event processing within the input handling pipeline. 

1. **Android Keyboard** triggers a backspace event, typically via `sendKeyEvent(KEYCODE_DEL)` for terminal text fields.
2. **TerminalInputView.InputConnection**: `sendKeyEvent(event)` is invoked.
3. The overridden `sendKeyEvent` intercepts the event, explicitly calls `onKey("\u007F")`, and then returns `super.sendKeyEvent(event)`.
4. **TerminalEngine**: The first `onKey("\u007F")` invokes `TerminalEngine.sendInput("\u007F")` which calls `writer.write(0x7f)` (writing to the PTY).
5. **View Hierarchy**: The `super.sendKeyEvent(event)` call delegates back to `BaseInputConnection`, which dispatches the hardware key event down the Android view hierarchy.
6. **TerminalInputView.onKeyDown**: The view's `onKeyDown` receives the exact same dispatched `KEYCODE_DEL` event.
7. `onKeyDown` intercepts `KEYCODE_DEL` and calls `onKey("\u007F")` a second time.
8. **TerminalEngine**: The second `onKey("\u007F")` invokes `TerminalEngine.sendInput("\u007F")` which calls `writer.write(0x7f)` to the PTY again.
9. **Shell (`ash`)**: The shell receives two consecutive `0x7f` bytes and processes two separate character deletions.
10. **PTY Echo**: For each deletion, `ash` echoes `\b \b` (backspace, space, backspace) back through the PTY stdout.
11. **Renderer**: `TerminalEmulator` parses the duplicated `\b \b` sequences, causing the `ScreenBuffer` to remove two characters visually.

## Component Deletion Responsibility
- **TerminalInputView (InputConnection/View)**: Erroneously *duplicates* the deletion request by handling the same event at two different layers (IME layer and View layer).
- **Shell (`ash`) / PTY**: Actually *performs* the logical deletion and emits the ANSI/control character erase sequence (`\b \b`).
- **ScreenBuffer / Renderer**: Visually *applies* the deletion by overwriting the character cells with spaces based on the shell's echo.

## NativePty.write() Calls
**Determine whether one Backspace generates one or two NativePty.write() calls.**
- One Backspace generates **TWO** `NativePty.write(0x7f)` calls.

*(Note: If the keyboard uses `deleteSurroundingText(1, 0)` instead of `sendKeyEvent`, it generates up to THREE calls because `deleteSurroundingText` triggers `onKey`, then calls `super` which synthesizes a `sendKeyEvent`, triggering both of the aforementioned duplicate handlers).*

## Detailed Event Log
```text
[t=000] Android Keyboard            : sendKeyEvent(ACTION_DOWN, KEYCODE_DEL)
[t=001] InputConnection             : sendKeyEvent(ACTION_DOWN, KEYCODE_DEL)
[t=002] TerminalScreen              : onKey("\u007F")
[t=003] TerminalEngine              : sendInput("\u007F")
[t=004] NativePty                   : writer.write(0x7f)                      <-- First Deletion
[t=005] BaseInputConnection         : super.sendKeyEvent(event)
[t=006] ViewRootImpl                : dispatchInputEvent()
[t=007] TerminalInputView (View)    : onKeyDown(KEYCODE_DEL)
[t=008] TerminalScreen              : onKey("\u007F")
[t=009] TerminalEngine              : sendInput("\u007F")
[t=010] NativePty                   : writer.write(0x7f)                      <-- Second Deletion
[t=011] Shell (ash)                 : processes first 0x7f
[t=012] PTY Echo                    : emits '\b \b'
[t=013] Shell (ash)                 : processes second 0x7f
[t=014] PTY Echo                    : emits '\b \b'
[t=015] TerminalEmulator            : processBytes()
[t=016] ScreenBuffer                : cursorX--, write(' '), cursorX--
[t=017] ScreenBuffer                : cursorX--, write(' '), cursorX--
[t=018] Renderer                    : updates display ("hel")
```
