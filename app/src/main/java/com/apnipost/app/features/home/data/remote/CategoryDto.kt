package com.apnipost.app.features.home.data.remote

import com.apnipost.app.features.home.data.model.Category
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class CategoryDto(
    val id: String,
    val name: String,
    @SerialName("display_order")
    val displayOrder: Int,
    @SerialName("show_on_home")
    val showOnHome: Boolean,
)

fun CategoryDto.toCategory(): Category = Category(
    id = id,
    name = name,
    displayOrder = displayOrder,
    showOnHome = showOnHome,
)
