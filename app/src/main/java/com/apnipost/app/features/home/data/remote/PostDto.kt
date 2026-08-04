package com.apnipost.app.features.home.data.remote

import com.apnipost.app.features.home.data.model.MediaType
import com.apnipost.app.features.home.data.model.Post
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class PostDto(
    val id: String,
    val category: String,
    @SerialName("media_url")
    val mediaUrl: String,
    @SerialName("media_type")
    val mediaType: String = MediaType.IMAGE,
    @SerialName("created_at")
    val createdAt: String,
)

fun PostDto.toPost(): Post = Post(
    id = id,
    category = category,
    mediaUrl = mediaUrl,
    mediaType = mediaType.ifBlank { MediaType.IMAGE },
    createdAt = createdAt,
)
