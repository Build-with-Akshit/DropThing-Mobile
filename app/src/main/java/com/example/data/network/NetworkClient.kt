package com.example.data.network

import android.content.Context
import coil.ImageLoader
import com.example.BuildConfig
import com.example.data.model.ErrorResponse
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import java.io.IOException
import java.net.SocketTimeoutException
import java.util.concurrent.TimeUnit

sealed class ApiError(open val message: String) {
    data class InvalidPin(override val message: String) : ApiError(message)
    data class Expired(override val message: String) : ApiError(message)
    data class RateLimited(override val message: String) : ApiError(message)
    data class CodeTaken(override val message: String) : ApiError(message)
    data class Unauthorized(override val message: String) : ApiError(message)
    data class TimeoutOrColdStart(override val message: String) : ApiError(message)
    data class Network(override val message: String) : ApiError(message)
    data class Server(override val message: String, val code: Int? = null) : ApiError(message)
}

sealed class ApiResult<out T> {
    data class Success<T>(val data: T) : ApiResult<T>()
    data class Failure(val error: ApiError) : ApiResult<Nothing>()
}

class DropThingNetworkClient(
    context: Context,
    private val tokenProvider: () -> String?
) {
    val moshi: Moshi = Moshi.Builder()
        .add(LenientLongAdapter())
        .add(LenientBooleanAdapter())
        .addLast(KotlinJsonAdapterFactory())
        .build()

    private val errorAdapter = moshi.adapter(ErrorResponse::class.java)

    private val authInterceptor = Interceptor { chain ->
        val original = chain.request()
        val token = tokenProvider()
        val isApiHost = original.url.host.equals(DropThingApiService.API_HOST, ignoreCase = true)
        val path = original.url.encodedPath
        val isPublicStream = path.contains("/items/download/") || path.contains("/items/view/")

        val request = if (!token.isNullOrBlank() && isApiHost && !isPublicStream) {
            original.newBuilder()
                .header("Authorization", "Bearer $token")
                .build()
        } else {
            original
        }
        chain.proceed(request)
    }

    /**
     * Single shared OkHttpClient (90s connect/read timeouts for Render free-tier cold starts,
     * 180s write timeout for file uploads). Shared by Retrofit AND Coil ImageLoader.
     * No CookieJar (Express backend is Bearer JWT only).
     */
    val okHttpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(90, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .writeTimeout(180, TimeUnit.SECONDS)
        .addInterceptor(authInterceptor)
        .apply {
            if (BuildConfig.DEBUG) {
                addInterceptor(
                    HttpLoggingInterceptor().apply {
                        level = HttpLoggingInterceptor.Level.HEADERS
                    }
                )
            }
        }
        .build()

    val apiService: DropThingApiService = Retrofit.Builder()
        .baseUrl(DropThingApiService.BASE_API_URL)
        .client(okHttpClient)
        .addConverterFactory(MoshiConverterFactory.create(moshi))
        .build()
        .create(DropThingApiService::class.java)

    /**
     * Coil ImageLoader backed by the exact same 90s OkHttpClient so image previews
     * from GET /items/view/:id survive Render cold starts.
     */
    val imageLoader: ImageLoader = ImageLoader.Builder(context.applicationContext)
        .okHttpClient(okHttpClient)
        .crossfade(true)
        .build()

    fun parseErrorMessage(rawBody: String?): String? {
        if (rawBody.isNullOrBlank()) return null
        return try {
            errorAdapter.fromJson(rawBody)?.error?.takeIf { it.isNotBlank() }
        } catch (_: Exception) {
            null
        }
    }

    suspend fun <T> safeCall(block: suspend () -> Response<T>): ApiResult<T> {
        return try {
            val response = block()
            if (response.isSuccessful) {
                val body = response.body()
                if (body != null) {
                    ApiResult.Success(body)
                } else {
                    @Suppress("UNCHECKED_CAST")
                    ApiResult.Success(Unit as T)
                }
            } else {
                val rawError = try {
                    response.errorBody()?.string()
                } catch (_: Exception) {
                    null
                }
                val serverMessage = parseErrorMessage(rawError)
                ApiResult.Failure(mapHttpError(response.code(), serverMessage))
            }
        } catch (e: SocketTimeoutException) {
            ApiResult.Failure(
                ApiError.TimeoutOrColdStart(
                    "The server took too long to respond (Render free tier may still be waking up). Please try again."
                )
            )
        } catch (e: IOException) {
            ApiResult.Failure(
                ApiError.Network(
                    e.message?.takeIf { it.isNotBlank() }
                        ?: "Network error. Check your internet connection and try again."
                )
            )
        } catch (e: Exception) {
            ApiResult.Failure(
                ApiError.Server(
                    e.message?.takeIf { it.isNotBlank() } ?: "Unexpected error occurred."
                )
            )
        }
    }

    private fun mapHttpError(code: Int, serverMessage: String?): ApiError {
        return when (code) {
            401 -> ApiError.Unauthorized(
                serverMessage ?: "Your session expired. Please sign in again."
            )
            404 -> ApiError.InvalidPin(
                serverMessage ?: "No space found for this PIN code."
            )
            409 -> ApiError.CodeTaken(
                serverMessage ?: "That custom PIN code is already taken."
            )
            410 -> ApiError.Expired(
                serverMessage ?: "This 24-hour Quick Drop space has expired."
            )
            429 -> ApiError.RateLimited(
                serverMessage ?: "Too many wrong PIN attempts. Please wait ~5 minutes and try again."
            )
            else -> ApiError.Server(
                message = serverMessage ?: "Server error (HTTP $code). Please try again.",
                code = code
            )
        }
    }
}
