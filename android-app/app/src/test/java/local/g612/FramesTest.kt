package local.g612

import local.g612.engine.*
import local.g612.protocol.*
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class FramesTest {
    private fun capture(suffix: String): String {
        val path = "/fixtures/g612_$suffix"
        return checkNotNull(javaClass.getResource(path)) { "Missing fixture: $path" }.readText()
    }

    private fun packets(name: String) = capture("$name.jsonl").trim().lines().map(::JSONObject)
    private fun JSONObject.bytes() = getString("raw").chunked(2).map { it.toInt(16).toByte() }.toByteArray()
    private fun JSONArray.values() = List(length()) { getInt(it) }
    private val notifications = packets("notify").filter { it.getString("event") == "notification" }.map { it.bytes() }
    private val expected = JSONObject(capture("notify.decoded.json")).getJSONArray("frames").run {
        List(length()) { index ->
            val item = getJSONObject(index)
            if (item.has("side")) Frame(Kind.valueOf(item.getString("side").uppercase()), item.getJSONArray("pressurePa").values())
            else Frame(Kind.SETTINGS, item.getJSONArray("setpointsPa").values() +
                listOf("startPa", "valleyPa", "peakPa", "delaySeconds").map(item::getInt))
        }
    }

    @Test fun matchesEveryRecordedFieldAcrossChunkBoundaries() {
        assertEquals(Kind.entries.toSet(), expected.map { it.kind }.toSet())
        val stream = notifications.fold(byteArrayOf(), ByteArray::plus)
        for (size in listOf(1, 2, 17, 20, 36, 37, 96, stream.size)) {
            val decoder = Frames()
            assertEquals(expected, stream.toList().chunked(size).flatMap { decoder.accept(it.toByteArray()) })
        }
    }

    @Test fun dropsCorruptFramesAndResynchronizes() {
        for (packet in notifications.take(3)) {
            for (index in listOf(2, packet.size - 4, packet.lastIndex)) {
                val broken = packet.copyOf().apply { this[index]++ }
                val decoder = Frames()
                assertTrue(decoder.accept(byteArrayOf(0, 1, 85) + broken).isEmpty())
                assertEquals(expected, notifications.flatMap(decoder::accept))
            }
        }
    }

    @Test fun writeCaptureRoundTrip() {
        val events = packets("write_test")
        val decoder = Frames()
        val frames = events.filter { it.getString("event") == "notification" }.flatMap { decoder.accept(it.bytes()) }
        val readbacks = frames.filter { it.kind == Kind.SETTINGS }.map { it.values }
        assertEquals(events.filter { it.getString("event") == "settings" }.map { it.getJSONArray("values").values() }, readbacks)
        assertEquals(listOf(1500, 1500, 2000, 1500), readbacks.map { it[3] })
        val writes = events.filter { it.getString("event") == "write" }
        assertArrayEquals(writes[0].bytes(), Step(3, 500).encode())
        assertArrayEquals(writes[1].bytes(), Step(3, -500).encode())
        assertEquals("RA0", Step(6, 500).encode().decodeToString())
        assertEquals("RS5", Step(11, -500).encode().decodeToString())
    }

    @Test fun realWriteTraceThroughEngineWithMvpThrottle() {
        val events = packets("write_test")
        val decoder = Frames()
        var time = events.first().getLong("timeMs")
        var shift = 0L
        val writes = mutableListOf<ByteArray>()
        val journal = object : Journal {
            override fun times() = emptyList<Long>()
            override fun saveTimes(times: List<Long>) = true
            override fun snapshot(): Snapshot? = null
            override fun saveSnapshot(snapshot: Snapshot) = true
        }
        val engine = ControlEngine(journal, { time }, { writes.add(it.encode()) })
        engine.connecting()
        for (event in events) {
            time = event.getLong("timeMs") + shift
            when (event.getString("event")) {
                "cccdResult" -> engine.subscribed()
                "notification" -> decoder.accept(event.bytes()).forEach { engine.receive(it) }
                "stableBaseline" -> assertEquals(Phase.Ready, engine.phase)
                "write" -> {
                    val wait = engine.budget.waitMs(time)
                    if (writes.isNotEmpty()) assertTrue(wait > 0)
                    shift += wait
                    time += wait
                    engine.nudge(3, if (writes.isEmpty()) 500 else -500)
                    assertArrayEquals(event.bytes(), writes.last())
                }
                "writeResult" -> engine.writeResult(event.getInt("status") == 0)
                "settings" -> assertEquals(event.getJSONArray("values").values(), engine.settings)
            }
        }
        assertEquals(2, writes.size)
        assertEquals(Phase.Ready, engine.phase)
        assertEquals(1500, engine.settings[3])
    }
}
