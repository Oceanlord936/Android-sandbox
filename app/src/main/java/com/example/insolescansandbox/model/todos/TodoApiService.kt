package com.example.insolescansandbox.model.todos

import retrofit2.http.GET

interface TodoApiService {
    @GET("todos")
    suspend fun getTodos(): TodosResponse
}
