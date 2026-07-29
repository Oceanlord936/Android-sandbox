package com.example.insolescansandbox.di

import com.example.insolescansandbox.model.todos.TodoApiService
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import javax.inject.Qualifier
import javax.inject.Singleton

// Marks "which Retrofit" when more than one exists for the same type.
// Add one more of these (e.g. AuthApiRetrofit) for each additional base URL.
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class TodoApiRetrofit



@Module
@InstallIn(SingletonComponent::class)
object NetworkModule {

    // Shared across every base URL - no need to rebuild per API.

    @Provides
    @Singleton
    fun provideOkHttpClient(): OkHttpClient {
        val loggingInterceptor = HttpLoggingInterceptor().apply {
            level = HttpLoggingInterceptor.Level.BODY
        }
        return OkHttpClient.Builder()
            .addInterceptor(loggingInterceptor)
            .build()
    }


    //  @TodoApiRetrofit annotation mark THIS Retrofit as "the todo one"
    @TodoApiRetrofit
    @Provides
    @Singleton
    fun provideTodoRetrofit(okHttpClient: OkHttpClient): Retrofit {
        return Retrofit.Builder()
            .baseUrl("https://dummyjson.com/")
            .client(okHttpClient)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
    }

    // the "getter" function for other to get the TodoApiService object that is also singltone
    @Provides
    @Singleton
    fun provideTodoApiService(@TodoApiRetrofit retrofit: Retrofit): TodoApiService {
        return retrofit.create(TodoApiService::class.java)
    }
}
