package com.example.di

import android.content.Context
import coil.ImageLoader
import com.example.data.local.AppPreferences
import com.example.data.network.DropThingNetworkClient
import com.example.data.network.LenientBooleanAdapter
import com.example.data.network.LenientLongAdapter
import com.example.data.repository.DropThingRepository
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory

class DropThingAppContainer(context: Context) {
    private val appContext = context.applicationContext

    private val preferencesMoshi: Moshi = Moshi.Builder()
        .add(LenientLongAdapter())
        .add(LenientBooleanAdapter())
        .addLast(KotlinJsonAdapterFactory())
        .build()

    val preferences: AppPreferences = AppPreferences(appContext, preferencesMoshi)

    val networkClient: DropThingNetworkClient = DropThingNetworkClient(
        context = appContext,
        tokenProvider = { preferences.getCachedToken() }
    )

    val imageLoader: ImageLoader = networkClient.imageLoader

    val repository: DropThingRepository = DropThingRepository(
        context = appContext,
        networkClient = networkClient,
        preferences = preferences
    )

    companion object {
        @Volatile
        private var instance: DropThingAppContainer? = null

        fun getInstance(context: Context): DropThingAppContainer {
            return instance ?: synchronized(this) {
                instance ?: DropThingAppContainer(context).also { instance = it }
            }
        }
    }
}
