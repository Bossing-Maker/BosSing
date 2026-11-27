package com.example.midikaraokeplayer.desktop.model

/**
 * Desktop Song Item Model matching BosSing Videoke specifications.
 */
data class DesktopSongItem(
    val id: String,
    val title: String,
    val artist: String,
    val songNumber: Int,
    val blobOffset: Long = 0L,
    val blobLength: Int = 0,
    val filePath: String = ""
)

/**
 * Reservation item in the active singing queue.
 */
data class QueuedSong(
    var index: Int,
    val number: Int,
    val title: String,
    val artist: String,
    val singerName: String,
    val battleP1: String? = null,
    val battleP2: String? = null,
    val dare: DesktopRouletteDare? = null
) {
    fun resolvedBattlePair(): Pair<String, String>? {
        val p1 = battleP1?.trim()?.takeIf { it.isNotBlank() }
        val p2 = battleP2?.trim()?.takeIf { it.isNotBlank() }
        if (p1 != null && p2 != null) return p1 to p2
        return DesktopBattleHelper.parseBattleSingers(singerName)
    }

    val isBattleTrack: Boolean
        get() = resolvedBattlePair() != null
}
