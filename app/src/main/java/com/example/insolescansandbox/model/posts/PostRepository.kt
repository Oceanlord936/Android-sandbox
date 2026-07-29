package com.example.insolescansandbox.model.posts

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

// repo : use the service layer as tool to get
class PostRepository(
    // Notice: the ApiService is created as singltone by the RetrofitClient class with getInstacne function
    // the getInstance() is what trigger
    // the build of a singletone object which holdes the field of apiService
    private val apiService: ApiService = RetrofitClient.getInstance().apiService,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) {
    // Repository owns its own main-safety guarantee: callers never need to know
    // or trust whether ApiService/Retrofit is main-safe under the hood.
    suspend fun fetchPosts(): List<Post> = withContext(ioDispatcher) {
        apiService.getPosts()
    }
}
