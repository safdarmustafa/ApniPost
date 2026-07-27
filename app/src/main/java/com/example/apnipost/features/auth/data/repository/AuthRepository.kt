package com.example.apnipost.features.auth.data.repository

import com.example.apnipost.core.network.SupabaseProvider
import com.example.apnipost.features.auth.data.remote.AuthApiEnvelope
import com.example.apnipost.features.auth.data.remote.AuthUserDto
import com.example.apnipost.features.auth.data.remote.CompleteLoginData
import com.example.apnipost.features.auth.data.remote.CompleteLoginRequest
import com.example.apnipost.features.auth.data.remote.CreateProfileData
import com.example.apnipost.features.auth.data.remote.CreateProfileRequest
import com.example.apnipost.features.auth.data.remote.SendOtpRequest
import com.example.apnipost.features.auth.data.remote.UpdateProfileData
import com.example.apnipost.features.auth.data.remote.UpdateProfileRequest
import com.example.apnipost.features.auth.data.remote.VerifyOtpRequest
import io.github.jan.supabase.exceptions.HttpRequestException
import io.github.jan.supabase.exceptions.RestException
import io.github.jan.supabase.functions.functions
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.contentType
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.jsonPrimitive

/**
 * Invokes auth Edge Functions and maps responses to [Result].
 * No UI / Compose dependencies.
 */
class AuthRepository(
    private val json: Json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    },
) {

    suspend fun sendOtp(phone: String): Result<Unit> {
        return invokeFunction(
            functionName = FUNCTION_SEND_OTP,
            body = json.encodeToString(SendOtpRequest.serializer(), SendOtpRequest(phone = phone)),
        ) { envelope ->
            if (envelope.success) {
                Result.success(Unit)
            } else {
                Result.failure(AuthException(envelope.userMessage(), envelope.error?.code))
            }
        }
    }

    suspend fun verifyOtp(phone: String, otp: String): Result<Unit> {
        return invokeFunction(
            functionName = FUNCTION_VERIFY_OTP,
            body = json.encodeToString(
                VerifyOtpRequest.serializer(),
                VerifyOtpRequest(phone = phone, otp = otp),
            ),
        ) { envelope ->
            if (!envelope.success) {
                return@invokeFunction Result.failure(
                    AuthException(envelope.userMessage(), envelope.error?.code),
                )
            }
            val verified = envelope.data
                ?.get("verified")
                ?.jsonPrimitive
                ?.booleanOrNull == true
            if (verified) {
                Result.success(Unit)
            } else {
                Result.failure(AuthException("OTP verification failed."))
            }
        }
    }

    suspend fun completeLogin(phone: String): Result<CompleteLoginData> {
        return invokeFunction(
            functionName = FUNCTION_COMPLETE_LOGIN,
            body = json.encodeToString(
                CompleteLoginRequest.serializer(),
                CompleteLoginRequest(phone = phone),
            ),
        ) { envelope ->
            if (!envelope.success) {
                return@invokeFunction Result.failure(
                    AuthException(envelope.userMessage(), envelope.error?.code),
                )
            }
            val dataJson = envelope.data
                ?: return@invokeFunction Result.failure(
                    AuthException("Invalid complete-login response."),
                )
            try {
                val data = json.decodeFromJsonElement(CompleteLoginData.serializer(), dataJson)
                Result.success(data)
            } catch (e: Exception) {
                Result.failure(
                    AuthException(e.message ?: "Invalid complete-login response."),
                )
            }
        }
    }

    suspend fun createProfile(
        phone: String,
        name: String,
        profilePhoto: String?,
    ): Result<AuthUserDto> {
        return invokeFunction(
            functionName = FUNCTION_CREATE_PROFILE,
            body = json.encodeToString(
                CreateProfileRequest.serializer(),
                CreateProfileRequest(
                    phone = phone,
                    name = name,
                    profile_photo = profilePhoto,
                ),
            ),
        ) { envelope ->
            if (!envelope.success) {
                return@invokeFunction Result.failure(
                    AuthException(envelope.userMessage(), envelope.error?.code),
                )
            }
            val dataJson = envelope.data
                ?: return@invokeFunction Result.failure(
                    AuthException("Invalid create-profile response."),
                )
            try {
                val data = json.decodeFromJsonElement(CreateProfileData.serializer(), dataJson)
                Result.success(data.user)
            } catch (e: Exception) {
                Result.failure(
                    AuthException(e.message ?: "Invalid create-profile response."),
                )
            }
        }
    }

    suspend fun updateProfile(
        phone: String,
        name: String,
    ): Result<AuthUserDto> {
        return invokeFunction(
            functionName = FUNCTION_UPDATE_PROFILE,
            body = json.encodeToString(
                UpdateProfileRequest.serializer(),
                UpdateProfileRequest(phone = phone, name = name),
            ),
        ) { envelope ->
            if (!envelope.success) {
                return@invokeFunction Result.failure(
                    AuthException(envelope.userMessage(), envelope.error?.code),
                )
            }
            val dataJson = envelope.data
                ?: return@invokeFunction Result.failure(
                    AuthException("Invalid update-profile response."),
                )
            try {
                val data = json.decodeFromJsonElement(UpdateProfileData.serializer(), dataJson)
                Result.success(data.user)
            } catch (e: Exception) {
                Result.failure(
                    AuthException(e.message ?: "Invalid update-profile response."),
                )
            }
        }
    }

    private suspend fun <T> invokeFunction(
        functionName: String,
        body: String,
        mapSuccess: (AuthApiEnvelope) -> Result<T>,
    ): Result<T> {
        return try {
            val response = SupabaseProvider.client.functions.invoke(functionName) {
                contentType(ContentType.Application.Json)
                setBody(body)
            }
            val envelope = json.decodeFromString(AuthApiEnvelope.serializer(), response.bodyAsText())
            mapSuccess(envelope)
        } catch (e: RestException) {
            Result.failure(parseRestException(e))
        } catch (e: HttpRequestException) {
            Result.failure(AuthException(NETWORK_ERROR_MESSAGE))
        } catch (e: Exception) {
            Result.failure(AuthException(e.message ?: NETWORK_ERROR_MESSAGE))
        }
    }

    private fun parseRestException(exception: RestException): AuthException {
        val raw = exception.error.trim()
        if (raw.isEmpty()) {
            return AuthException(NETWORK_ERROR_MESSAGE)
        }
        return try {
            val envelope = json.decodeFromString(AuthApiEnvelope.serializer(), raw)
            AuthException(envelope.userMessage(), envelope.error?.code)
        } catch (_: Exception) {
            AuthException(raw.takeIf { it.length < 200 } ?: NETWORK_ERROR_MESSAGE)
        }
    }

    private fun AuthApiEnvelope.userMessage(): String {
        return message.ifBlank { error?.details?.ifBlank { null } ?: "Something went wrong." }
    }

    companion object {
        private const val FUNCTION_SEND_OTP = "send-otp"
        private const val FUNCTION_VERIFY_OTP = "verify-otp"
        private const val FUNCTION_COMPLETE_LOGIN = "complete-login"
        private const val FUNCTION_CREATE_PROFILE = "create-profile"
        private const val FUNCTION_UPDATE_PROFILE = "update-profile"
        private const val NETWORK_ERROR_MESSAGE = "Network error. Please check your connection."
    }
}

class AuthException(
    message: String,
    val code: String? = null,
) : Exception(message)
