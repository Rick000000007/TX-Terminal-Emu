import sys

path = sys.argv[1]
with open(path, "r") as f:
    text = f.read()

start_str = '                    testStderr = "Exception: ${e.message}"'
end_str = '                """.trimMargin().replace("\\n", "\\r\\n") + "\\r\\n"'

idx1 = text.find(start_str)
idx2 = text.find(end_str, idx1)

if idx1 == -1 or idx2 == -1:
    print("Not found")
    sys.exit(1)

text1 = text[:idx1]
text2 = text[idx2 + len(end_str):]

replacement = '''                    test1Stderr = "Exception: ${e.message}"
                }

                var test2ExitCode = "-1"
                var test2Stdout = ""
                val test2FullOut = mutableListOf<String>()
                
                try {
                    val pbTest = ProcessBuilder(libBB.absolutePath, "--list")
                    val procTest = pbTest.start()
                    procTest.waitFor()
                    test2ExitCode = procTest.exitValue().toString()
                    val out = procTest.inputStream.bufferedReader().readText().split("\\n").map { it.trim() }.filter { it.isNotEmpty() }
                    test2FullOut.addAll(out)
                    test2Stdout = out.take(30).joinToString(" ")
                } catch (e: Exception) {
                }

                var test3ExitCode = "-1"
                var test3Stdout = ""
                var test3Stderr = ""
                
                try {
                    val pbTest = ProcessBuilder(libBB.absolutePath, "sh", "-c", "echo test_sh_hello")
                    val procTest = pbTest.start()
                    procTest.waitFor()
                    test3ExitCode = procTest.exitValue().toString()
                    test3Stdout = procTest.inputStream.bufferedReader().readText().replace("\\n", " ")
                    test3Stderr = procTest.errorStream.bufferedReader().readText().replace("\\n", " ")
                } catch (e: Exception) {
                    test3Stderr = "Exception: ${e.message}"
                }
                
                val debugInfo = """
                    | \\u001B[33m--- TX BusyBox Applet Execution Verification --- \\u001B[0m
                    |TEST 1 (libbusybox.so --help)
                    |  Exit code: $test1ExitCode
                    |  STDOUT: $test1Stdout
                    |  STDERR: $test1Stderr
                    |
                    |TEST 2 (libbusybox.so --list)
                    |  Exit code: $test2ExitCode
                    |  First 50 applets: $test2Stdout...
                    |  ash exists: ${test2FullOut.contains("ash")}
                    |  sh exists: ${test2FullOut.contains("sh")}
                    |
                    |TEST 3 (libbusybox.so sh -c echo test...)
                    |  Exit code: $test3ExitCode
                    |  STDOUT: $test3Stdout
                    |  STDERR: $test3Stderr
                    |
                    |--- DISPLAY ON SCREEN ---
                    |BusyBox executable:
                    |  ${if (test1ExitCode == "0" || test1Stderr.contains("Usage:") || test1Stderr.contains("BusyBox")) "PASS" else "FAIL"}
                    |sh applet:
                    |  ${if (test2FullOut.contains("sh") && test3ExitCode == "0") "PASS" else "FAIL"}
                    |PTY launch:
                    |  WAITING
                    |Prompt received:
                    |  WAITING
                    |--------------------------------
                """.trimMargin().replace("\\n", "\\r\\n") + "\\r\\n"'''

with open(path, "w") as f:
    f.write(text1 + replacement + text2)
print("Done")
