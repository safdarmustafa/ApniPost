package com.apnipost.app.features.subscription.data.repository

import com.apnipost.app.core.network.SupabaseProvider
import com.apnipost.app.features.auth.data.remote.AuthApiEnvelope
import com.apnipost.app.features.auth.data.repository.AuthException
import com.apnipost.app.features.subscription.checkout.SubscriptionPaymentDebug
import com.apnipost.app.features.subscription.data.remote.CancelSubscriptionData
import com.apnipost.app.features.subscription.data.remote.CancelSubscriptionRequest
import com.apnipost.app.features.subscription.data.remote.CreateSubscriptionData
import com.apnipost.app.features.subscription.data.remote.CreateSubscriptionRequest
import com.apnipost.app.features.subscription.data.remote.SubscriptionStatusData
import com.apnipost.app.features.subscription.data.remote.SubscriptionStatusRequest
import io.github.jan.supabase.exceptions.HttpRequestException
import io.github.jan.supabase.exceptions.RestException
import io.github.jan.supabase.functions.functions
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.contentType
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.decodeFromJsonElement

/**
 * Invokes subscription Edge Functions only.
 * Does NOT unlock Premium and does NOT talk to Cashfree directly.
 */
class SubscriptionRepository(
    private val json: Json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    },
) {

    suspend fun createSubscription(phone: String): Result<CreateSubscriptionData> {
        return invokeFunction(
            functionName = FUNCTION_CREATE_SUBSCRIPTION,
            body = json.encodeToString(
                CreateSubscriptionRequest.serializer(),
                CreateSubscriptionRequest(phone = phone),
            ),
        ) { envelope ->
            if (!envelope.success) {
                return@invokeFunction Result.failure(
                    AuthException(envelope.userMessage(), envelope.error?.code),
                )
            }
            val dataJson = envelope.data
                ?: return@invokeFunction Result.failure(
                    AuthException("Empty create-subscription response."),
                )
            try {
                Result.success(
                    json.decodeFromJsonElement(CreateSubscriptionData.serializer(), dataJson),
                )
            } catch (e: Exception) {
                Result.failure(
                    AuthException(e.message ?: "Invalid create-subscription response."),
                )
            }
        }
    }

    suspend fun cancelSubscription(phone: String): Result<CancelSubscriptionData> {
        return invokeFunction(
            functionName = FUNCTION_CANCEL_SUBSCRIPTION,
            body = json.encodeToString(
                CancelSubscriptionRequest.serializer(),
                CancelSubscriptionRequest(phone = phone),
            ),
        ) { envelope ->
            if (!envelope.success) {
                return@invokeFunction Result.failure(
                    AuthException(envelope.userMessage(), envelope.error?.code),
                )
            }
            val dataJson = envelope.data
            if (dataJson == null) {
                return@invokeFunction Result.success(CancelSubscriptionData())
            }
            try {
                Result.success(
                    json.decodeFromJsonElement(CancelSubscriptionData.serializer(), dataJson),
                )
            } catch (e: Exception) {
                Result.failure(
                    AuthException(e.message ?: "Invalid cancel-subscription response."),
                )
            }
        }
    }

    suspend fun getSubscriptionStatus(phone: String): Result<SubscriptionStatusData> {
        SubscriptionPaymentDebug.log("subscription-status START phone=$phone")
        return try {
            val result = invokeFunction(
                functionName = FUNCTION_SUBSCRIPTION_STATUS,
                body = json.encodeToString(
                    SubscriptionStatusRequest.serializer(),
                    SubscriptionStatusRequest(phone = phone),
                ),
            ) { envelope ->
                if (!envelope.success) {
                    return@invokeFunction Result.failure(
                        AuthException(envelope.userMessage(), envelope.error?.code),
                    )
                }
                val dataJson = envelope.data
                    ?: return@invokeFunction Result.failure(
                        AuthException("Empty subscription-status response."),
                    )
                try {
                    Result.success(
                        json.decodeFromJsonElement(SubscriptionStatusData.serializer(), dataJson),
                    )
                } catch (e: Exception) {
                    Result.failure(
                        AuthException(e.message ?: "Invalid subscription-status response."),
                    )
                }
            }
            result
                .onSuccess { data ->
                    SubscriptionPaymentDebug.log(
                        "subscription-status SUCCESS isPremium=${data.isPremium} status=${data.status}",
                    )
                }
                .onFailure { error ->
                    SubscriptionPaymentDebug.log(
                        "subscription-status FAIL message=${error.message}",
                    )
                }
            result
        } catch (e: CancellationException) {
            SubscriptionPaymentDebug.log("subscription-status FAIL cancelled=${e.message}")
            throw e
        } finally {
            SubscriptionPaymentDebug.log("subscription-status END")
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
        } catch (e: CancellationException) {
            throw e
        } catch (e: RestException) {
            Result.failure(parseRestException(e))
        } catch (_: HttpRequestException) {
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
        private const val FUNCTION_CREATE_SUBSCRIPTION = "create-subscription"
        private const val FUNCTION_SUBSCRIPTION_STATUS = "subscription-status"
        private const val FUNCTION_CANCEL_SUBSCRIPTION = "cancel-subscription"
        private const val NETWORK_ERROR_MESSAGE = "Network error. Please check your connection."
    }
}
