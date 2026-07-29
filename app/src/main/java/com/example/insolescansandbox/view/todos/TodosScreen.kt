package com.example.insolescansandbox.view.todos

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.insolescansandbox.viewmodel.todos.TodosUiState
import com.example.insolescansandbox.viewmodel.todos.TodosViewModel

@Composable
fun TodosScreen(
    modifier: Modifier = Modifier,
    viewModel: TodosViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        when (val state = uiState) {
            is TodosUiState.Loading -> CircularProgressIndicator()

            is TodosUiState.Error -> Text("Failed to load todos: ${state.message}")

            is TodosUiState.Success -> LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                items(state.todos) { todo ->
                    Text(
                        text = (if (todo.completed) "[x] " else "[ ] ") + todo.todo,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }
        }
    }
}
