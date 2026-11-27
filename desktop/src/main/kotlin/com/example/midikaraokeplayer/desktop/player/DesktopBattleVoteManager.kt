package com.example.midikaraokeplayer.desktop.player

import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

/**
 * Manages live crowd Duet Battle votes (P1 vs P2) per song.
 * Deduplicates votes by clientId so each connected smartphone gets 1 active vote
 * per battle song (switching vote from P1 <-> P2 updates the same client slot).
 * Resets automatically when a new song starts.
 */
class DesktopBattleVoteManager {

    private val clientVotes = ConcurrentHashMap<String, Int>()
    private val quickVoteSeq = AtomicInteger(0)

    fun resetForNewSong() {
        clientVotes.clear()
        quickVoteSeq.set(0)
    }

    /**
     * Submits or updates a crowd vote for player 1 or player 2.
     * @param clientId Unique client identifier (IP or Web Remote clientId)
     * @param player 1 for Player 1, 2 for Player 2
     * @return true if accepted, false if player is not 1 or 2
     */
    fun submitVote(clientId: String, player: Int): Boolean {
        if (player != 1 && player != 2) return false
        val key = clientId.trim().ifBlank { "guest_${quickVoteSeq.incrementAndGet()}" }
        clientVotes[key] = player
        return true
    }

    fun getVoteForClient(clientId: String): Int? {
        val key = clientId.trim().ifBlank { return null }
        return clientVotes[key]
    }

    val votes1: Int
        get() = clientVotes.values.count { it == 1 }

    val votes2: Int
        get() = clientVotes.values.count { it == 2 }

    val totalVotes: Int
        get() = clientVotes.size
}
