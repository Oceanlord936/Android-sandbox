package com.example.insolescansandbox.model.photo


import android.net.Uri
import com.example.insolescansandbox.di.IoDispatcher
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import javax.inject.Inject

// repo -> the toolbox for viewModel layer
// will be injected into viewModel

// as db access -> use CoroutineDispatcher push to io thread

// also mark suspend function
class PhotoRepository @Inject constructor(
    private val photoCaptureDao: PhotoCaptureDao,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher
) {
    //  withContext(ioDispatcher) make thread safe no freeze main thread
    suspend fun recordCapture(uri: Uri) = withContext(ioDispatcher) {
        photoCaptureDao.insert(PhotoCaptureEntity(uri = uri.toString(), capturedAt = System.currentTimeMillis()))
    }
}