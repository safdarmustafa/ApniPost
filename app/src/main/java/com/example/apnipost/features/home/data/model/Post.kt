package com.example.apnipost.features.home.data.model

/**
 * Home post entity mapped from the Supabase `posts` table.
 */
data class Post(
    val id: String,
    val category: String,
    val imageUrl: String,
    val createdAt: String,
)
