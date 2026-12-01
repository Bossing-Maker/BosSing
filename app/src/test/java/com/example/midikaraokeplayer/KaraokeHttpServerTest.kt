package com.example.midikaraokeplayer

import com.example.midikaraokeplayer.model.SongItem
import com.example.midikaraokeplayer.model.SongMediaType
import com.example.midikaraokeplayer.server.KaraokeHttpServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.Socket
import java.net.URL
import java.nio.charset.StandardCharsets

class KaraokeHttpServerTest {

    private var server: KaraokeHttpServer? = null
    private var reservedSongNumber: Int? = null
    private var lastControlAction: String? = null
    private var lastRating: Int? = null
    private var lastRatingGuest: String? = null

    @Before
    fun setup() {
        val testSongs = listOf(
            SongItem(
                id = "1",
                title = "Simply the Best",
                artist = "Tina Turner",
                fileSizeFormatted = "45 KB",
                durationFormatted = "04:12",
                uriString = "content://test/1",
                mediaType = SongMediaType.MIDI,
                songNumber = 79
            ),
            SongItem(
                id = "2",
                title = "Dancing Queen",
                artist = "ABBA",
                fileSizeFormatted = "50 KB",
                durationFormatted = "03:50",
                uriString = "content://test/2",
                mediaType = SongMediaType.MIDI,
                songNumber = 123
            )
        )

        server = KaraokeHttpServer(
            port = 0, // Port 0 binds to any available free port
            getStatus = {
                KaraokeHttpServer.ServerStatus(
                    isPlaying = true,
                    currentSongTitle = "Simply the Best",
                    currentArtist = "Tina Turner",
                    currentKey = 1,
                    currentTempo = 0,
                    queueCount = 1,
                    queuedSongTitles = listOf("Dancing Queen"),
                    queuedSongs = listOf(
                        KaraokeHttpServer.QueuedSongInfo(
                            index = 0,
                            songNumber = 123,
                            title = "Dancing Queen",
                            artist = "ABBA"
                        )
                    ),
                    crowdRatingAvg = 4.8f,
                    crowdRatingCount = 5
                )
            },
            searchSongs = { query ->
                testSongs.filter {
                    it.title.contains(query, ignoreCase = true) ||
                            it.artist.contains(query, ignoreCase = true) ||
                            it.songNumber.toString().contains(query)
                }
            },
            onReserveSong = { num, isFirst ->
                reservedSongNumber = num
                true
            },
            onControlAction = { action ->
                lastControlAction = action
            },
            getSongbookHtml = {
                "<html><body><h1>BosSing Songbook</h1><p>Simply the Best</p></body></html>"
            },
            getSoundBytes = { fileName ->
                if (fileName == "n5.mp3") byteArrayOf(1, 2, 3, 4) else null
            },
            onRateSong = { rating, guestName ->
                lastRating = rating
                lastRatingGuest = guestName
                true
            }
        )
        server?.start()
    }

    @After
    fun teardown() {
        server?.stop()
    }

    @Test
    fun testGetHtmlPage() {
        val s = server ?: return
        val url = URL("http://127.0.0.1:${s.activePort}/")
        val conn = url.openConnection() as HttpURLConnection
        conn.connectTimeout = 2000
        conn.readTimeout = 2000
        conn.requestMethod = "GET"

        assertEquals(200, conn.responseCode)
        val body = conn.inputStream.bufferedReader().use { it.readText() }
        assertTrue("Page should contain BosSing Karaoke", body.contains("BosSing Karaoke"))
        assertTrue("Page should contain connection status dot", body.contains("status-dot"))
        assertTrue("Page should contain Artist display element", body.contains("nowArtist"))
        assertTrue("Page should contain key buttons with IDs", body.contains("btnKeyDown") && body.contains("btnKeyUp"))
        assertTrue("Page should contain tempo buttons with IDs", body.contains("btnTemDown") && body.contains("btnTemUp"))
        assertTrue("Page should contain buttons", body.contains("PLAY / PAUSE"))
        assertTrue("Page should contain keypad deck", body.contains("keypad-deck"))
        assertTrue("Page should contain glowing dial display", body.contains("dialDigits"))
        assertTrue("Page should contain REC button", body.contains("REC"))
        assertTrue("Page should contain RSV List button", body.contains("RSV List"))
        assertTrue("Page should contain BGV button", body.contains("BGV"))
        assertTrue("Page should contain RESERVE button", body.contains("RESERVE"))
        assertTrue("Page should contain CANCEL button", body.contains("CANCEL"))
        assertTrue("Page should contain Priority RSV button", body.contains("Priority RSV"))
        assertTrue("Page should contain Search Modal", body.contains("searchModal"))
        assertTrue("Page should contain Queue Modal", body.contains("queueModal"))
        assertTrue("Page should contain digit voice sound logic", body.contains("pressDigit"))
        assertTrue("Page should contain dial play/pause handler", body.contains("handlePlayPauseClick"))
    }

    @Test
    fun testGetStatusApi() {
        val s = server ?: return
        val url = URL("http://127.0.0.1:${s.activePort}/api/status")
        val conn = url.openConnection() as HttpURLConnection
        conn.connectTimeout = 2000
        conn.readTimeout = 2000

        assertEquals(200, conn.responseCode)
        val body = conn.inputStream.bufferedReader().use { it.readText() }
        assertTrue("Response should contain song title", body.contains("Simply the Best"))
        assertTrue("Response should contain artist", body.contains("\"currentArtist\":\"Tina Turner\""))
        assertTrue("Response should contain isPlaying", body.contains("\"isPlaying\":true"))
        assertTrue("Response should contain isSongActive", body.contains("\"isSongActive\":"))
        assertTrue("Response should contain isMelodyGuideOn", body.contains("\"isMelodyGuideOn\":"))
        assertTrue("Response should contain queuedDetails", body.contains("\"queuedDetails\":"))
        assertTrue("Response should contain Dancing Queen in queuedDetails", body.contains("Dancing Queen"))
        assertTrue("Response should contain activeSingers", body.contains("\"activeSingers\":"))
        assertTrue("Response should contain bgvText", body.contains("\"bgvText\":"))
        assertTrue("Response should contain isAppForeground", body.contains("\"isAppForeground\":true"))
    }

    @Test
    fun testSearchSongsApi() {
        val s = server ?: return
        val url = URL("http://127.0.0.1:${s.activePort}/api/songs?q=queen")
        val conn = url.openConnection() as HttpURLConnection
        conn.connectTimeout = 2000
        conn.readTimeout = 2000

        assertEquals(200, conn.responseCode)
        val body = conn.inputStream.bufferedReader().use { it.readText() }
        assertTrue("Should find Dancing Queen", body.contains("Dancing Queen"))
    }

    @Test
    fun testPostReserveSong() {
        val s = server ?: return
        val url = URL("http://127.0.0.1:${s.activePort}/api/reserve")
        val conn = url.openConnection() as HttpURLConnection
        conn.requestMethod = "POST"
        conn.doOutput = true
        conn.setRequestProperty("Content-Type", "application/json")
        conn.connectTimeout = 2000
        conn.readTimeout = 2000

        OutputStreamWriter(conn.outputStream).use {
            it.write("{\"songNumber\": 79, \"isFirst\": false}")
        }

        assertEquals(200, conn.responseCode)
        assertEquals(79, reservedSongNumber)
    }

    @Test
    fun testPostControlAction() {
        val s = server ?: return
        val url = URL("http://127.0.0.1:${s.activePort}/api/control")
        val conn = url.openConnection() as HttpURLConnection
        conn.requestMethod = "POST"
        conn.doOutput = true
        conn.setRequestProperty("Content-Type", "application/json")
        conn.connectTimeout = 2000
        conn.readTimeout = 2000

        OutputStreamWriter(conn.outputStream).use {
            it.write("{\"action\": \"cheer\"}")
        }

        assertEquals(200, conn.responseCode)
        assertEquals("cheer", lastControlAction)

        // Test prev action
        val conn2 = url.openConnection() as HttpURLConnection
        conn2.requestMethod = "POST"
        conn2.doOutput = true
        conn2.setRequestProperty("Content-Type", "application/json")
        OutputStreamWriter(conn2.outputStream).use { it.write("{\"action\": \"prev\"}") }
        assertEquals(200, conn2.responseCode)
        assertEquals("prev", lastControlAction)

        // Test melody_toggle action
        val conn3 = url.openConnection() as HttpURLConnection
        conn3.requestMethod = "POST"
        conn3.doOutput = true
        conn3.setRequestProperty("Content-Type", "application/json")
        OutputStreamWriter(conn3.outputStream).use { it.write("{\"action\": \"melody_toggle\"}") }
        assertEquals(200, conn3.responseCode)
        assertEquals("melody_toggle", lastControlAction)

        // Test bgv action
        val conn4 = url.openConnection() as HttpURLConnection
        conn4.requestMethod = "POST"
        conn4.doOutput = true
        conn4.setRequestProperty("Content-Type", "application/json")
        OutputStreamWriter(conn4.outputStream).use { it.write("{\"action\": \"bgv\"}") }
        assertEquals(200, conn4.responseCode)
        assertEquals("bgv", lastControlAction)

        // Test digit action
        val connDigit = url.openConnection() as HttpURLConnection
        connDigit.requestMethod = "POST"
        connDigit.doOutput = true
        connDigit.setRequestProperty("Content-Type", "application/json")
        OutputStreamWriter(connDigit.outputStream).use { it.write("{\"action\": \"digit\", \"digit\": 5}") }
        assertEquals(200, connDigit.responseCode)
        assertEquals("digit_5", lastControlAction)

        // Test play_song action
        val connPlaySong = url.openConnection() as HttpURLConnection
        connPlaySong.requestMethod = "POST"
        connPlaySong.doOutput = true
        connPlaySong.setRequestProperty("Content-Type", "application/json")
        OutputStreamWriter(connPlaySong.outputStream).use { it.write("{\"action\": \"play_song\", \"songNumber\": 79}") }
        assertEquals(200, connPlaySong.responseCode)
        assertEquals("play_song:79", lastControlAction)

        // Test remove_queue action
        val connRemove = url.openConnection() as HttpURLConnection
        connRemove.requestMethod = "POST"
        connRemove.doOutput = true
        connRemove.setRequestProperty("Content-Type", "application/json")
        OutputStreamWriter(connRemove.outputStream).use { it.write("{\"action\": \"remove_queue\", \"index\": 0}") }
        assertEquals(200, connRemove.responseCode)
        assertEquals("remove_queue:0", lastControlAction)

        // Test clear_queue action
        val connClear = url.openConnection() as HttpURLConnection
        connClear.requestMethod = "POST"
        connClear.doOutput = true
        connClear.setRequestProperty("Content-Type", "application/json")
        OutputStreamWriter(connClear.outputStream).use { it.write("{\"action\": \"clear_queue\"}") }
        assertEquals(200, connClear.responseCode)
        assertEquals("clear_queue", lastControlAction)
    }

    @Test
    fun testRateSongEndpoint() {
        val s = server ?: return
        val url = URL("http://127.0.0.1:${s.activePort}/api/rate")
        val conn = url.openConnection() as HttpURLConnection
        conn.connectTimeout = 2000
        conn.readTimeout = 2000
        conn.requestMethod = "POST"
        conn.doOutput = true
        conn.setRequestProperty("Content-Type", "application/json")
        OutputStreamWriter(conn.outputStream).use {
            it.write("{\"rating\": 5, \"guestName\": \"Judge Sarah\"}")
        }

        assertEquals(200, conn.responseCode)
        assertEquals(5, lastRating)
        assertEquals("Judge Sarah", lastRatingGuest)
    }

    @Test
    fun testSoundEndpoint() {
        val s = server ?: return
        val url = URL("http://127.0.0.1:${s.activePort}/api/sound/n5.mp3")
        val conn = url.openConnection() as HttpURLConnection
        conn.connectTimeout = 2000
        conn.readTimeout = 2000
        conn.requestMethod = "GET"

        assertEquals(200, conn.responseCode)
        assertEquals("audio/mpeg", conn.contentType)
        val bytes = conn.inputStream.use { it.readBytes() }
        assertEquals(4, bytes.size)
        assertEquals(1.toByte(), bytes[0])
    }

    @Test
    fun testGetSongbookEndpoint() {
        val s = server ?: return
        val url = URL("http://127.0.0.1:${s.activePort}/songbook")
        val conn = url.openConnection() as HttpURLConnection
        conn.connectTimeout = 2000
        conn.readTimeout = 2000
        conn.requestMethod = "GET"

        assertEquals(200, conn.responseCode)
        val body = conn.inputStream.bufferedReader().use { it.readText() }
        assertTrue("Songbook page should contain Simply the Best", body.contains("Simply the Best"))
    }

    @Test
    fun testSongbookBytesServedDirectly() {
        val customServer = KaraokeHttpServer(
            port = 0,
            getStatus = { server!!.let { KaraokeHttpServer.ServerStatus(false, "", "", 0, 0, 0, emptyList()) } },
            searchSongs = { emptyList() },
            onReserveSong = { _, _ -> true },
            onControlAction = {},
            getSongbookBytes = {
                "<!DOCTYPE html><html><body><h1>Fast Pre-Cached Songbook Bytes</h1></body></html>".toByteArray(Charsets.UTF_8)
            }
        )
        customServer.start()
        try {
            val url = URL("http://127.0.0.1:${customServer.activePort}/songbook")
            val conn = url.openConnection() as HttpURLConnection
            conn.connectTimeout = 2000
            conn.readTimeout = 2000
            conn.requestMethod = "GET"

            assertEquals(200, conn.responseCode)
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            assertTrue("Songbook page should contain pre-cached bytes text", body.contains("Fast Pre-Cached Songbook Bytes"))
        } finally {
            customServer.stop()
        }
    }

    @Test
    fun testOptionsPreflight() {
        val s = server ?: return
        val url = URL("http://127.0.0.1:${s.activePort}/api/reserve")
        val conn = url.openConnection() as HttpURLConnection
        conn.requestMethod = "OPTIONS"
        conn.connectTimeout = 2000
        conn.readTimeout = 2000

        assertEquals(204, conn.responseCode)
        val allowOrigin = conn.getHeaderField("Access-Control-Allow-Origin")
        assertEquals("*", allowOrigin)
    }

    @Test
    fun testReserveWithSingerName() {
        var receivedSongNumber = -1
        var receivedIsFirst = false
        var receivedSingerName: String? = null

        val customServer = KaraokeHttpServer(
            port = 0,
            getStatus = { KaraokeHttpServer.ServerStatus(false, "", "", 0, 0, 0, emptyList()) },
            searchSongs = { emptyList() },
            onReserveSong = { num, isFirst, singer ->
                receivedSongNumber = num
                receivedIsFirst = isFirst
                receivedSingerName = singer
                true
            },
            onControlAction = {}
        )
        customServer.start()
        try {
            val url = URL("http://127.0.0.1:${customServer.activePort}/api/reserve")
            val conn = url.openConnection() as HttpURLConnection
            conn.requestMethod = "POST"
            conn.doOutput = true
            conn.setRequestProperty("Content-Type", "application/json")
            conn.outputStream.bufferedWriter().use {
                it.write("""{"songNumber": 123456, "isFirst": true, "singerName": "🎤 Mike Diva"}""")
            }

            assertEquals(200, conn.responseCode)
            assertEquals(123456, receivedSongNumber)
            assertTrue(receivedIsFirst)
            assertEquals("🎤 Mike Diva", receivedSingerName)
        } finally {
            customServer.stop()
        }
    }

    @Test
    fun testPlaySongWithSingerName() {
        var receivedAction = ""

        val customServer = KaraokeHttpServer(
            port = 0,
            getStatus = { KaraokeHttpServer.ServerStatus(false, "", "", 0, 0, 0, emptyList()) },
            searchSongs = { emptyList() },
            onReserveSong = { _, _, _ -> true },
            onControlAction = { action -> receivedAction = action }
        )
        customServer.start()
        try {
            val url = URL("http://127.0.0.1:${customServer.activePort}/api/control")
            val conn = url.openConnection() as HttpURLConnection
            conn.requestMethod = "POST"
            conn.doOutput = true
            conn.setRequestProperty("Content-Type", "application/json")
            conn.outputStream.bufferedWriter().use {
                it.write("""{"action": "play_song", "songNumber": 105, "singerName": "🎤 Bossing John"}""")
            }

            assertEquals(200, conn.responseCode)
            assertEquals("play_song:105:🎤 Bossing John", receivedAction)
        } finally {
            customServer.stop()
        }
    }

    @Test
    fun testServerStatusWithCurrentSingerAndQueueSinger() {
        val customServer = KaraokeHttpServer(
            port = 0,
            getStatus = {
                KaraokeHttpServer.ServerStatus(
                    isPlaying = true,
                    currentSongTitle = "My Way",
                    currentArtist = "Frank Sinatra",
                    currentKey = 0,
                    currentTempo = 0,
                    queueCount = 1,
                    queuedSongTitles = listOf("Dancing Queen"),
                    queuedSongs = listOf(
                        KaraokeHttpServer.QueuedSongInfo(
                            index = 0,
                            songNumber = 123,
                            title = "Dancing Queen",
                            artist = "ABBA",
                            singerName = "👑 Queen Bea"
                        )
                    ),
                    currentSinger = "🎤 Bossing John"
                )
            },
            searchSongs = { emptyList() },
            onReserveSong = { _, _ -> true },
            onControlAction = {}
        )
        customServer.start()
        try {
            val url = URL("http://127.0.0.1:${customServer.activePort}/api/status")
            val conn = url.openConnection() as HttpURLConnection
            conn.requestMethod = "GET"

            assertEquals(200, conn.responseCode)
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            assertTrue(body.contains("\"currentSinger\":\"🎤 Bossing John\""))
            assertTrue(body.contains("\"singerName\":\"👑 Queen Bea\""))
        } finally {
            customServer.stop()
        }
    }

    @Test
    fun testHtmlPageContainsSingerModalAndBadge() {
        val s = server ?: return
        val url = URL("http://127.0.0.1:${s.activePort}/")
        val conn = url.openConnection() as HttpURLConnection
        conn.requestMethod = "GET"

        assertEquals(200, conn.responseCode)
        val html = conn.inputStream.bufferedReader().use { it.readText() }
        assertTrue("Web remote should include inline singer input", html.contains("inlineSingerInput"))
        assertTrue("Web remote should include QR share button", html.contains("SHARE QR"))
        assertTrue("Web remote should include QR modal", html.contains("qrModal"))
        assertTrue("Songbook link should NOT open new tab target=_blank", !html.contains("target=\"_blank\""))
    }

    @Test
    fun testHtmlPageContainsAdminModeElements() {
        val s = server ?: return
        val url = URL("http://127.0.0.1:${s.activePort}/")
        val conn = url.openConnection() as HttpURLConnection
        conn.requestMethod = "GET"

        assertEquals(200, conn.responseCode)
        val html = conn.inputStream.bufferedReader().use { it.readText() }
        assertTrue("Web remote should include role badge", html.contains("role-badge") && html.contains("roleBadge"))
        assertTrue("Web remote should include admin modal", html.contains("adminModal"))
        assertTrue("Web remote should include admin password input", html.contains("adminPasswordInput"))
        assertTrue("Web remote should include admin volume bar", html.contains("adminVolumeBar"))
        assertTrue("Web remote should include admin queue actions", html.contains("adminQueueActions"))
    }

    @Test
    fun testAdminVerifyAndControlRestrictions() {
        var lastAction = ""
        val customServer = KaraokeHttpServer(
            port = 0,
            getStatus = {
                KaraokeHttpServer.ServerStatus(
                    isPlaying = true,
                    currentSongTitle = "Dancing Queen",
                    currentArtist = "ABBA",
                    currentKey = 0,
                    currentTempo = 0,
                    queueCount = 1,
                    queuedSongTitles = listOf("Song A"),
                    queuedSongs = listOf(
                        KaraokeHttpServer.QueuedSongInfo(
                            index = 0,
                            songNumber = 1,
                            title = "Song A",
                            artist = "Artist A",
                            singerName = "Bossing Singer"
                        )
                    )
                )
            },
            searchSongs = { emptyList() },
            onReserveSong = { _, _, _ -> true },
            onControlAction = { lastAction = it },
            getAdminPassword = { "BosSingAdmin" }
        )
        customServer.start()
        try {
            val port = customServer.activePort

            // 1. Verify endpoint - wrong password
            val verifyUrl = URL("http://127.0.0.1:$port/api/admin/verify")
            val connFail = verifyUrl.openConnection() as HttpURLConnection
            connFail.requestMethod = "POST"
            connFail.doOutput = true
            connFail.setRequestProperty("Content-Type", "application/json")
            OutputStreamWriter(connFail.outputStream).use { it.write("""{"password":"WrongPassword"}""") }
            assertEquals(200, connFail.responseCode)
            val failResp = connFail.inputStream.bufferedReader().use { it.readText() }
            assertTrue(failResp.contains("\"success\":false"))

            // 2. Verify endpoint - correct password
            val connPass = verifyUrl.openConnection() as HttpURLConnection
            connPass.requestMethod = "POST"
            connPass.doOutput = true
            connPass.setRequestProperty("Content-Type", "application/json")
            OutputStreamWriter(connPass.outputStream).use { it.write("""{"password":"BosSingAdmin"}""") }
            assertEquals(200, connPass.responseCode)
            val passResp = connPass.inputStream.bufferedReader().use { it.readText() }
            assertTrue(passResp.contains("\"success\":true"))

            // 3. Control clear_queue without admin key -> 403 Forbidden
            val controlUrl = URL("http://127.0.0.1:$port/api/control")
            val connClearBlocked = controlUrl.openConnection() as HttpURLConnection
            connClearBlocked.requestMethod = "POST"
            connClearBlocked.doOutput = true
            connClearBlocked.setRequestProperty("Content-Type", "application/json")
            OutputStreamWriter(connClearBlocked.outputStream).use { it.write("""{"action":"clear_queue"}""") }
            assertEquals(403, connClearBlocked.responseCode)

            // 4. Control clear_queue with correct admin key -> 200 OK
            val connClearAllowed = controlUrl.openConnection() as HttpURLConnection
            connClearAllowed.requestMethod = "POST"
            connClearAllowed.doOutput = true
            connClearAllowed.setRequestProperty("Content-Type", "application/json")
            OutputStreamWriter(connClearAllowed.outputStream).use {
                it.write("""{"action":"clear_queue","adminKey":"BosSingAdmin"}""")
            }
            assertEquals(200, connClearAllowed.responseCode)
            assertEquals("clear_queue", lastAction)

            // 5. Volume control without admin key -> 403 Forbidden
            val connVolBlocked = controlUrl.openConnection() as HttpURLConnection
            connVolBlocked.requestMethod = "POST"
            connVolBlocked.doOutput = true
            connVolBlocked.setRequestProperty("Content-Type", "application/json")
            OutputStreamWriter(connVolBlocked.outputStream).use { it.write("""{"action":"vol_up"}""") }
            assertEquals(403, connVolBlocked.responseCode)

            // 6. Volume control with admin key -> 200 OK
            val connVolAllowed = controlUrl.openConnection() as HttpURLConnection
            connVolAllowed.requestMethod = "POST"
            connVolAllowed.doOutput = true
            connVolAllowed.setRequestProperty("Content-Type", "application/json")
            OutputStreamWriter(connVolAllowed.outputStream).use {
                it.write("""{"action":"vol_set","volume":0.8,"adminKey":"BosSingAdmin"}""")
            }
            assertEquals(200, connVolAllowed.responseCode)
            assertEquals("vol_set:0.8", lastAction)

            // 7. Remove queue - non-owner singer without admin key -> 403 Forbidden
            val connRemoveBlocked = controlUrl.openConnection() as HttpURLConnection
            connRemoveBlocked.requestMethod = "POST"
            connRemoveBlocked.doOutput = true
            connRemoveBlocked.setRequestProperty("Content-Type", "application/json")
            OutputStreamWriter(connRemoveBlocked.outputStream).use {
                it.write("""{"action":"remove_queue","index":0,"singerName":"DifferentPerson"}""")
            }
            assertEquals(403, connRemoveBlocked.responseCode)

            // 8. Remove queue - owner singer without admin key -> 200 OK
            val connRemoveAllowed = controlUrl.openConnection() as HttpURLConnection
            connRemoveAllowed.requestMethod = "POST"
            connRemoveAllowed.doOutput = true
            connRemoveAllowed.setRequestProperty("Content-Type", "application/json")
            OutputStreamWriter(connRemoveAllowed.outputStream).use {
                it.write("""{"action":"remove_queue","index":0,"singerName":"Bossing Singer"}""")
            }
            assertEquals(200, connRemoveAllowed.responseCode)
            assertEquals("remove_queue:0", lastAction)
        } finally {
            customServer.stop()
        }
    }

    @Test
    fun testPriorityReserveAdminOnly() {
        var lastReservedSong = -1
        var lastIsFirst = false
        val adminPassword = "SuperAdminPassword"

        val customServer = KaraokeHttpServer(
            port = 0,
            getStatus = { KaraokeHttpServer.ServerStatus(false, "", "", 0, 0, 0, emptyList()) },
            searchSongs = { emptyList() },
            onReserveSong = { num, isFirst, _ ->
                lastReservedSong = num
                lastIsFirst = isFirst
                true
            },
            onControlAction = {},
            getAdminPassword = { adminPassword }
        )
        customServer.start()
        try {
            val reserveUrl = URL("http://127.0.0.1:${customServer.activePort}/api/reserve")

            // 1. Regular reserve without admin key -> 200 OK
            val connRegular = reserveUrl.openConnection() as HttpURLConnection
            connRegular.requestMethod = "POST"
            connRegular.doOutput = true
            connRegular.setRequestProperty("Content-Type", "application/json")
            OutputStreamWriter(connRegular.outputStream).use {
                it.write("""{"songNumber": 101, "isFirst": false, "singerName": "Guest"}""")
            }
            assertEquals(200, connRegular.responseCode)
            assertEquals(101, lastReservedSong)
            assertFalse(lastIsFirst)

            // 2. Priority reserve without admin key -> 403 Forbidden
            val connPriorityBlocked = reserveUrl.openConnection() as HttpURLConnection
            connPriorityBlocked.requestMethod = "POST"
            connPriorityBlocked.doOutput = true
            connPriorityBlocked.setRequestProperty("Content-Type", "application/json")
            OutputStreamWriter(connPriorityBlocked.outputStream).use {
                it.write("""{"songNumber": 202, "isFirst": true, "singerName": "Guest"}""")
            }
            assertEquals(403, connPriorityBlocked.responseCode)

            // 3. Priority reserve with wrong admin key -> 403 Forbidden
            val connPriorityWrongKey = reserveUrl.openConnection() as HttpURLConnection
            connPriorityWrongKey.requestMethod = "POST"
            connPriorityWrongKey.doOutput = true
            connPriorityWrongKey.setRequestProperty("Content-Type", "application/json")
            OutputStreamWriter(connPriorityWrongKey.outputStream).use {
                it.write("""{"songNumber": 202, "isFirst": true, "adminKey": "WrongPass"}""")
            }
            assertEquals(403, connPriorityWrongKey.responseCode)

            // 4. Priority reserve with correct admin key -> 200 OK
            val connPriorityAllowed = reserveUrl.openConnection() as HttpURLConnection
            connPriorityAllowed.requestMethod = "POST"
            connPriorityAllowed.doOutput = true
            connPriorityAllowed.setRequestProperty("Content-Type", "application/json")
            OutputStreamWriter(connPriorityAllowed.outputStream).use {
                it.write("""{"songNumber": 303, "isFirst": true, "adminKey": "$adminPassword", "singerName": "Host"}""")
            }
            assertEquals(200, connPriorityAllowed.responseCode)
            assertEquals(303, lastReservedSong)
            assertTrue(lastIsFirst)
        } finally {
            customServer.stop()
        }
    }

    @Test
    fun testServeQrSvg() {
        val s = server ?: return
        val url = URL("http://127.0.0.1:${s.activePort}/api/qr")
        val conn = url.openConnection() as HttpURLConnection
        conn.requestMethod = "GET"

        assertEquals(200, conn.responseCode)
        assertEquals("image/svg+xml; charset=utf-8", conn.contentType)
        val svg = conn.inputStream.bufferedReader().use { it.readText() }
        assertTrue("QR endpoint should serve valid SVG", svg.contains("<svg") && svg.contains("</svg>"))
    }

    @Test
    fun testLeaderboardResetAndPodiumServing() {
        var resetCalled = false
        val customServer = KaraokeHttpServer(
            port = 0,
            getStatus = {
                KaraokeHttpServer.ServerStatus(
                    isPlaying = false,
                    currentSongTitle = "Test Song",
                    currentArtist = "Test Artist",
                    currentKey = 0,
                    currentTempo = 0,
                    queueCount = 0,
                    queuedSongTitles = emptyList()
                )
            },
            searchSongs = { emptyList() },
            onReserveSong = { _, _ -> true },
            onControlAction = {},
            getLeaderboard = {
                listOf(
                    com.example.midikaraokeplayer.model.LeaderboardEntry(
                        id = "1",
                        singerName = "Bossing",
                        songTitle = "At Ang Hirap",
                        score = 94,
                        difficulty = com.example.midikaraokeplayer.model.ScoringDifficulty.NORMAL,
                        dateEpochMs = System.currentTimeMillis()
                    )
                )
            },
            onResetLeaderboard = { resetCalled = true }
        )
        try {
            customServer.start()
            val port = customServer.activePort

            // 1. GET /api/leaderboard
            val urlGet = URL("http://127.0.0.1:$port/api/leaderboard")
            val connGet = urlGet.openConnection() as HttpURLConnection
            assertEquals(200, connGet.responseCode)
            val json = connGet.inputStream.bufferedReader().use { it.readText() }
            assertTrue(json.contains("Bossing") && json.contains("94"))

            // 2. POST /api/leaderboard/reset
            val urlReset = URL("http://127.0.0.1:$port/api/leaderboard/reset")
            val connReset = urlReset.openConnection() as HttpURLConnection
            connReset.requestMethod = "POST"
            assertEquals(200, connReset.responseCode)
            assertTrue(resetCalled)

            // 3. GET / (index.html) contains podium styles & modal
            val urlHtml = URL("http://127.0.0.1:$port/")
            val connHtml = urlHtml.openConnection() as HttpURLConnection
            val html = connHtml.inputStream.bufferedReader().use { it.readText() }
            assertTrue(html.contains("podium-container"))
            assertTrue(html.contains("podium-card"))
            assertTrue(html.contains("BOS-SING HALL OF FAME"))
        } finally {
            customServer.stop()
        }
    }

    @Test
    fun testServerSessionIdInStatusAndAdminVerify() {
        val adminPassword = "TestSecretPassword"
        val server = KaraokeHttpServer(
            port = 0,
            getStatus = {
                KaraokeHttpServer.ServerStatus(
                    isPlaying = false,
                    currentSongTitle = "Test Song",
                    currentArtist = "Test Artist",
                    currentKey = 0,
                    currentTempo = 0,
                    queueCount = 0,
                    queuedSongTitles = emptyList()
                )
            },
            searchSongs = { _ ->
                listOf(
                    SongItem(
                        id = "test-1",
                        title = "At Ang Hirap",
                        artist = "Bossing",
                        uriString = "content://test/song.mid",
                        songNumber = 12345
                    )
                )
            },
            onReserveSong = { _, _ -> true },
            onControlAction = {},
            getAdminPassword = { adminPassword }
        )
        try {
            server.start()
            val port = server.activePort
            val expectedSession = server.serverSessionId
            assertNotNull(expectedSession)
            assertTrue(expectedSession.isNotEmpty())

            // 1. GET /api/status contains sessionId
            val statusUrl = URL("http://127.0.0.1:$port/api/status")
            val statusConn = statusUrl.openConnection() as HttpURLConnection
            assertEquals(200, statusConn.responseCode)
            val statusJson = statusConn.inputStream.bufferedReader().use { it.readText() }
            assertTrue(statusJson.contains("\"sessionId\":\"$expectedSession\""))

            // 2. POST /api/admin/verify with valid password returns sessionId
            val verifyUrl = URL("http://127.0.0.1:$port/api/admin/verify")
            val verifyConn = verifyUrl.openConnection() as HttpURLConnection
            verifyConn.requestMethod = "POST"
            verifyConn.doOutput = true
            verifyConn.outputStream.use { it.write("""{"password":"TestSecretPassword"}""".toByteArray()) }
            assertEquals(200, verifyConn.responseCode)
            val verifyJson = verifyConn.inputStream.bufferedReader().use { it.readText() }
            assertTrue(verifyJson.contains("\"success\":true"))
            assertTrue(verifyJson.contains("\"sessionId\":\"$expectedSession\""))

            // 3. GET /api/songs?q=hirap returns matched song
            val songsUrl = URL("http://127.0.0.1:$port/api/songs?q=hirap")
            val songsConn = songsUrl.openConnection() as HttpURLConnection
            assertEquals(200, songsConn.responseCode)
            val songsJson = songsConn.inputStream.bufferedReader().use { it.readText() }
            assertTrue(songsJson.contains("At Ang Hirap"))
            assertTrue(songsJson.contains("12345"))
        } finally {
            server.stop()
        }
    }

    @Test
    fun testWebRemoteSingerReturnAndVisibility() {
        val s = server ?: return
        val url = URL("http://127.0.0.1:${s.activePort}/")
        val conn = url.openConnection() as HttpURLConnection
        conn.connectTimeout = 2000
        conn.readTimeout = 2000
        conn.requestMethod = "GET"

        assertEquals(200, conn.responseCode)
        val body = conn.inputStream.bufferedReader().use { it.readText() }

        assertTrue("initSingerProfile should update singer badge", body.contains("updateSingerBadge();"))

        // Must listen for pageshow, visibilitychange, and online to auto-reconnect on phone unlock/tab switch
        assertTrue("Should have pageshow listener for BFCache/back navigation", body.contains("pageshow"))
        assertTrue("Should have visibilitychange listener to pause polling during idle", body.contains("visibilitychange"))
        assertTrue("Should skip status polling when document is hidden", body.contains("if (document.hidden && !isManual) return;"))
        assertTrue("Should have online listener for automatic Wi-Fi link recovery", body.contains("window.addEventListener('online'"))
        assertTrue("Should have forceReconnect function for tactile status dot tap", body.contains("function forceReconnect()"))
        assertTrue("Should have reconnecting pulse-sync CSS", body.contains("status-dot.reconnecting") && body.contains("pulse-sync"))
        assertTrue("Should track round-trip ping latency", body.contains("performance.now() - startTime"))
        assertTrue("Should handle app background state in status update", body.contains("data.isAppForeground === false"))
        assertTrue("Should lock deck controls when TV app is backgrounded", body.contains("const isForeground = !currentServerStatus || currentServerStatus.isAppForeground !== false;"))
        assertTrue("Should provide fallback name in oldNameToSend for unhindered check-in", body.contains("previousSingerName || getStoredSingerName() || name"))
    }

    @Test
    fun testLiveReactionEndpointAndHtml() {
        var receivedEmoji = ""
        var receivedLabel = ""
        var receivedSender: String? = null

        val customServer = KaraokeHttpServer(
            port = 0,
            getStatus = {
                KaraokeHttpServer.ServerStatus(
                    isPlaying = true,
                    currentSongTitle = "Test Song",
                    currentKey = 0,
                    currentTempo = 0,
                    queueCount = 0,
                    queuedSongTitles = emptyList()
                )
            },
            searchSongs = { emptyList() },
            onReserveSong = { _, _ -> true },
            onControlAction = { },
            onReaction = { emoji, label, sender ->
                receivedEmoji = emoji
                receivedLabel = label
                receivedSender = sender
            }
        )

        try {
            val startRes = customServer.start()
            assertTrue(startRes.isSuccess)
            val port = customServer.activePort

            // 1. Verify HTML page contains reaction dock & buttons
            val getUrl = URL("http://127.0.0.1:$port/")
            val getConn = getUrl.openConnection() as HttpURLConnection
            assertEquals(200, getConn.responseCode)
            val html = getConn.inputStream.bufferedReader().use { it.readText() }
            assertTrue(html.contains("LIVE CROWD REACTIONS"))
            assertTrue(html.contains("sendReaction('👏', 'Clap'"))
            assertTrue(html.contains("sendReaction('🔥', 'Hype'"))

            // 2. POST /api/reaction triggers onReaction callback
            val reactUrl = URL("http://127.0.0.1:$port/api/reaction")
            val reactConn = reactUrl.openConnection() as HttpURLConnection
            reactConn.requestMethod = "POST"
            reactConn.doOutput = true
            reactConn.outputStream.use { it.write("""{"emoji":"🔥","label":"Hype","sender":"BossingAlex"}""".toByteArray()) }
            assertEquals(200, reactConn.responseCode)
            val json = reactConn.inputStream.bufferedReader().use { it.readText() }
            assertTrue(json.contains("\"success\":true"))

            assertEquals("🔥", receivedEmoji)
            assertEquals("Hype", receivedLabel)
            assertEquals("BossingAlex", receivedSender)

            // 3. POST /api/control with action: "reaction" also triggers onReaction callback
            val controlUrl = URL("http://127.0.0.1:$port/api/control")
            val controlConn = controlUrl.openConnection() as HttpURLConnection
            controlConn.requestMethod = "POST"
            controlConn.doOutput = true
            controlConn.outputStream.use { it.write("""{"action":"reaction","emoji":"👏","label":"Clap","singerName":"Maria"}""".toByteArray()) }
            assertEquals(200, controlConn.responseCode)

            assertEquals("👏", receivedEmoji)
            assertEquals("Clap", receivedLabel)
            assertEquals("Maria", receivedSender)
        } finally {
            customServer.stop()
        }
    }

    @Test
    fun testSendGreetingApi_successAndValidation() {
        var receivedGreetingMsg = ""
        var receivedGreetingSender: String? = null

        val customServer = KaraokeHttpServer(
            port = 0,
            context = null,
            getStatus = { server!!.let { KaraokeHttpServer.ServerStatus(false, "", "", 0, 0, 0, emptyList()) } },
            searchSongs = { emptyList() },
            onReserveSong = { _, _, _ -> true },
            onControlAction = {},
            onSendGreeting = { msg, sender ->
                receivedGreetingMsg = msg
                receivedGreetingSender = sender
                true
            }
        )

        customServer.start()
        try {
            val port = customServer.activePort

            // 1. POST valid greeting
            val greetUrl = URL("http://127.0.0.1:$port/api/greeting")
            val greetConn = greetUrl.openConnection() as HttpURLConnection
            greetConn.requestMethod = "POST"
            greetConn.doOutput = true
            greetConn.outputStream.use {
                it.write("""{"message":"Happy Birthday Bossing! 🎉","senderName":"KuyaMark"}""".toByteArray())
            }
            assertEquals(200, greetConn.responseCode)
            val json = greetConn.inputStream.bufferedReader().use { it.readText() }
            assertTrue(json.contains("\"success\":true"))

            assertEquals("Happy Birthday Bossing! 🎉", receivedGreetingMsg)
            assertEquals("KuyaMark", receivedGreetingSender)

            // 2. POST empty greeting -> 400 Bad Request
            val emptyConn = greetUrl.openConnection() as HttpURLConnection
            emptyConn.requestMethod = "POST"
            emptyConn.doOutput = true
            emptyConn.outputStream.use {
                it.write("""{"message":"   ","senderName":"KuyaMark"}""".toByteArray())
            }
            assertEquals(400, emptyConn.responseCode)
        } finally {
            customServer.stop()
        }
    }

    @Test
    fun testCheckInApi_successAndValidation() {
        var receivedSingerName = ""
        var receivedAvatar = ""

        val customServer = KaraokeHttpServer(
            port = 0,
            context = null,
            getStatus = { server!!.let { KaraokeHttpServer.ServerStatus(false, "", "", 0, 0, 0, emptyList()) } },
            searchSongs = { emptyList() },
            onReserveSong = { _, _, _ -> true },
            onControlAction = {},
            onCheckIn = { singer, av ->
                receivedSingerName = singer
                receivedAvatar = av
                true
            }
        )

        customServer.start()
        try {
            val port = customServer.activePort

            // 1. POST valid check-in
            val checkInUrl = URL("http://127.0.0.1:$port/api/checkin")
            val conn = checkInUrl.openConnection() as HttpURLConnection
            conn.requestMethod = "POST"
            conn.doOutput = true
            conn.outputStream.use {
                it.write("""{"singerName":"Maria","avatar":"👑"}""".toByteArray())
            }
            assertEquals(200, conn.responseCode)
            val json = conn.inputStream.bufferedReader().use { it.readText() }
            assertTrue(json.contains("\"success\":true"))
            assertTrue(json.contains("👑 Maria"))

            assertEquals("Maria", receivedSingerName)
            assertEquals("👑", receivedAvatar)
            assertTrue(customServer.checkedInSingers.contains("👑 Maria"))

            // 2. POST empty singerName -> 400 Bad Request
            val emptyConn = checkInUrl.openConnection() as HttpURLConnection
            emptyConn.requestMethod = "POST"
            emptyConn.doOutput = true
            emptyConn.outputStream.use {
                it.write("""{"singerName":"   ","avatar":"🎤"}""".toByteArray())
            }
            assertEquals(400, emptyConn.responseCode)

            // 3. POST duplicate singerName (already taken by Maria) -> 409 Conflict
            val dupConn = checkInUrl.openConnection() as HttpURLConnection
            dupConn.requestMethod = "POST"
            dupConn.doOutput = true
            dupConn.outputStream.use {
                it.write("""{"singerName":"Maria","avatar":"⭐"}""".toByteArray())
            }
            assertEquals(409, dupConn.responseCode)
            val dupJson = dupConn.errorStream.bufferedReader().use { it.readText() }
            assertTrue(dupJson.contains("That name is already registered! Please choose a different name."))

            // 4. POST edit/rename with same name (Maria updating avatar to ⭐) -> 200 OK allowed
            val sameConn = checkInUrl.openConnection() as HttpURLConnection
            sameConn.requestMethod = "POST"
            sameConn.doOutput = true
            sameConn.outputStream.use {
                it.write("""{"singerName":"Maria","avatar":"⭐","oldName":"Maria"}""".toByteArray())
            }
            assertEquals(200, sameConn.responseCode)
            assertTrue(customServer.checkedInSingers.contains("⭐ Maria"))

            // 5. POST edit/rename to a brand new unique name -> 200 OK allowed
            val renameConn = checkInUrl.openConnection() as HttpURLConnection
            renameConn.requestMethod = "POST"
            renameConn.doOutput = true
            renameConn.outputStream.use {
                it.write("""{"singerName":"Ganda ko","avatar":"👑","oldName":"Maria"}""".toByteArray())
            }
            assertEquals(200, renameConn.responseCode)
            assertTrue(customServer.checkedInSingers.contains("👑 Ganda ko"))
            assertFalse(customServer.checkedInSingers.any { it.contains("Maria") })

            // 6. Rename from "Ganda ko" to "pogi ako" -> strictly only 1 active contestant remaining
            val renamePogi = checkInUrl.openConnection() as HttpURLConnection
            renamePogi.requestMethod = "POST"
            renamePogi.doOutput = true
            renamePogi.outputStream.use {
                it.write("""{"singerName":"pogi ako","avatar":"🎤","oldName":"Ganda ko"}""".toByteArray())
            }
            assertEquals(200, renamePogi.responseCode)
            assertEquals(1, customServer.checkedInSingers.size)
            assertTrue(customServer.checkedInSingers.contains("🎤 pogi ako"))
            assertFalse(customServer.checkedInSingers.any { it.contains("Ganda", ignoreCase = true) })

            // 7. Test remove_singer action
            val removeConn = URL("http://127.0.0.1:$port/api/control").openConnection() as HttpURLConnection
            removeConn.requestMethod = "POST"
            removeConn.doOutput = true
            removeConn.outputStream.use {
                it.write("""{"action":"remove_singer:🎤 pogi ako"}""".toByteArray())
            }
            assertEquals(200, removeConn.responseCode)
            assertEquals(0, customServer.checkedInSingers.size)
        } finally {
            customServer.stop()
        }
    }

    @Test
    fun testVocalAndMicFxStatusAndControlApi() {
        val actionsReceived = mutableListOf<String>()
        val micStatus = KaraokeHttpServer.ServerStatus(
            isPlaying = true,
            currentSongTitle = "Luha",
            currentArtist = "Aegis",
            currentKey = 0,
            currentTempo = 0,
            queueCount = 1,
            queuedSongTitles = listOf("Luha"),
            isMicEnabled = true,
            micVolume = 1.25f,
            echoLevel = 0.55f,
            vocalPreset = "concert",
            isNoiseGateEnabled = true,
            isTonePresenceEnabled = true
        )

        val customServer = KaraokeHttpServer(
            port = 0,
            context = null,
            getStatus = { micStatus },
            searchSongs = { emptyList() },
            onReserveSong = { _, _, _ -> true },
            onControlAction = { action -> actionsReceived.add(action) }
        )

        customServer.start()
        try {
            val port = customServer.activePort

            // 1. Verify GET /api/status contains mic and vocal FX fields
            val statusUrl = URL("http://127.0.0.1:$port/api/status")
            val conn = statusUrl.openConnection() as HttpURLConnection
            assertEquals(200, conn.responseCode)
            val json = conn.inputStream.bufferedReader().use { it.readText() }

            assertTrue("Status JSON should include isMicEnabled", json.contains("\"isMicEnabled\":true"))
            assertTrue("Status JSON should include micVolume", json.contains("\"micVolume\":1.25"))
            assertTrue("Status JSON should include echoLevel", json.contains("\"echoLevel\":0.55"))
            assertTrue("Status JSON should include vocalPreset", json.contains("\"vocalPreset\":\"concert\""))
            assertTrue("Status JSON should include isNoiseGateEnabled", json.contains("\"isNoiseGateEnabled\":true"))
            assertTrue("Status JSON should include isTonePresenceEnabled", json.contains("\"isTonePresenceEnabled\":true"))

            // 2. Test POST /api/control actions for Mic & Vocal FX
            val controlUrl = URL("http://127.0.0.1:$port/api/control")

            // mic_toggle
            val connMicToggle = controlUrl.openConnection() as HttpURLConnection
            connMicToggle.requestMethod = "POST"
            connMicToggle.doOutput = true
            connMicToggle.outputStream.use { it.write("""{"action":"mic_toggle"}""".toByteArray()) }
            assertEquals(200, connMicToggle.responseCode)
            assertTrue(actionsReceived.contains("mic_toggle"))

            // mic_volume
            val connMicVol = controlUrl.openConnection() as HttpURLConnection
            connMicVol.requestMethod = "POST"
            connMicVol.doOutput = true
            connMicVol.outputStream.use { it.write("""{"action":"mic_volume","volume":1.35}""".toByteArray()) }
            assertEquals(200, connMicVol.responseCode)
            assertTrue(actionsReceived.contains("mic_volume:1.35"))

            // vocal_preset
            val connPreset = controlUrl.openConnection() as HttpURLConnection
            connPreset.requestMethod = "POST"
            connPreset.doOutput = true
            connPreset.outputStream.use { it.write("""{"action":"vocal_preset","preset":"studio"}""".toByteArray()) }
            assertEquals(200, connPreset.responseCode)
            assertTrue(actionsReceived.contains("vocal_preset:studio"))

            // noise_gate_toggle
            val connGate = controlUrl.openConnection() as HttpURLConnection
            connGate.requestMethod = "POST"
            connGate.doOutput = true
            connGate.outputStream.use { it.write("""{"action":"noise_gate_toggle"}""".toByteArray()) }
            assertEquals(200, connGate.responseCode)
            assertTrue(actionsReceived.contains("noise_gate_toggle"))

            // bgv_dimmer
            val connDimmer = controlUrl.openConnection() as HttpURLConnection
            connDimmer.requestMethod = "POST"
            connDimmer.doOutput = true
            connDimmer.outputStream.use { it.write("""{"action":"bgv_dimmer","dimmer":0.65}""".toByteArray()) }
            assertEquals(200, connDimmer.responseCode)
            assertTrue(actionsReceived.contains("bgv_dimmer:0.65"))
        } finally {
            customServer.stop()
        }
    }

    @Test
    fun testSoundboardEndpoint() {
        val soundboardCalls = mutableListOf<Pair<String, String?>>()
        val customServer = KaraokeHttpServer(
            port = 0,
            getStatus = {
                KaraokeHttpServer.ServerStatus(
                    isPlaying = false,
                    currentSongTitle = "",
                    currentArtist = "",
                    currentKey = 0,
                    currentTempo = 0,
                    queueCount = 0,
                    queuedSongTitles = emptyList()
                )
            },
            searchSongs = { emptyList() },
            onReserveSong = { _, _ -> true },
            onControlAction = {},
            onSoundboard = { soundId, sender ->
                soundboardCalls.add(soundId to sender)
                true
            },
            getSoundboardList = {
                listOf("2beses", "buseng", "buzzer", "fahhh", "horn", "iyot", "kupal", "laugh")
            }
        )

        try {
            customServer.start()
            val port = customServer.activePort

            // 1. Test GET /api/soundboard/list
            val listUrl = URL("http://127.0.0.1:$port/api/soundboard/list")
            val connList = listUrl.openConnection() as HttpURLConnection
            connList.requestMethod = "GET"
            assertEquals(200, connList.responseCode)
            val listJson = connList.inputStream.bufferedReader().readText()
            assertTrue(listJson.contains("\"2beses\""))
            assertTrue(listJson.contains("\"buseng\""))
            assertTrue(listJson.contains("\"horn\""))
            assertTrue(listJson.contains("\"laugh\""))

            // 2. Post custom sound (e.g. 2beses)
            val soundboardUrl = URL("http://127.0.0.1:$port/api/soundboard")
            val conn2beses = soundboardUrl.openConnection() as HttpURLConnection
            conn2beses.requestMethod = "POST"
            conn2beses.doOutput = true
            conn2beses.outputStream.use { it.write("""{"sound":"2beses","sender":"DJ Tito"}""".toByteArray()) }
            assertEquals(200, conn2beses.responseCode)
            val res2beses = conn2beses.inputStream.bufferedReader().readText()
            assertTrue(res2beses.contains("\"success\":true"))

            // 3. Post buseng
            val connBuseng = soundboardUrl.openConnection() as HttpURLConnection
            connBuseng.requestMethod = "POST"
            connBuseng.doOutput = true
            connBuseng.outputStream.use { it.write("""{"sound":"buseng","sender":"Tita Baby"}""".toByteArray()) }
            assertEquals(200, connBuseng.responseCode)

            assertEquals(2, soundboardCalls.size)
            assertEquals("2beses" to "DJ Tito", soundboardCalls[0])
            assertEquals("buseng" to "Tita Baby", soundboardCalls[1])
        } finally {
            customServer.stop()
        }
    }

    @Test
    fun testWebRemoteHtml_zeroSyntaxErrorsAndLockingRules() {
        val conn = URL("http://127.0.0.1:${server!!.activePort}/").openConnection() as HttpURLConnection
        assertEquals(200, conn.responseCode)
        val html = conn.inputStream.bufferedReader().use { it.readText() }

        // Verify zero JavaScript syntax artifacts or stray braces
        assertFalse("HTML must not contain stray double-close brace artifacts", html.contains("}\n        }\n      }, 100);"))
        assertFalse("HTML must not have nested unclosed header divs", html.contains("</div>\n    <div style=\"display:flex; flex-wrap:wrap; justify-content:center; gap:6px; margin-top:6px;\">\n      <a href=\"#\" onclick=\"openSearchModal(); return false;\" class=\"link-songbook requires-singer-profile\">"))

        // Verify songbook link is freely accessible without requires-singer-profile
        assertTrue(html.contains("onclick=\"openSearchModal(); return false;\" class=\"link-songbook\">📖 VIEW SONGBOOK</a>"))

        // Verify lock banner and locked CSS rules are present
        assertTrue(html.contains("id=\"keypadLockBanner\""))
        assertTrue(html.contains(".requires-singer-profile.locked"))
        assertTrue(html.contains("pointer-events: none !important"))

        // Verify activeCategory and searchClientCache are declared before usage
        val idxCache = html.indexOf("const searchClientCache = new Map()")
        val idxOpenModal = html.indexOf("function openSearchModal()")
        assertTrue(idxCache != -1 && idxOpenModal != -1 && idxCache < idxOpenModal)
    }

    @Test
    fun testGuestPresence_reportsConnectedAndRegisteredGuests() {
        // Record an unregistered connected device
        server!!.recordGuestSession("192.168.1.100", null)
        // Record a registered connected device
        server!!.recordGuestSession("192.168.1.101", "🎤 Kuya Jobert")

        val statusConn = URL("http://127.0.0.1:${server!!.activePort}/api/status").openConnection() as HttpURLConnection
        assertEquals(200, statusConn.responseCode)
        val json = statusConn.inputStream.bufferedReader().use { it.readText() }

        assertTrue(json.contains("\"guestPresence\":["))
        assertTrue(json.contains("Guest 📱"))
        assertTrue(json.contains("🎤 Kuya Jobert"))
        assertTrue(json.contains("\"isRegistered\":true"))
        assertTrue(json.contains("\"isRegistered\":false"))
    }

    @Test
    fun testLyricsEndpoint_returnsSynchronizedLyricsAndStatus() {
        val testLyrics = listOf(
            com.example.midikaraokeplayer.model.LyricLine(
                timestampMs = 12000L,
                text = "Nais kong malaman mo",
                durationMs = 3500L
            ),
            com.example.midikaraokeplayer.model.LyricLine(
                timestampMs = 16000L,
                text = "Na ikaw lang ang pangarap ko",
                durationMs = 4200L
            )
        )

        val customServer = KaraokeHttpServer(
            port = 0,
            getStatus = {
                KaraokeHttpServer.ServerStatus(
                    isPlaying = true,
                    currentSongTitle = "Bakit Pa Ba",
                    currentArtist = "Jay R",
                    currentKey = 0,
                    currentTempo = 0,
                    queueCount = 0,
                    queuedSongTitles = emptyList(),
                    isSongActive = true,
                    currentPositionMs = 16500L,
                    activeLyricIndex = 1,
                    totalDurationMs = 240000L
                )
            },
            searchSongs = { emptyList() },
            onReserveSong = { _, _, _ -> true },
            onControlAction = {},
            getCurrentLyrics = { testLyrics }
        )

        try {
            customServer.start()
            val lyricsUrl = URL("http://127.0.0.1:${customServer.activePort}/api/lyrics")
            val lyricsConn = lyricsUrl.openConnection() as HttpURLConnection
            assertEquals(200, lyricsConn.responseCode)
            assertEquals("application/json; charset=utf-8", lyricsConn.contentType)
            val json = lyricsConn.inputStream.bufferedReader().use { it.readText() }

            assertTrue(json.contains("\"hasLyrics\":true"))
            assertTrue(json.contains("\"title\":\"Bakit Pa Ba\""))
            assertTrue(json.contains("\"artist\":\"Jay R\""))
            assertTrue(json.contains("\"currentPositionMs\":16500"))
            assertTrue(json.contains("\"activeLyricIndex\":1"))
            assertTrue(json.contains("\"totalDurationMs\":240000"))
            assertTrue(json.contains("\"highlightColorHex\":"))
            assertTrue(json.contains("\"outlineThickness\":"))
            assertTrue(json.contains("\"fontDisplayName\":"))
            assertTrue(json.contains("\"serverTimeMs\":"))
            assertTrue(json.contains("Nais kong malaman mo"))
            assertTrue(json.contains("Na ikaw lang ang pangarap ko"))

            // Verify Web Remote HTML includes live teleprompter elements & broadcast styling
            val htmlUrl = URL("http://127.0.0.1:${customServer.activePort}/")
            val htmlConn = htmlUrl.openConnection() as HttpURLConnection
            assertEquals(200, htmlConn.responseCode)
            val html = htmlConn.inputStream.bufferedReader().use { it.readText() }

            assertTrue(html.contains("id=\"lyricsModal\""))
            assertTrue(html.contains("id=\"btnLiveLyricsBanner\""))
            assertTrue(html.contains("id=\"teleprompterContainer\""))
            assertTrue(html.contains("id=\"teleprompterTwoLineStage\""))
            assertTrue(html.contains("videoke-lyric-box"))
            assertTrue(html.contains("videoke-sweep-layer"))
            assertTrue(html.contains("toggleTeleprompterLayout"))
            assertTrue(html.contains("renderKaraokeFrame"))
            assertTrue(html.contains("openLyricsModal()"))
            assertTrue(html.contains("closeLyricsModal()"))
            assertTrue(html.contains("syncTeleprompterActiveIndex"))
        } finally {
            customServer.stop()
        }
    }

    @Test
    fun testAppBackgroundStatusAndDeckLock() {
        var isForeground = false
        val customServer = KaraokeHttpServer(
            port = 0,
            getStatus = {
                KaraokeHttpServer.ServerStatus(
                    isPlaying = false,
                    currentSongTitle = "Test Song",
                    currentArtist = "Test Artist",
                    currentKey = 0,
                    currentTempo = 0,
                    queueCount = 0,
                    queuedSongTitles = emptyList(),
                    isAppForeground = isForeground
                )
            },
            searchSongs = { emptyList() },
            onReserveSong = { _, _ -> true },
            onControlAction = {}
        )
        try {
            customServer.start()
            val port = customServer.activePort

            // 1. When isAppForeground is false -> status JSON outputs isAppForeground: false
            val urlStatus = URL("http://127.0.0.1:$port/api/status")
            val conn1 = urlStatus.openConnection() as HttpURLConnection
            assertEquals(200, conn1.responseCode)
            val json1 = conn1.inputStream.bufferedReader().use { it.readText() }
            assertTrue("Status should reflect background state", json1.contains("\"isAppForeground\":false"))

            // 2. When isAppForeground switches to true -> status JSON outputs isAppForeground: true
            isForeground = true
            val conn2 = urlStatus.openConnection() as HttpURLConnection
            assertEquals(200, conn2.responseCode)
            val json2 = conn2.inputStream.bufferedReader().use { it.readText() }
            assertTrue("Status should reflect foreground state", json2.contains("\"isAppForeground\":true"))
        } finally {
            customServer.stop()
        }
    }

    @Test
    fun testValidateJavaScriptSyntax() {
        val s = server ?: return
        val url = URL("http://127.0.0.1:${s.activePort}/")
        val conn = url.openConnection() as HttpURLConnection
        assertEquals(200, conn.responseCode)
        val html = conn.inputStream.bufferedReader().use { it.readText() }

        val scriptStart = html.indexOf("<script>")
        val scriptEnd = html.indexOf("</script>")
        assertTrue("Script tag must exist", scriptStart != -1 && scriptEnd != -1)
        val js = html.substring(scriptStart + 8, scriptEnd)

        // Check bracket balances excluding string literals and comments
        var braceCount = 0
        var parenCount = 0
        var bracketCount = 0
        var inSingleQuote = false
        var inDoubleQuote = false
        var inBacktick = false
        var inLineComment = false
        var inBlockComment = false
        var inRegex = false
        var inRegexCharClass = false
        var escape = false
        var skipNext = false
        var lastPuncChar = ';'

        for (i in js.indices) {
            if (skipNext) {
                skipNext = false
                continue
            }
            val c = js[i]
            if (escape) {
                escape = false
                continue
            }
            if (c == '\\' && (inSingleQuote || inDoubleQuote || inBacktick || inRegex)) {
                escape = true
                continue
            }
            if (inLineComment) {
                if (c == '\n') inLineComment = false
                continue
            }
            if (inBlockComment) {
                if (c == '*' && i + 1 < js.length && js[i + 1] == '/') {
                    inBlockComment = false
                    skipNext = true
                }
                continue
            }
            if (inSingleQuote) {
                if (c == '\'') inSingleQuote = false
                continue
            }
            if (inDoubleQuote) {
                if (c == '"') inDoubleQuote = false
                continue
            }
            if (inBacktick) {
                if (c == '`') inBacktick = false
                continue
            }
            if (inRegex) {
                if (c == '[' && !inRegexCharClass) inRegexCharClass = true
                else if (c == ']' && inRegexCharClass) inRegexCharClass = false
                else if (c == '/' && !inRegexCharClass) inRegex = false
                continue
            }

            if (c == '/' && i + 1 < js.length && js[i + 1] == '/') {
                inLineComment = true
                skipNext = true
                continue
            }
            if (c == '/' && i + 1 < js.length && js[i + 1] == '*') {
                inBlockComment = true
                skipNext = true
                continue
            }
            if (c == '/' && lastPuncChar in "=,(:[!&|?;{}+-~^%*") {
                inRegex = true
                continue
            }

            if (!c.isWhitespace()) {
                lastPuncChar = c
            }

            when (c) {
                '\'' -> inSingleQuote = true
                '"' -> inDoubleQuote = true
                '`' -> inBacktick = true
                '{' -> braceCount++
                '}' -> braceCount--
                '(' -> parenCount++
                ')' -> parenCount--
                '[' -> bracketCount++
                ']' -> bracketCount--
            }
            if (braceCount < 0) org.junit.Assert.fail("Unmatched closing brace '}' around: " + js.substring(Math.max(0, i - 40), Math.min(js.length, i + 40)))
            if (parenCount < 0) org.junit.Assert.fail("Unmatched closing paren ')' around: " + js.substring(Math.max(0, i - 40), Math.min(js.length, i + 40)))
            if (bracketCount < 0) org.junit.Assert.fail("Unmatched closing bracket ']' around: " + js.substring(Math.max(0, i - 40), Math.min(js.length, i + 40)))
        }

        assertEquals("Braces should be balanced", 0, braceCount)
        assertEquals("Parentheses should be balanced", 0, parenCount)
        assertEquals("Brackets should be balanced", 0, bracketCount)
        assertFalse("Single quote unclosed", inSingleQuote)
        assertFalse("Double quote unclosed", inDoubleQuote)
        assertFalse("Backtick unclosed", inBacktick)
        assertFalse("Regex unclosed", inRegex)
    }

    @Test
    fun testNoDuplicateTopLevelDeclarations() {
        val s = server ?: return
        val url = URL("http://127.0.0.1:${s.activePort}/")
        val conn = url.openConnection() as HttpURLConnection
        assertEquals(200, conn.responseCode)
        val html = conn.inputStream.bufferedReader().use { it.readText() }

        val scriptStart = html.indexOf("<script>")
        val scriptEnd = html.indexOf("</script>")
        assertTrue("Script tag must exist", scriptStart != -1 && scriptEnd != -1)
        val js = html.substring(scriptStart + 8, scriptEnd)

        // Find all top-level let and const declarations (4 spaces indentation in our template)
        val topLevelDeclRegex = Regex("""(?m)^\s{4}(?:let|const)\s+([a-zA-Z0-9_]+)\s*=""")
        val declared = mutableSetOf<String>()
        val duplicates = mutableListOf<String>()
        for (match in topLevelDeclRegex.findAll(js)) {
            val name = match.groupValues[1]
            if (!declared.add(name)) {
                duplicates.add(name)
            }
        }
        assertTrue("Found duplicate top-level JS declarations: $duplicates", duplicates.isEmpty())
    }

    @Test
    fun testHtmlDivTagsBalanced() {
        val s = server ?: return
        val url = URL("http://127.0.0.1:${s.activePort}/")
        val conn = url.openConnection() as HttpURLConnection
        assertEquals(200, conn.responseCode)
        val html = conn.inputStream.bufferedReader().use { it.readText() }

        // Isolate HTML markup before <script>
        val scriptStart = html.indexOf("<script>")
        val markup = if (scriptStart != -1) html.substring(0, scriptStart) else html

        val openDivCount = Regex("""<div[\s>]""").findAll(markup).count()
        val closeDivCount = Regex("""</div>""").findAll(markup).count()

        assertEquals("HTML <div> tags must be strictly balanced (open: $openDivCount, close: $closeDivCount)", openDivCount, closeDivCount)
    }

    @Test
    fun testHtmlBodyNoOverflowRestrictions() {
        val s = server ?: return
        val url = URL("http://127.0.0.1:${s.activePort}/")
        val conn = url.openConnection() as HttpURLConnection
        assertEquals(200, conn.responseCode)
        val html = conn.inputStream.bufferedReader().use { it.readText() }

        val styleStart = html.indexOf("<style>")
        val styleEnd = html.indexOf("</style>")
        assertTrue("<style> tag must exist", styleStart != -1 && styleEnd != -1)
        val css = html.substring(styleStart, styleEnd)

        // Ensure html and body rules do not contain overflow-x: clip or overflow-x: hidden
        val htmlRuleMatch = Regex("""html\s*\{([^}]+)\}""").find(css)?.groupValues?.get(1) ?: ""
        val bodyRuleMatch = Regex("""body\s*\{([^}]+)\}""").find(css)?.groupValues?.get(1) ?: ""

        assertFalse("html CSS must not contain overflow-x: clip or hidden", htmlRuleMatch.contains("overflow"))
        assertFalse("body CSS must not contain overflow-x: clip or hidden", bodyRuleMatch.contains("overflow"))
    }

    @Test
    fun testRejectsOversizedHeadersWith431() {
        val s = server ?: return
        Socket("127.0.0.1", s.activePort).use { socket ->
            socket.soTimeout = 3000
            val bigHeader = "X-Pad: " + "A".repeat(70_000) + "\r\n"
            val req = "GET /api/status HTTP/1.1\r\nHost: localhost\r\n$bigHeader\r\n"
            socket.getOutputStream().write(req.toByteArray(StandardCharsets.US_ASCII))
            socket.getOutputStream().flush()

            val statusLine = socket.getInputStream().bufferedReader().readLine() ?: ""
            assertTrue("Expected 431 status, got: $statusLine", statusLine.startsWith("HTTP/1.1 431"))
        }
    }

    @Test
    fun testRejectsOversizedAndNegativeContentLength() {
        val s = server ?: return
        Socket("127.0.0.1", s.activePort).use { socket ->
            socket.soTimeout = 3000
            val req = "POST /api/reserve HTTP/1.1\r\nHost: localhost\r\nContent-Length: 2000000\r\n\r\n"
            socket.getOutputStream().write(req.toByteArray(StandardCharsets.US_ASCII))
            socket.getOutputStream().flush()

            val statusLine = socket.getInputStream().bufferedReader().readLine() ?: ""
            assertTrue("Expected 413 status, got: $statusLine", statusLine.startsWith("HTTP/1.1 413"))
        }

        Socket("127.0.0.1", s.activePort).use { socket ->
            socket.soTimeout = 3000
            val req = "POST /api/reserve HTTP/1.1\r\nHost: localhost\r\nContent-Length: -5\r\n\r\n"
            socket.getOutputStream().write(req.toByteArray(StandardCharsets.US_ASCII))
            socket.getOutputStream().flush()

            val statusLine = socket.getInputStream().bufferedReader().readLine() ?: ""
            assertTrue("Expected 400 status, got: $statusLine", statusLine.startsWith("HTTP/1.1 400"))
        }
    }

    @Test
    fun testJsonResponsesEscapeQuotesAndBackslashes() {
        val customServer = KaraokeHttpServer(
            port = 0,
            getStatus = {
                KaraokeHttpServer.ServerStatus(
                    isPlaying = false,
                    currentSongTitle = "Test",
                    currentKey = 0,
                    currentTempo = 0,
                    queueCount = 0,
                    queuedSongTitles = emptyList()
                )
            },
            searchSongs = { emptyList() },
            onReserveSong = { _, _ -> true },
            onControlAction = { },
            getSoundboardList = { listOf("""air"horn\1""") }
        )
        customServer.start()
        try {
            val sbUrl = URL("http://127.0.0.1:${customServer.activePort}/api/soundboard/list")
            val sbConn = sbUrl.openConnection() as HttpURLConnection
            assertEquals(200, sbConn.responseCode)
            val sbJson = sbConn.inputStream.bufferedReader().use { it.readText() }
            assertTrue("Soundboard list JSON must escape quotes/backslashes: $sbJson", sbJson.contains("""air\"horn\\1"""))
            org.json.JSONObject(sbJson) // Must parse as valid JSON

            val checkInUrl = URL("http://127.0.0.1:${customServer.activePort}/api/checkin")
            val checkInConn = (checkInUrl.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
            }
            OutputStreamWriter(checkInConn.outputStream, StandardCharsets.UTF_8).use {
                it.write("""{"singerName":"Boss\\Singer","avatar":"🎤"}""")
            }
            assertEquals(200, checkInConn.responseCode)
            val checkInJson = checkInConn.inputStream.bufferedReader().use { it.readText() }
            assertTrue("Check-in response must escape backslash: $checkInJson", checkInJson.contains("""Boss\\Singer"""))
            val parsedCheckIn = org.json.JSONObject(checkInJson) // Must parse as valid JSON
            assertTrue(parsedCheckIn.getBoolean("success"))
            assertTrue(parsedCheckIn.getString("message").contains("""Boss\Singer"""))
        } finally {
            customServer.stop()
        }
    }

    @Test
    fun testResetLeaderboardRequiresAdminWhenPasswordConfigured() {
        var resetCalled = false
        val customServer = KaraokeHttpServer(
            port = 0,
            getStatus = {
                KaraokeHttpServer.ServerStatus(
                    isPlaying = false,
                    currentSongTitle = "",
                    currentKey = 0,
                    currentTempo = 0,
                    queueCount = 0,
                    queuedSongTitles = emptyList()
                )
            },
            searchSongs = { emptyList() },
            onReserveSong = { _, _, _ -> true },
            onControlAction = {},
            getAdminPassword = { "BosSingAdmin" },
            onResetLeaderboard = { resetCalled = true }
        )
        customServer.start()
        try {
            val resetUrl = URL("http://127.0.0.1:${customServer.activePort}/api/leaderboard/reset")

            // 1. Missing adminKey -> 403 Forbidden
            val noKeyConn = (resetUrl.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
            }
            assertEquals(403, noKeyConn.responseCode)
            assertFalse(resetCalled)

            // 2. Wrong adminKey -> 403 Forbidden
            val badKeyConn = (resetUrl.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
            }
            OutputStreamWriter(badKeyConn.outputStream, StandardCharsets.UTF_8).use {
                it.write("""{"adminKey":"WrongPass"}""")
            }
            assertEquals(403, badKeyConn.responseCode)
            assertFalse(resetCalled)

            // 3. Valid adminKey -> 200 OK
            val okConn = (resetUrl.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
            }
            OutputStreamWriter(okConn.outputStream, StandardCharsets.UTF_8).use {
                it.write("""{"adminKey":"BosSingAdmin"}""")
            }
            assertEquals(200, okConn.responseCode)
            assertTrue(resetCalled)
        } finally {
            customServer.stop()
        }
    }

    @Test
    fun testRemoveQueueBlankSingerDeniedWhenAdminPasswordConfigured() {
        var controlCalled = false
        val customServer = KaraokeHttpServer(
            port = 0,
            getStatus = {
                KaraokeHttpServer.ServerStatus(
                    isPlaying = false,
                    currentSongTitle = "",
                    currentKey = 0,
                    currentTempo = 0,
                    queueCount = 1,
                    queuedSongTitles = listOf("My Way"),
                    queuedSongs = listOf(
                        KaraokeHttpServer.QueuedSongInfo(
                            index = 0,
                            title = "My Way",
                            artist = "Frank Sinatra",
                            songNumber = 1001,
                            singerName = "Owner Singer"
                        )
                    )
                )
            },
            searchSongs = { emptyList() },
            onReserveSong = { _, _, _ -> true },
            onControlAction = { controlCalled = true },
            getAdminPassword = { "BosSingAdmin" }
        )
        customServer.start()
        try {
            val controlUrl = URL("http://127.0.0.1:${customServer.activePort}/api/control")
            val conn = (controlUrl.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
            }
            OutputStreamWriter(conn.outputStream, StandardCharsets.UTF_8).use {
                it.write("""{"action":"remove_queue","index":0}""")
            }
            assertEquals(403, conn.responseCode)
            assertFalse(controlCalled)
        } finally {
            customServer.stop()
        }
    }

    @Test
    fun testCrossOriginPostBlockedWith403() {
        val s = server ?: return
        Socket("127.0.0.1", s.activePort).use { socket ->
            socket.soTimeout = 3000
            val body = """{"action":"play"}"""
            val req = "POST /api/control HTTP/1.1\r\n" +
                "Host: 127.0.0.1:${s.activePort}\r\n" +
                "Origin: https://evil.example.com\r\n" +
                "Content-Length: ${body.length}\r\n\r\n$body"
            socket.getOutputStream().write(req.toByteArray(StandardCharsets.UTF_8))
            socket.getOutputStream().flush()

            val statusLine = socket.getInputStream().bufferedReader().readLine() ?: ""
            assertTrue("Cross-origin POST should be rejected with 403, got: $statusLine", statusLine.startsWith("HTTP/1.1 403"))
        }

        Socket("127.0.0.1", s.activePort).use { socket ->
            socket.soTimeout = 3000
            val body = """{"action":"play"}"""
            val req = "POST /api/control HTTP/1.1\r\n" +
                "Host: 127.0.0.1:${s.activePort}\r\n" +
                "Origin: http://127.0.0.1:${s.activePort}\r\n" +
                "Content-Length: ${body.length}\r\n\r\n$body"
            socket.getOutputStream().write(req.toByteArray(StandardCharsets.UTF_8))
            socket.getOutputStream().flush()

            val statusLine = socket.getInputStream().bufferedReader().readLine() ?: ""
            assertTrue("Same-origin POST should succeed with 200, got: $statusLine", statusLine.startsWith("HTTP/1.1 200"))
        }

        Socket("127.0.0.1", s.activePort).use { socket ->
            socket.soTimeout = 3000
            val body = """{"action":"play"}"""
            val req = "POST /api/control HTTP/1.1\r\n" +
                "Host: 127.0.0.1:${s.activePort}\r\n" +
                "Origin: null\r\n" +
                "Content-Length: ${body.length}\r\n\r\n$body"
            socket.getOutputStream().write(req.toByteArray(StandardCharsets.UTF_8))
            socket.getOutputStream().flush()

            val statusLine = socket.getInputStream().bufferedReader().readLine() ?: ""
            assertTrue("Opaque null Origin POST should be rejected with 403, got: $statusLine", statusLine.startsWith("HTTP/1.1 403"))
        }
    }

    @Test
    fun testAdminVerifyRateLimit429AndMixerAuthAndEscapedJson() {
        val actionsReceived = mutableListOf<String>()
        var lastGreetingMsg = ""
        var lastGreetingSender: String? = null

        val customServer = KaraokeHttpServer(
            port = 0,
            context = null,
            getStatus = {
                KaraokeHttpServer.ServerStatus(false, "", "", 0, 0, 0, emptyList())
            },
            searchSongs = { emptyList() },
            onReserveSong = { _, _, _ -> true },
            onControlAction = { actionsReceived.add(it) },
            getAdminPassword = { "BosSingSecret" },
            onSendGreeting = { msg, sender ->
                lastGreetingMsg = msg
                lastGreetingSender = sender
                true
            },
            getSoundBytes = { name -> "sound:$name".toByteArray(StandardCharsets.UTF_8) }
        )
        customServer.start()
        try {
            val port = customServer.activePort

            // 1. Escaped quotes & backslashes in /api/greeting parsed via JSONObject
            val greetConn = (URL("http://127.0.0.1:$port/api/greeting").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
            }
            OutputStreamWriter(greetConn.outputStream, StandardCharsets.UTF_8).use {
                it.write("""{"message":"Happy \"B-Day\"\\Party!","senderName":"DJ \"Ace\""}""")
            }
            assertEquals(200, greetConn.responseCode)
            assertEquals("""Happy "B-Day"\Party!""", lastGreetingMsg)
            assertEquals("""DJ "Ace"""", lastGreetingSender)

            // 2. Host mixer actions require admin when password is configured
            val micConn = (URL("http://127.0.0.1:$port/api/control").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
            }
            OutputStreamWriter(micConn.outputStream, StandardCharsets.UTF_8).use {
                it.write("""{"action":"mic_toggle"}""")
            }
            assertEquals(403, micConn.responseCode)

            val micVolConn = (URL("http://127.0.0.1:$port/api/control").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
            }
            OutputStreamWriter(micVolConn.outputStream, StandardCharsets.UTF_8).use {
                it.write("""{"action":"mic_volume","volume":1.2}""")
            }
            assertEquals(403, micVolConn.responseCode)

            // 3. Removing someone else's singer is denied without admin, but self check-in removal is allowed
            val checkInConn = (URL("http://127.0.0.1:$port/api/checkin").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
            }
            OutputStreamWriter(checkInConn.outputStream, StandardCharsets.UTF_8).use {
                it.write("""{"singerName":"Alice","avatar":"🎤"}""")
            }
            assertEquals(200, checkInConn.responseCode)

            val removeOtherConn = (URL("http://127.0.0.1:$port/api/control").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
            }
            OutputStreamWriter(removeOtherConn.outputStream, StandardCharsets.UTF_8).use {
                it.write("""{"action":"remove_singer:Bob"}""")
            }
            assertEquals(403, removeOtherConn.responseCode)

            val removeSelfConn = (URL("http://127.0.0.1:$port/api/control").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
            }
            OutputStreamWriter(removeSelfConn.outputStream, StandardCharsets.UTF_8).use {
                it.write("""{"action":"remove_singer:Alice"}""")
            }
            assertEquals(200, removeSelfConn.responseCode)
            assertFalse(actionsReceived.contains("mic_toggle"))

            // 4. Sound path traversal blocked with 404
            val soundTraversalConn = URL("http://127.0.0.1:$port/api/sound/..%2Fsecret").openConnection() as HttpURLConnection
            assertEquals(404, soundTraversalConn.responseCode)

            // 5. 5 failed admin verify attempts trigger HTTP 429 Too Many Requests lockout
            val verifyUrl = URL("http://127.0.0.1:$port/api/admin/verify")
            repeat(5) {
                val c = (verifyUrl.openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json")
                }
                OutputStreamWriter(c.outputStream, StandardCharsets.UTF_8).use {
                    it.write("""{"password":"Wrong$it"}""")
                }
                assertEquals(200, c.responseCode)
            }

            val lockedConn = (verifyUrl.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
            }
            OutputStreamWriter(lockedConn.outputStream, StandardCharsets.UTF_8).use {
                it.write("""{"password":"BosSingSecret"}""")
            }
            assertEquals(429, lockedConn.responseCode)
        } finally {
            customServer.stop()
        }
    }
}





