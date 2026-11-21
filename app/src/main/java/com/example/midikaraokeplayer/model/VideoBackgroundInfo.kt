package com.example.midikaraokeplayer.model

import android.net.Uri

/**
 * Metadata for a selected background video or MP4 karaoke track.
 *
 * @param uri The content Uri of the video file.
 * @param fileName Display name of the video file (e.g., "party_lights.mp4").
 * @param fileSizeFormatted Human-readable file size (e.g., "15.4 MB").
 * @param isMuted Whether the background video audio is muted (default: true for MIDI playback).
 * @param isMp4KaraokeMode Whether the video is an MP4 karaoke file playing its own soundtrack.
 */
data class VideoBackgroundInfo(
    val uri: Uri? = null,
    val fileName: String,
    val fileSizeFormatted: String,
    val isMuted: Boolean = true,
    val isMp4KaraokeMode: Boolean = false
)
