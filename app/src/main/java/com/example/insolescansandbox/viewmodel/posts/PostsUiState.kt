package com.example.insolescansandbox.viewmodel.posts

import com.example.insolescansandbox.model.posts.Post

sealed interface PostsUiState {
    data object Loading : PostsUiState
    data class Success(val posts: List<Post>) : PostsUiState
    data class Error(val message: String) : PostsUiState
}
