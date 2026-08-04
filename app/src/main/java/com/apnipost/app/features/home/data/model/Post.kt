package com.apnipost.app.features.home.data.model

/**
 * Supported post media kinds for the Home media feed.
 * Stored as lowercase strings in Supabase [posts.media_type].
 */
object MediaType {
    const val IMAGE = "image"
    const val VIDEO = "video"
    const val GIF = "gif"
}

/**
 * Home post entity mapped from the Supabase `posts` table.
 */
data class Post(
    val id: String,
    val category: String,
    val mediaUrl: String,
    val mediaType: String = MediaType.IMAGE,
    val createdAt: String,
)
