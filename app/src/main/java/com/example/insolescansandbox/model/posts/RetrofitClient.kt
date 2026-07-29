package com.example.insolescansandbox.model.posts

import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory

// the client end point
class RetrofitClient private constructor() {

    // text book like singletone
    // -> the object keyword also ensure thread-safe
    companion object {
        // Instance is created once, on first access, like a hand-rolled singleton
        private var instance: RetrofitClient? = null // this field is nullabe

        fun getInstance(): RetrofitClient {
            if (instance == null) {
                instance = RetrofitClient()
            }
            return instance!! // when return cannot be null
            // !! is the not-null assertion operator -> tell compiller i know this is not null
        }
    }

    val apiService: ApiService

    init {
        // 1. Build the logging interceptor
        val loggingInterceptor = HttpLoggingInterceptor()
        loggingInterceptor.level = HttpLoggingInterceptor.Level.BODY

        // 2. Build the OkHttp client, step by step
        val okHttpClientBuilder = OkHttpClient.Builder()
        okHttpClientBuilder.addInterceptor(loggingInterceptor)
        val okHttpClient = okHttpClientBuilder.build()

        // 3. Build the Retrofit instance, step by step
        val retrofitBuilder = Retrofit.Builder()
        retrofitBuilder.baseUrl("https://jsonplaceholder.typicode.com/")
        retrofitBuilder.client(okHttpClient)
        retrofitBuilder.addConverterFactory(GsonConverterFactory.create())
        val retrofit = retrofitBuilder.build()

        // 4. Generate the runtime implementation of the interface
        apiService = retrofit.create(ApiService::class.java)
    }
}
