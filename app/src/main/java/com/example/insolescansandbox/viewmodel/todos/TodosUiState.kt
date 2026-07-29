package com.example.insolescansandbox.viewmodel.todos

import com.example.insolescansandbox.model.todos.Todo

sealed interface TodosUiState {
    data object Loading : TodosUiState
    data class Success(val todos: List<Todo>) : TodosUiState
    data class Error(val message: String) : TodosUiState
}
