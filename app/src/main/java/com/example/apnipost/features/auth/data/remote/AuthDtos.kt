package com.example.apnipost.features.auth.data.remote

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

@Serializable
data class SendOtpRequest(
    val phone: String,
)

@Serializable
data class VerifyOtpRequest(
    val phone: String,
    val otp: String,
)

@Serializable
data class CompleteLoginRequest(
    val phone: String,
)

@Serializable
data class CreateProfileRequest(
    val phone: String,
    val name: String,
    val profile_photo: String? = null,
)

@Serializable
data class CompleteLoginData(
    val isNewUser: Boolean,
    val user: AuthUserDto? = null,
)

@Serializable
data class CreateProfileData(
    val user: AuthUserDto,
)

@Serializable
data class UpdateProfileRequest(
    val phone: String,
    val name: String,
    /** Public profile photo URL after upload-profile-photo (optional). */
    val profile_photo: String? = null,
)

@Serializable
data class UpdateProfileData(
    val user: AuthUserDto,
)

@Serializable
data class UploadProfilePhotoData(
    val publicUrl: String? = null,
    val profile_photo: String? = null,
)

@Serializable
data class AuthUserDto(
    val id: Long,
    val phone: String,
    val name: String? = null,
    val profile_photo: String? = null,
    val status: String,
)

/**
 * Matches the Edge Function envelope from `_shared/response.ts`.
 */
@Serializable
data class AuthApiEnvelope(
    val success: Boolean,
    val message: String = "",
    val data: JsonObject? = null,
    val error: AuthApiError? = null,
)

@Serializable
data class AuthApiError(
    val code: String = "",
    val details: String = "",
)
