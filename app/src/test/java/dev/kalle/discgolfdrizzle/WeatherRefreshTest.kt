package dev.kalle.discgolfdrizzle

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class WeatherRefreshTest {
    private val links = (1..19).map { RadarLink(it * 300L, "frame-$it") }
    private fun crop(link: RadarLink) = RadarFrame(link.time, link.time + 80, "valid", 4, 8, link.url)

    @Test fun radarWarningUsesLatestObservationAcrossIdleFailureAndRecovery() {
        val frames = links.map(::crop)
        val latest = frames.last().time
        val healthy = SourceInfo("Available", latest + 80)
        val offline = SourceInfo("Cached", latest + 80, "offline")
        val resumed = latest + 24 * 3600
        assertEquals("Latest · 24h 0m ago", radarNotice(frames, healthy, resumed))
        assertEquals("Latest · 24h 0m ago", radarNotice(frames, offline, resumed))
        assertEquals("Update failed", radarNotice(frames, offline, latest + 120))
        assertEquals("Incomplete update", radarNotice(frames, healthy.copy(error = "gap"), latest + 120))
        assertNull(radarNotice(emptyList(), offline, resumed))
        assertNull(radarNotice(frames + crop(RadarLink(resumed, "new")), healthy, resumed))
        val playback = RadarPlayback()
        playback.select(frames.first().time)
        assertEquals(0, playback.index(frames))
        assertNull(radarNotice(frames, healthy, latest + 900))
        assertNotNull(radarNotice(frames, healthy, latest + 901))
    }

    @Test fun onlyRecentDeliberatePausesSurviveLeavingRadar() {
        val frames = links.map(::crop)
        val player = RadarPlayback()
        player.select(frames[1].time)
        player.leave(6000)
        player.enter(frames, 6070)
        assertEquals(1, player.index(frames))
        player.leave(6071)
        player.enter(frames, 6372)
        assertEquals(frames.lastIndex, player.index(frames))
        player.select(frames[1].time)
        player.leave(6400)
        player.enter(frames.drop(2), 6410)
        assertEquals(frames.lastIndex, player.index(frames))
        player.playing = true
        player.advance(frames)
        player.leave(6410)
        player.enter(frames, 6420)
        assertFalse(player.playing)
        assertEquals(frames.lastIndex, player.index(frames))
    }

    @Test fun playingFollowsRollingAndFullyReplacedWindowsAndStopsImmediately() {
        val playback = RadarPlayback()
        var frames = links.map(::crop)
        fun tick(): Long {
            playback.advance(frames)
            return frames[playback.index(frames)].time
        }
        playback.playing = true
        assertEquals(300L, tick())
        frames = frames.drop(1) + crop(RadarLink(6000, "20"))
        assertEquals(0, playback.index(frames))
        assertEquals((3..20).map { it * 300L }, List(18) { tick() })
        assertEquals(600L, tick())
        frames = frames.map { it.copy(time = it.time + 86400) }
        assertEquals(0, playback.index(frames))
        assertEquals(frames.drop(1).map { it.time }, List(18) { tick() })
        playback.playing = false
        assertEquals(frames.last().time, tick())
        playback.playing = true
        playback.select(frames[5].time)
        assertEquals(frames[5].time, tick())
        playback.select(null)
        assertEquals(frames.last().time, tick())
    }

    @Test fun coldStartThenUnchangedAndRollingWindow() = runBlocking {
        val loads = mutableListOf<RadarLink>()
        val updates = mutableListOf<List<RadarFrame<String>>>()
        var source = SourceInfo()
        suspend fun refresh(list: List<RadarLink>, previous: List<RadarFrame<String>>, now: Long, warning: String? = null) {
            loads.clear()
            updates.clear()
            refreshRadarFrames(list, previous, 4, 8, now, warning, { it == "valid" },
                { loads.add(it); crop(it) }, { frames, info -> updates.add(frames); source = info })
        }
        refresh(links, emptyList(), 5700)
        assertEquals(links.reversed(), loads)
        assertEquals((1..19).toList(), updates.map { it.size })
        assertEquals(listOf(crop(links.last())), updates.first())
        val first = updates.last()
        assertEquals(links.map(::crop), first)

        refresh(links, first, 5700)
        assertTrue(loads.isEmpty())
        assertEquals(first, updates.single())
        assertEquals(SourceInfo("Available", 5780), source)

        refresh(links.drop(4), first, 6700, "offline")
        assertTrue(loads.isEmpty())
        assertEquals(first.drop(4), updates.single())
        assertEquals(SourceInfo("Old observations", 5780, "offline"), source)

        val next = RadarLink(6900, "new")
        val rolling = links.drop(5) + next
        refresh(rolling, updates.single(), 7000)
        assertEquals(listOf(next), loads)
        assertEquals(rolling.map(::crop), updates.single())
        assertSame(first[5], updates.single().first())
        assertEquals(SourceInfo("Available", 6980), source)
    }

    @Test fun onlyExactValidCropsAreReused() = runBlocking {
        val requested = links.take(6)
        val previous = requested.map(::crop).toMutableList()
        previous[0] = previous[0].copy(url = "replaced")
        previous[1] = previous[1].copy(time = 1L)
        previous[2] = previous[2].copy(left = 1)
        previous[3] = previous[3].copy(top = 1)
        previous[4] = previous[4].copy(bitmap = "recycled")
        val loads = mutableListOf<RadarLink>()
        refreshRadarFrames(requested, previous, 4, 8, 2000, null, { it == "valid" },
            { loads.add(it); crop(it) }, { frames, _ -> assertSame(previous.last(), frames.last()) })
        assertEquals(requested.dropLast(1).reversed(), loads)
    }

    @Test fun partialFailureRetainsGapsThenRetriesAndReportsLatestUsableTime() = runBlocking {
        val requested = listOf(links[1], links.last())
        val old = crop(requested.first()).copy(fetched = 6000)
        var frames = listOf(old)
        var source = SourceInfo()
        val publish = { images: List<RadarFrame<String>>, info: SourceInfo -> frames = images; source = info }
        refreshRadarFrames(requested, frames, 4, 8, 6000, null, { true }, { error("PNG") }, publish)
        assertEquals(listOf(old), frames)
        assertEquals("Old observations", source.status)
        assertNotNull(source.error)
        refreshRadarFrames(requested, frames, 4, 8, 6000, null, { true }, { crop(it) }, publish)
        assertEquals(listOf(old, crop(links.last())), frames)
        assertEquals(SourceInfo("Available", 6000), source)
    }

    @Test fun allFailedAndCancelledLoadsNeverPublishAnEmptyReplacement() = runBlocking {
        for (error in listOf(IllegalArgumentException(), CancellationException())) {
            var calls = 0
            val result = runCatching {
                refreshRadarFrames<String>(links, emptyList(), 4, 8, 6000, null, { true },
                    { calls++; throw error }, { _, _ -> fail("Unexpected replacement") })
            }
            if (error is CancellationException) {
                assertSame(error, result.exceptionOrNull())
                assertEquals(1, calls)
            } else {
                assertTrue(result.exceptionOrNull() is IllegalStateException)
                assertEquals(19, calls)
            }
        }
    }

    @get:Rule val folder = TemporaryFolder()
    private val point = Point()
    private var now = 1_800_000_000L
    private var reads = 0
    private var writes = 0
    private fun history() = ForecastHistory(folder.root, { now },
        { reads++; it.readText() }, { file, bytes -> writes++; file.writeBytes(bytes) })
    private fun forecast(mm: Double) = Forecast(now, listOf(
        Hour(1_800_003_600L, mm, null, mm, 0.0, 5.0, 1.0, 2.0, 180.0)
    ), "hash-$mm").withCivilDusk(point)

    @Test fun exactHistorySkipsReadsAndWritesButPreservesNewFetchAndSolarMetadata() = runBlocking {
        val old = forecast(1.0)
        history().history(point, old)
        val store = history()
        assertEquals(old, store.history(point).first)
        reads = 0
        writes = 0
        repeat(5) {
            now += 60
            assertEquals(old, store.history(point).first)
            assertEquals(old to null, store.history(point, old.copy()))
        }
        assertEquals(0, reads)
        assertEquals(0, writes)
        val fresh = old.copy(fetched = now)
        assertEquals(fresh to null, store.history(point, fresh))
        val solar = fresh.copy(solarEvents = listOf(SolarEvent(now, true)) + fresh.solarEvents)
        store.history(point, solar)
        assertEquals(2, writes)
        assertEquals(solar to null, history().history(point))
    }

    @Test fun historyExpiresPrunesAndRecoversAfterFileDamageOrPointChange() = runBlocking {
        val store = history()
        val first = forecast(1.0)
        store.history(point, first)
        now += 3600
        val second = forecast(2.0)
        assertEquals(second to first, store.history(point, second))
        now = first.fetched + 7 * 86400
        assertEquals(second to null, store.history(point))
        store.history(point, second)
        val file = File(folder.root, "history-${point.key}.json")
        assertEquals(1, JSONArray(file.readText()).length())
        file.writeText("broken")
        assertEquals(null to null, store.history(point))
        store.history(point, second)
        assertEquals(null to null, store.history(Point(lat = 58.0)))
        assertEquals(second to null, store.history(point))
    }
}
