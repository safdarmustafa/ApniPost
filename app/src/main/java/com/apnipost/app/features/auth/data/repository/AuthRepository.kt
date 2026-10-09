package com.apnipost.app.features.auth.data.repository

import com.apnipost.app.core.constants.AppConfig
import com.apnipost.app.core.network.SupabaseProvider
import com.apnipost.app.features.auth.data.remote.AuthApiEnvelope
import com.apnipost.app.features.auth.data.remote.AuthUserDto
import com.apnipost.app.features.auth.data.remote.CompleteLoginData
import com.apnipost.app.features.auth.data.remote.CompleteLoginRequest
import com.apnipost.app.features.auth.data.remote.CreateProfileData
import com.apnipost.app.features.auth.data.remote.CreateProfileRequest
import com.apnipost.app.features.auth.data.remote.SendOtpRequest
import com.apnipost.app.features.auth.data.remote.UpdateProfileData
import com.apnipost.app.features.auth.data.remote.UpdateProfileRequest
import com.apnipost.app.features.auth.data.remote.UploadProfilePhotoData
import com.apnipost.app.features.auth.data.remote.VerifyOtpRequest
import io.github.jan.supabase.exceptions.HttpRequestException
import io.github.jan.supabase.exceptions.RestException
import io.github.jan.supabase.functions.functions
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.contentType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.jsonPrimitive

/**
 * Temporary Google Play reviewer credentials.
 * Delete this object (and its call sites in sendOtp/verifyOtp) after Play approval.
 */
private object ReviewerTestAccount {
    const val PHONE = "7856906972"
    const val OTP = "123456"

    /** Flip to false or remove this object after review. */
    const val ENABLED = true

    fun matchesPhone(phone: String): Boolean {
        if (!ENABLED) return false
        return normalizeDevPhone(phone) == PHONE
    }

    fun matchesCredentials(phone: String, otp: String): Boolean =
        matchesPhone(phone) && otp.trim() == OTP

    /**
     * Same rules as AuthViewModel.normalizeIndianPhone / Edge validateIndianPhone
     * so +91 / spacing variants still hit the reviewer bypass.
     */
    private fun normalizeDevPhone(input: String): String? {
        var digits = input.trim().replace(Regex("[\\s-]"), "")
        when {
            digits.startsWith("+91") -> digits = digits.drop(3)
            digits.startsWith("91") && digits.length == 12 -> digits = digits.drop(2)
            digits.startsWith("0") && digits.length == 11 -> digits = digits.drop(1)
        }
        val indianMobile = Regex("^[6-9]\\d{9}$")
        return if (indianMobile.matches(digits)) digits else null
    }
}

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

    private val httpClient = HttpClient(OkHttp)

    suspend fun sendOtp(phone: String): Result<Unit> {
        // Temporary Play reviewer bypass: no Edge Function / SMS.
        if (ReviewerTestAccount.matchesPhone(phone)) {
            return Result.success(Unit)
        }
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
        // Temporary Play reviewer bypass. AuthViewModel still calls completeLogin().
        if (ReviewerTestAccount.matchesCredentials(phone, otp)) {
            return Result.success(Unit)
        }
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

    /**
     * Uploads raw JPEG bytes to [FUNCTION_UPLOAD_PROFILE_PHOTO].
     * Returns the public media URL. Does not update the users table.
     */
    suspend fun uploadProfilePhoto(
        phone: String,
        jpegBytes: ByteArray,
    ): Result<String> = withContext(Dispatchers.IO) {
        if (jpegBytes.isEmpty()) {
            return@withContext Result.failure(AuthException("Invalid image."))
        }
        val endpoint =
            "${AppConfig.supabaseUrl.trimEnd('/')}/functions/v1/$FUNCTION_UPLOAD_PROFILE_PHOTO"
        try {
            val httpResponse = httpClient.post(endpoint) {
                header("Authorization", "Bearer ${AppConfig.supabaseAnonKey}")
                header("apikey", AppConfig.supabaseAnonKey)
                header("x-phone", phone)
                contentType(ContentType.Image.JPEG)
                setBody(jpegBytes)
            }
            val responseBody = httpResponse.bodyAsText()
            val envelope = json.decodeFromString(AuthApiEnvelope.serializer(), responseBody)
            if (!envelope.success) {
                return@withContext Result.failure(
                    AuthException(envelope.userMessage(), envelope.error?.code),
                )
            }
            val dataJson = envelope.data
                ?: return@withContext Result.failure(
                    AuthException("Invalid upload-profile-photo response."),
                )
            val data = json.decodeFromJsonElement(UploadProfilePhotoData.serializer(), dataJson)
            val url = data.publicUrl?.takeIf { it.isNotBlank() }
                ?: data.profile_photo?.takeIf { it.isNotBlank() }
            if (url == null) {
                Result.failure(AuthException("Invalid upload-profile-photo response."))
            } else {
                Result.success(url)
            }
        } catch (e: RestException) {
            Result.failure(parseRestException(e))
        } catch (e: HttpRequestException) {
            Result.failure(AuthException(NETWORK_ERROR_MESSAGE))
        } catch (e: Exception) {
            Result.failure(AuthException(authFailureMessage(e)))
        }
    }

    /**
     * Updates name and/or profile_photo URL via update-profile.
     * Never sends image bytes.
     */
    suspend fun updateProfile(
        phone: String,
        name: String,
        profilePhoto: String? = null,
    ): Result<AuthUserDto> {
        val request = UpdateProfileRequest(
            phone = phone,
            name = name,
            profile_photo = profilePhoto,
        )
        val body = json.encodeToString(UpdateProfileRequest.serializer(), request)
        return invokeFunction(
            functionName = FUNCTION_UPDATE_PROFILE,
            body = body,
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
    ): Result<T> = withContext(Dispatchers.IO) {
        try {
            val response = SupabaseProvider.client.functions.invoke(functionName) {
                contentType(ContentType.Application.Json)
                setBody(body)
            }
            val responseBody = response.bodyAsText()
            val envelope = json.decodeFromString(AuthApiEnvelope.serializer(), responseBody)
            mapSuccess(envelope)
        } catch (e: RestException) {
            Result.failure(parseRestException(e))
        } catch (e: HttpRequestException) {
            Result.failure(AuthException(NETWORK_ERROR_MESSAGE))
        } catch (e: Exception) {
            Result.failure(AuthException(authFailureMessage(e)))
        }
    }

    private fun parseRestException(exception: RestException): AuthException {
        val raw = exception.error.trim()
        if (raw.isEmpty() || isTechnicalNetworkMessage(raw)) {
            return AuthException(NETWORK_ERROR_MESSAGE)
        }
        return try {
            val envelope = json.decodeFromString(AuthApiEnvelope.serializer(), raw)
            AuthException(envelope.userMessage(), envelope.error?.code)
        } catch (_: Exception) {
            AuthException(
                if (isTechnicalNetworkMessage(raw) || raw.length >= 200) {
                    NETWORK_ERROR_MESSAGE
                } else {
                    raw
                },
            )
        }
    }

    private fun authFailureMessage(error: Throwable): String {
        return if (isNetworkOrTimeoutFailure(error) ||
            isTechnicalNetworkMessage(error.message.orEmpty())
        ) {
            NETWORK_ERROR_MESSAGE
        } else {
            error.message?.takeIf { it.isNotBlank() && it.length < 120 } ?: NETWORK_ERROR_MESSAGE
        }
    }

    private fun isNetworkOrTimeoutFailure(error: Throwable): Boolean {
        var current: Throwable? = error
        while (current != null) {
            val name = current.javaClass.name.lowercase()
            val msg = current.message.orEmpty().lowercase()
            if (current is HttpRequestException ||
                name.contains("httprequesttimeoutexception") ||
                name.contains("connecttimeoutexception") ||
                name.contains("sockettimeoutexception") ||
                name.contains("unknownhostexception") ||
                name.contains("connectexception") ||
                msg.contains("timeout") ||
                msg.contains("timed out") ||
                msg.contains("unable to resolve host") ||
                msg.contains("failed to connect") ||
                msg.contains("network is unreachable")
            ) {
                return true
            }
            current = current.cause
        }
        return false
    }

    private fun isTechnicalNetworkMessage(raw: String): Boolean {
        val msg = raw.lowercase()
        return msg.contains("request timeout") ||
            msg.contains("request_timeout") ||
            msg.contains("url=") ||
            msg.contains("supabase.co") ||
            msg.contains("http://") ||
            msg.contains("https://")
    }

    private fun AuthApiEnvelope.userMessage(): String {
        val details = error?.details?.trim().orEmpty()
        val code = error?.code?.trim().orEmpty()
        if (code == "BAD_REQUEST" && details.isNotEmpty()) {
            // Surface the specific Edge Function reason (e.g. user already exists).
            android.util.Log.d(
                "AuthRepository",
                "BAD_REQUEST details=$details message=$message",
            )
            return details
        }
        return message.ifBlank { details.ifBlank { "Something went wrong." } }
    }

    companion object {
        private const val FUNCTION_SEND_OTP = "send-otp"
        private const val FUNCTION_VERIFY_OTP = "verify-otp"
        private const val FUNCTION_COMPLETE_LOGIN = "complete-login"
        private const val FUNCTION_CREATE_PROFILE = "create-profile"
        private const val FUNCTION_UPDATE_PROFILE = "update-profile"
        private const val FUNCTION_UPLOAD_PROFILE_PHOTO = "upload-profile-photo"
        private const val NETWORK_ERROR_MESSAGE =
            "Internet connection check karein aur dobara try karein."
    }
}

class AuthException(
    message: String,
    val code: String? = null,
) : Exception(message)
