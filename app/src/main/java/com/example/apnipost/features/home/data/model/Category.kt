package com.example.apnipost.features.home.data.model

/**
 * Home category entity mapped from the Supabase `categories` table.
 */
data class Category(
    val id: String,
    val name: String,
    val displayOrder: Int,
    val showOnHome: Boolean,
)
