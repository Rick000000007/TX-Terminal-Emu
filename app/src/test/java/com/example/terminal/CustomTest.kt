package com.example.terminal
import org.junit.Test
class CustomTest {
    @Test
    fun testOutput() {
        val emu = TerminalEmulator()
        val text = "$ ls\nlogo\n$ pwd\n/data/user\n$ "
        emu.processBytes(text.toByteArray(), text.length)
        
        val active = emu.javaClass.getDeclaredField("buffer").apply { isAccessible = true }.get(emu) as ScreenBuffer
        println("cursorY: ${active.cursorY}, cursorX: ${active.cursorX}")
        
        val out = emu.render().first.joinToString("\n") { it.text }.trimEnd()
        println("TESTOUTPUT_START\n" + out + "\nTESTOUTPUT_END")
    }
}
