package com.example.insolescansandbox.model.todos

import com.example.insolescansandbox.di.IoDispatcher
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import javax.inject.Inject

// the access point for the higher viewModel layer
// -> itself inject the TodoApiService by hilt

// use the @inject

class TodoRepository @Inject constructor(
    private val todoApiService: TodoApiService,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher
) {
    suspend fun fetchTodos(): List<Todo> = withContext(ioDispatcher) {
        todoApiService.getTodos().todos
    }
}
