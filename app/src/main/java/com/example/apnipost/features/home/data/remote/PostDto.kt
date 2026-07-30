package com.example.apnipost.features.home.data.remote

import com.example.apnipost.features.home.data.model.Post
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class PostDto(
    val id: String,
    val category: String,
    @SerialName("image_url")
    val imageUrl: String,
    @SerialName("created_at")
    val createdAt: String,
)

fun PostDto.toPost(): Post = Post(
    id = id,
    category = category,
    imageUrl = imageUrl,
    createdAt = createdAt,
)
