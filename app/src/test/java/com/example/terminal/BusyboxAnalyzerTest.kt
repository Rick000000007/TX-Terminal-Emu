package com.example.terminal

import org.junit.Test
import java.io.File
import java.net.URL
import java.net.HttpURLConnection
import java.security.MessageDigest
import java.util.zip.ZipFile

class BusyboxAnalyzerTest {

    @Test
    fun analyzeBusybox() {
        val tempZip = File.createTempFile("busybox", ".zip")
        downloadFile("https://github.com/meefik/busybox/releases/download/1.34.1/busybox-v1_34_1.zip", tempZip)
        val zf = java.util.zip.ZipFile(tempZip)
        for (entry in zf.entries()) {
            if (entry.name.contains("busybox")) {
                println("Zip Entry: " + entry.name + " size: " + entry.size)
            }
        }
    }
    
    private fun downloadFile(urlStr: String, dest: File) {
        var currentUrl = urlStr
        var redirects = 0
        while (redirects < 5) {
            val url = URL(currentUrl)
            val conn = url.openConnection() as HttpURLConnection
            conn.instanceFollowRedirects = false
            val status = conn.responseCode
            if (status == HttpURLConnection.HTTP_MOVED_TEMP || status == HttpURLConnection.HTTP_MOVED_PERM || status == HttpURLConnection.HTTP_SEE_OTHER) {
                currentUrl = conn.getHeaderField("Location")
                redirects++
            } else if (status in 200..299) {
                conn.inputStream.use { input ->
                    dest.outputStream().use { output ->
                        input.copyTo(output)
                    }
                }
                return
            } else {
                throw Exception("Failed to download " + urlStr + ": " + status)
            }
        }
        throw Exception("Too many redirects for " + urlStr)
    }
}
