package com.ljyh.mei.ui.screen.main.library.component

import com.ljyh.mei.data.model.room.DownloadStatus
import com.ljyh.mei.data.model.room.DownloadTask
import com.ljyh.mei.data.model.room.Song
import com.ljyh.mei.data.model.room.SourceType
import java.util.concurrent.CancellationException
import kotlin.random.Random
import org.junit.Assert.*
import org.junit.Test

class DownloadLibraryWorkloadTest {
    @Test
    fun legacyAndBackgroundSnapshotHaveIdenticalRowsMenusAndQueueOrder() {
        val random = Random(208)
        var comparisons = 0
        repeat(24) { fixture ->
            val songs = List(90) { index ->
                val id = random.nextInt(50).toString()
                Song(id, if (index % 7 == 0) "" else "歌曲海 "+index,
                    listOf(if (index % 3 == 0) "Artist" else "歌手", ""), "专辑", "", 1000L,
                    path = when (index % 6) { 0 -> null; 1 -> " "; 2 -> "file:///音乐/"+index%12; else -> "/音乐/"+index%12 },
                    sourceType = SourceType.entries[index % SourceType.entries.size],
                    folderPath = "/音乐/收藏", addedAt = (index % 9).toLong(),
                    providerId = "test", providerTrackId = id)
            }
            val tasks = List(60) { index ->
                DownloadTask(songId = random.nextInt(65).toString(),
                    status = DownloadStatus.entries[(index + fixture) % DownloadStatus.entries.size],
                    progress = (index * 17) % 101, songTitle = "任务海"+index,
                    songArtist = "Task Artist", createdAt = (index % 8).toLong(), updatedAt = 0L)
            }
            val all = legacyDownloadLibraryEntries(songs, tasks)
            for (query in listOf("", "海", " 歌手 ", "ARTIST", "/音乐/收藏", "无匹配")) {
                for (filter in DownloadLibraryFilter.entries) for (sort in DownloadLibrarySort.entries) {
                    val expected = legacyDownloadLibraryEntries(songs, tasks, query, filter, sort)
                    val actual = deriveDownloadLibrarySnapshot(songs, tasks, query, filter, sort)
                    assertEquals(expected, actual.entries)
                    assertEquals(all.associateBy(DownloadLibraryEntry::key), actual.byKey)
                    assertEquals(expected.filter { it.canPlay }.map { it.key }, actual.entries.filter { it.canPlay }.map { it.key })
                    comparisons++
                }
            }
        }
        println("download equivalence: " + comparisons + " filter/sort/query/status cases passed")
    }

    @Test
    fun cancelledDerivationDoesNotReturnAPartialReplacement() {
        for (cancelAt in 1..3) {
            var checks = 0
            var published: DownloadLibrarySnapshot? = null
            try {
                published = deriveDownloadLibrarySnapshot(emptyList(), emptyList(), "", DownloadLibraryFilter.All, DownloadLibrarySort.Recent) {
                    if (++checks == cancelAt) throw CancellationException("newer input")
                }
                fail("Cancelled request returned")
            } catch (_: CancellationException) {
                assertNull(published)
                assertEquals(cancelAt, checks)
            }
        }
    }

    @Test
    fun oneBackgroundJoinReplacesTheTwoCompositionJoins() {
        val songs = CountingList(List(1000) { index ->
            Song(index.toString(), "歌曲"+index, listOf("Artist"), "", "", 1000L,
                path = "/music/"+index, addedAt = index.toLong(), providerId = "test", providerTrackId = index.toString())
        })
        val tasks = CountingList(List(800) { index ->
            DownloadTask(index.toString(), status = DownloadStatus.DOWNLOADING, createdAt = index.toLong(), updatedAt = 0L)
        })
        legacyDownloadLibraryEntries(songs, tasks, "歌曲", DownloadLibraryFilter.All, DownloadLibrarySort.Title)
        legacyDownloadLibraryEntries(songs, tasks)
        val oldSongs = songs.reads
        val oldTasks = tasks.reads
        songs.reads = 0
        tasks.reads = 0
        deriveDownloadLibrarySnapshot(songs, tasks, "歌曲", DownloadLibraryFilter.All, DownloadLibrarySort.Title)
        assertEquals(oldSongs / 2, songs.reads)
        assertEquals(oldTasks / 2, tasks.reads)
        println("download input reads: songs " + oldSongs + " -> " + songs.reads + ", tasks " + oldTasks + " -> " + tasks.reads)
    }

    private class CountingList<T>(private val source: List<T>) : AbstractList<T>() {
        var reads = 0
        override val size get() = source.size
        override fun get(index: Int): T { reads++; return source[index] }
    }
}

// Frozen pre-optimization algorithm; do not delegate this oracle to the new join.
private fun legacyDownloadLibraryEntries(
    songs: List<Song>,
    tasks: List<DownloadTask>,
    query: String = "",
    filter: DownloadLibraryFilter = DownloadLibraryFilter.All,
    sort: DownloadLibrarySort = DownloadLibrarySort.Recent,
): List<DownloadLibraryEntry> {
    val uniqueTasks = tasks.distinctBy(DownloadTask::songId)
    val taskIds = uniqueTasks.mapTo(hashSetOf(), DownloadTask::songId)
    val paths = hashSetOf<String>()
    val uniqueSongs = songs.sortedWith(
        compareByDescending<Song> { it.id in taskIds }
            .thenBy { it.sourceType == SourceType.LOCAL },
    ).distinctBy(Song::id).filter { song ->
        song.path?.trim()?.removePrefix("file://")?.takeIf(String::isNotEmpty)
            ?.let(paths::add) ?: true
    }
    val songsById = uniqueSongs.associateBy(Song::id)
    val entries = uniqueTasks.map { task ->
        DownloadLibraryEntry(task.songId, songsById[task.songId], task)
    } + uniqueSongs.filter { it.id !in taskIds }.map { song ->
        DownloadLibraryEntry(song.id, song, null)
    }
    val search = query.trim()
    val visible = entries.filter { entry ->
        val matchesFilter = when (filter) {
            DownloadLibraryFilter.All -> true
            DownloadLibraryFilter.Downloaded -> entry.canPlay && !entry.isLocal
            DownloadLibraryFilter.Local -> entry.isLocal
            DownloadLibraryFilter.Active -> entry.task?.status?.let { it != DownloadStatus.COMPLETED } == true
        }
        matchesFilter && (search.isBlank() || listOf(
            entry.title, entry.artist, entry.album, entry.song?.folderPath.orEmpty(),
        ).any { it.contains(search, ignoreCase = true) })
    }
    val comparator = when (sort) {
        DownloadLibrarySort.Recent -> compareByDescending<DownloadLibraryEntry> {
            it.task?.createdAt ?: it.song?.addedAt ?: 0L
        }
        DownloadLibrarySort.Title -> compareBy(String.CASE_INSENSITIVE_ORDER) { entry: DownloadLibraryEntry -> entry.title }
        DownloadLibrarySort.Artist -> compareBy(String.CASE_INSENSITIVE_ORDER) { entry: DownloadLibraryEntry -> entry.artist }
            .thenBy(String.CASE_INSENSITIVE_ORDER) { it.title }
    }
    return visible.sortedWith(comparator.thenBy(DownloadLibraryEntry::key))
}
