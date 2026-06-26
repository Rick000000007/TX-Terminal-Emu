package com.example.terminal

import org.junit.Test
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue

class ScreenBufferTest {
    @Test
    fun testScreenBufferCursorPositioning() {
        val buffer = ScreenBuffer(24, 80)
        
        buffer.putChar("a")
        buffer.putChar("b")
        buffer.putChar("\r")
        buffer.putChar("c")
        
        val row0 = buffer.buffer[0]
        assertEquals("c", row0.cells[0].text)
        assertEquals("b", row0.cells[1].text)
    }

    @Test
    fun testAnsiEscapeSequences() {
        val emulator = TerminalEmulator()
        val text = "Hello\u001B[31mRed\u001B[0mWorld"
        emulator.processBytes(text.toByteArray(), text.length)
        
        val res = emulator.render()
        val s = res.first.joinToString("\n") { it.text }
        assertTrue(s.contains("HelloRedWorld"))
    }
    
    @Test
    fun testAnsiOscSequencesIgnored() {
        val emulator = TerminalEmulator()
        val text = "\u001B]0;user@host:~\u0007prompt$"
        emulator.processBytes(text.toByteArray(), text.length)
        
        val res = emulator.render()
        val s = res.first.joinToString("\n") { it.text }
        assertTrue(s.contains("prompt$"))
        assertTrue(!s.contains("user@host"))
    }
    
    @Test
    fun testNewlineHandling() {
        val emulator = TerminalEmulator()
        val text = "echo test\r\ntest\r\n~ $"
        emulator.processBytes(text.toByteArray(), text.length)
        
        val res = emulator.render()
        val s = res.first.joinToString("\n") { it.text }.trim()
        
        println("testNewlineHandling output:")
        println(s)
        assertTrue(s.contains("echo test\ntest\n~ $"))
    }
    
    @Test
    fun testJustLF() {
        val emulator = TerminalEmulator()
        val text = "echo test\ntest\n~ $"
        emulator.processBytes(text.toByteArray(), text.length)
        
        val res = emulator.render()
        val s = res.first.joinToString("\n") { it.text }.trim()
        
        println("testJustLF output:")
        println(s)
        assertTrue(s.contains("echo test\ntest\n~ $"))
    }
    
    @Test
    fun testEndToEndVerify() {
        val emulator = TerminalEmulator()
        // verify echo hello
        val s1 = "home $ echo hello\r\n"
        emulator.processBytes(s1.toByteArray(), s1.length)
        val s2 = "hello\r\nhome $ "
        emulator.processBytes(s2.toByteArray(), s2.length)
        
        // verify pwd
        val s3 = "pwd\r\n"
        emulator.processBytes(s3.toByteArray(), s3.length)
        val s4 = "/data/data/home\r\nhome $ "
        emulator.processBytes(s4.toByteArray(), s4.length)
        
        // verify printf
        val s5 = "printf 'A\\nB\\nC\\n'\r\n"
        emulator.processBytes(s5.toByteArray(), s5.length)
        val s6 = "A\r\nB\r\nC\r\nhome $ "
        emulator.processBytes(s6.toByteArray(), s6.length)
        
        val res = emulator.render()
        val s = res.first.joinToString("\n") { it.text }.trim()
        
        println("testEndToEndVerify output:")
        println(s)
        assertTrue(s.contains("echo hello\nhello\nhome $ pwd\n/data/data/home\nhome $ printf 'A\\nB\\nC\\n'\nA\nB\nC\nhome $"))
    }

    @Test
    fun testClear() {
        val emulator = TerminalEmulator()
        emulator.processBytes("home $ ".toByteArray(), 7)
        emulator.processBytes("clear\r\n".toByteArray(), 7)
        
        // bash clear command usually outputs \u001B[H\u001B[2J or similar
        emulator.processBytes("\u001B[H\u001B[2J".toByteArray(), 7)
        emulator.processBytes("home $ ".toByteArray(), 7)
        
        val res = emulator.render()
        val s = res.first.joinToString("\n") { it.text }.trim()
        
        println("testClear output:")
        println(s)
        assertTrue(s == "home $")
    }
    
    @Test
    fun testDirectoryListing() {
        val emulator = TerminalEmulator()
        val s1 = "home $ ls\r\n"
        emulator.processBytes(s1.toByteArray(), s1.length)
        
        val s2 = "home $ mkdir demo\r\n"
        emulator.processBytes(s2.toByteArray(), s2.length)
        val s3 = "home $ ls\r\n"
        emulator.processBytes(s3.toByteArray(), s3.length)
        val s4 = "demo\r\nhome $ "
        emulator.processBytes(s4.toByteArray(), s4.length)
        
        val res = emulator.render()
        val s = res.first.joinToString("\n") { it.text }.trim()
        
        println("testDirectoryListing output:")
        println(s)
        assertTrue(s.contains("home $ ls\nhome $ mkdir demo\nhome $ ls\ndemo\nhome $"))
    }
}