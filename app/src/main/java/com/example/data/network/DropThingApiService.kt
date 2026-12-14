package com.example.data.network

import com.example.data.model.AuthResponse
import com.example.data.model.CreateTextItemRequest
import com.example.data.model.FolderContentsResponse
import com.example.data.model.HealthResponse
import com.example.data.model.LoginRequest
import com.example.data.model.MeResponse
import com.example.data.model.MyFoldersResponse
import com.example.data.model.PermanentFolderRequest
import com.example.data.model.QuickDropRequest
import com.example.data.model.RegisterRequest
import com.example.data.model.SingleFolderResponse
import com.example.data.model.SingleItemResponse
import com.example.data.model.UploadItemsResponse
import okhttp3.MultipartBody
import okhttp3.RequestBody
import okhttp3.ResponseBody
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.Multipart
import retrofit2.http.POST
import retrofit2.http.Part
import retrofit2.http.Path
import retrofit2.http.Streaming

interface DropThingApiService {

    @GET("health")
    suspend fun health(): Response<HealthResponse>

    @POST("auth/register")
    suspend fun register(@Body body: RegisterRequest): Response<AuthResponse>

    @POST("auth/login")
    suspend fun login(@Body body: LoginRequest): Response<AuthResponse>

    @GET("auth/me")
    suspend fun getMe(): Response<MeResponse>

    @POST("folders/quick-drop")
    suspend fun createQuickDrop(@Body body: QuickDropRequest): Response<SingleFolderResponse>

    @POST("folders/permanent")
    suspend fun createPermanentFolder(@Body body: PermanentFolderRequest): Response<SingleFolderResponse>

    @GET("folders/my-folders")
    suspend fun getMyFolders(): Response<MyFoldersResponse>

    @GET("folders/code/{code}")
    suspend fun getFolderByCode(@Path("code") code: String): Response<FolderContentsResponse>

    @DELETE("folders/{id}")
    suspend fun deleteFolder(@Path("id") id: String): Response<Unit>

    @POST("items/text")
    suspend fun addTextItem(@Body body: CreateTextItemRequest): Response<SingleItemResponse>

    @Multipart
    @POST("items/upload")
    suspend fun uploadFile(
        @Part("folderId") folderId: RequestBody,
        @Part files: MultipartBody.Part
    ): Response<UploadItemsResponse>

    @Streaming
    @GET("items/download/{id}")
    suspend fun downloadItem(@Path("id") id: String): Response<ResponseBody>

    @DELETE("items/{id}")
    suspend fun deleteItem(@Path("id") id: String): Response<Unit>

    companion object {
        const val BASE_API_URL = "https://dropthing.onrender.com/api/"
        const val API_HOST = "dropthing.onrender.com"
        const val WEB_APP_URL = "https://www.dropthing.cv/"

        fun itemViewUrl(itemId: String): String = "${BASE_API_URL}items/view/$itemId"
        fun itemDownloadUrl(itemId: String): String = "${BASE_API_URL}items/download/$itemId"
    }
}
