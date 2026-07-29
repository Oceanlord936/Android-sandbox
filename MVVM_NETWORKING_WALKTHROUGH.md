# MVVM Networking Walkthrough — Insole Scan Sandbox

Learning exercise: fetch a public API (JSONPlaceholder `/posts`) through a full
MVVM stack — Retrofit → Repository → ViewModel → Compose UI.

Data flow: **API → Repository → ViewModel → UI** (UI never talks to Retrofit directly).

| Spring Boot | Android MVVM | Role |
|---|---|---|
| `RestTemplate`/`FeignClient` interface | Retrofit interface (`ApiService`) | Declares HTTP calls as methods |
| `@Service` | `Repository` | Wraps the data source, hides it from callers |
| `@Controller` handler method | `ViewModel` | Holds UI state, survives config changes (rotation) |
| JSP/Thymeleaf view | `@Composable` screen | Renders whatever state it's given |

Verified: built with `./gradlew assembleDebug`, installed via `adb install`, and
confirmed rendering live data on a connected physical device.

---

## File tree (new/changed files only)

```
app/
├── build.gradle.kts                                            (edited)
├── src/main/
│   ├── AndroidManifest.xml                                     (edited)
│   └── java/com/example/insolescansandbox/
│       ├── MainActivity.kt                                     (edited)
│       ├── network/
│       │   ├── Post.kt                                         (new)
│       │   ├── ApiService.kt                                   (new)
│       │   ├── RetrofitClient.kt                                (new)
│       │   └── PostRepository.kt                                (new)
│       └── ui/
│           ├── PostsViewModel.kt                                (new)
│           └── PostsScreen.kt                                   (new)
gradle/libs.versions.toml                                        (edited)
```

---

## gradle/libs.versions.toml (edited)

```toml
[versions]
agp = "9.1.0-rc01"
coreKtx = "1.18.0"
junit = "4.13.2"
junitVersion = "1.3.0"
espressoCore = "3.7.0"
lifecycleRuntimeKtx = "2.10.0"
activityCompose = "1.13.0"
kotlin = "2.2.10"
composeBom = "2024.09.00"
retrofit = "3.0.0"
okhttp = "4.12.0"
lifecycleViewmodelCompose = "2.10.0"

[libraries]
androidx-core-ktx = { group = "androidx.core", name = "core-ktx", version.ref = "coreKtx" }
junit = { group = "junit", name = "junit", version.ref = "junit" }
androidx-junit = { group = "androidx.test.ext", name = "junit", version.ref = "junitVersion" }
androidx-espresso-core = { group = "androidx.test.espresso", name = "espresso-core", version.ref = "espressoCore" }
androidx-lifecycle-runtime-ktx = { group = "androidx.lifecycle", name = "lifecycle-runtime-ktx", version.ref = "lifecycleRuntimeKtx" }
androidx-lifecycle-viewmodel-compose = { group = "androidx.lifecycle", name = "lifecycle-viewmodel-compose", version.ref = "lifecycleViewmodelCompose" }
androidx-lifecycle-runtime-compose = { group = "androidx.lifecycle", name = "lifecycle-runtime-compose", version.ref = "lifecycleViewmodelCompose" }
androidx-activity-compose = { group = "androidx.activity", name = "activity-compose", version.ref = "activityCompose" }
retrofit-core = { group = "com.squareup.retrofit2", name = "retrofit", version.ref = "retrofit" }
retrofit-converter-gson = { group = "com.squareup.retrofit2", name = "converter-gson", version.ref = "retrofit" }
okhttp-logging-interceptor = { group = "com.squareup.okhttp3", name = "logging-interceptor", version.ref = "okhttp" }
androidx-compose-bom = { group = "androidx.compose", name = "compose-bom", version.ref = "composeBom" }
androidx-compose-ui = { group = "androidx.compose.ui", name = "ui" }
androidx-compose-ui-graphics = { group = "androidx.compose.ui", name = "ui-graphics" }
androidx-compose-ui-tooling = { group = "androidx.compose.ui", name = "ui-tooling" }
androidx-compose-ui-tooling-preview = { group = "androidx.compose.ui", name = "ui-tooling-preview" }
androidx-compose-ui-test-manifest = { group = "androidx.compose.ui", name = "ui-test-manifest" }
androidx-compose-ui-test-junit4 = { group = "androidx.compose.ui", name = "ui-test-junit4" }
androidx-compose-material3 = { group = "androidx.compose.material3", name = "material3" }

[plugins]
android-application = { id = "com.android.application", version.ref = "agp" }
kotlin-compose = { id = "org.jetbrains.kotlin.plugin.compose", version.ref = "kotlin" }
```

---

## app/build.gradle.kts (edited)

```kotlin
plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "com.example.insolescansandbox"
    compileSdk {
        version = release(36) {
            minorApiLevel = 1
        }
    }

    defaultConfig {
        applicationId = "com.example.insolescansandbox"
        minSdk = 24
        targetSdk = 36
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        compose = true
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.activity.compose)
    implementation(libs.retrofit.core)
    implementation(libs.retrofit.converter.gson)
    implementation(libs.okhttp.logging.interceptor)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    debugImplementation(libs.androidx.compose.ui.tooling)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}
```

---

## app/src/main/AndroidManifest.xml (edited — added INTERNET permission)

```xml
<?xml version="1.0" encoding="utf-8"?>
<manifest xmlns:android="http://schemas.android.com/apk/res/android"
    xmlns:tools="http://schemas.android.com/tools">

    <uses-permission android:name="android.permission.INTERNET" />

    <application
        android:allowBackup="true"
        android:dataExtractionRules="@xml/data_extraction_rules"
        android:fullBackupContent="@xml/backup_rules"
        android:icon="@mipmap/ic_launcher"
        android:label="@string/app_name"
        android:roundIcon="@mipmap/ic_launcher_round"
        android:supportsRtl="true"
        android:theme="@style/Theme.InsoleScanSandbox">
        <activity
            android:name=".MainActivity"
            android:exported="true"
            android:label="@string/app_name"
            android:theme="@style/Theme.InsoleScanSandbox">
            <intent-filter>
                <action android:name="android.intent.action.MAIN" />

                <category android:name="android.intent.category.LAUNCHER" />
            </intent-filter>
        </activity>
    </application>

</manifest>
```

---

## Layer 1 — Data model

**`app/src/main/java/com/example/insolescansandbox/network/Post.kt`** (new)

Plain Kotlin `data class` matching the JSON shape `{userId, id, title, body}` —
equivalent of a DTO/record you'd deserialize a Spring response into.

```kotlin
package com.example.insolescansandbox.network

data class Post(
    val userId: Int,
    val id: Int,
    val title: String,
    val body: String
)
```

---

## Layer 2 — Retrofit interface

**`app/src/main/java/com/example/insolescansandbox/network/ApiService.kt`** (new)

The `FeignClient`-equivalent: declare the HTTP call as a method signature,
Retrofit generates the implementation at runtime. `suspend` makes it a
coroutine call — no blocking thread, no callbacks.

```kotlin
package com.example.insolescansandbox.network

import retrofit2.http.GET

interface ApiService {
    @GET("posts")
    suspend fun getPosts(): List<Post>
}
```

---

## Layer 3 — Client builder

**`app/src/main/java/com/example/insolescansandbox/network/RetrofitClient.kt`** (new)

Equivalent of a `@Configuration` class building a `RestTemplate`/`WebClient`
bean: base URL, JSON converter, and a logging interceptor so raw
requests/responses show up in Logcat while learning.

```kotlin
package com.example.insolescansandbox.network

import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory

object RetrofitClient {

    private val loggingInterceptor = HttpLoggingInterceptor().apply {
        level = HttpLoggingInterceptor.Level.BODY
    }

    private val okHttpClient = OkHttpClient.Builder()
        .addInterceptor(loggingInterceptor)
        .build()

    val apiService: ApiService = Retrofit.Builder()
        .baseUrl("https://jsonplaceholder.typicode.com/")
        .client(okHttpClient)
        .addConverterFactory(GsonConverterFactory.create())
        .build()
        .create(ApiService::class.java)
}
```

---

## Layer 4 — Repository

**`app/src/main/java/com/example/insolescansandbox/network/PostRepository.kt`** (new)

Thin wrapper around the API service. This indirection is what lets you swap in
a fake/test double later, or add caching, without touching the ViewModel.

```kotlin
package com.example.insolescansandbox.network

class PostRepository(
    private val apiService: ApiService = RetrofitClient.apiService
) {
    suspend fun fetchPosts(): List<Post> = apiService.getPosts()
}
```

---

## Layer 5 — ViewModel

**`app/src/main/java/com/example/insolescansandbox/ui/PostsViewModel.kt`** (new)

Holds UI state and survives rotation. `PostsUiState` is a `sealed interface` —
forces the UI to handle every case (loading/success/error) exhaustively.

> Note: `catch (e: Exception)` here is broad for readability. In production
> code you'd typically rethrow `CancellationException` first, so cancelling a
> request (e.g. leaving the screen mid-call) isn't mistaken for a network
> error.

```kotlin
package com.example.insolescansandbox.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.insolescansandbox.network.Post
import com.example.insolescansandbox.network.PostRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed interface PostsUiState {
    data object Loading : PostsUiState
    data class Success(val posts: List<Post>) : PostsUiState
    data class Error(val message: String) : PostsUiState
}

class PostsViewModel(
    private val repository: PostRepository = PostRepository()
) : ViewModel() {

    private val _uiState = MutableStateFlow<PostsUiState>(PostsUiState.Loading)
    val uiState: StateFlow<PostsUiState> = _uiState.asStateFlow()

    init {
        loadPosts()
    }

    fun loadPosts() {
        viewModelScope.launch {
            _uiState.value = PostsUiState.Loading
            _uiState.value = try {
                PostsUiState.Success(repository.fetchPosts())
            } catch (e: Exception) {
                PostsUiState.Error(e.message ?: "Unknown error")
            }
        }
    }
}
```

---

## Layer 6 — UI

**`app/src/main/java/com/example/insolescansandbox/ui/PostsScreen.kt`** (new)

Observes `uiState` and renders whichever branch is active — no business
logic here, just "given this state, draw this."

```kotlin
package com.example.insolescansandbox.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel

@Composable
fun PostsScreen(
    modifier: Modifier = Modifier,
    viewModel: PostsViewModel = viewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        when (val state = uiState) {
            is PostsUiState.Loading -> CircularProgressIndicator()

            is PostsUiState.Error -> Text("Failed to load posts: ${state.message}")

            is PostsUiState.Success -> LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                items(state.posts) { post ->
                    PostRow(title = post.title, body = post.body)
                }
            }
        }
    }
}

@Composable
private fun PostRow(title: String, body: String) {
    Box(modifier = Modifier.padding(16.dp)) {
        Column {
            Text(text = title, style = MaterialTheme.typography.titleMedium)
            Text(text = body, style = MaterialTheme.typography.bodyMedium)
        }
    }
}
```

---

## MainActivity.kt (edited)

Wires `PostsScreen` in as the app's root content, replacing the template's
`Greeting` composable (removed as dead code).

```kotlin
package com.example.insolescansandbox

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.ui.Modifier
import com.example.insolescansandbox.ui.PostsScreen
import com.example.insolescansandbox.ui.theme.InsoleScanSandboxTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            InsoleScanSandboxTheme {
                Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
                    PostsScreen(modifier = Modifier.padding(innerPadding))
                }
            }
        }
    }
}
```

---

## Gotchas hit while building this

1. **`checkDebugAarMetadata` build failure before any code was written** — the
   fresh Android Studio template pinned `androidx.core:core-ktx:1.19.0` and
   `androidx.lifecycle:lifecycle-runtime-compose:2.11.0`, both of which
   require compiling against API 37 + a stable AGP 9.1.0. The project's
   `compileSdk` was 36.1 and only SDK platform 36 was installed. Fixed by
   pinning `coreKtx = "1.18.0"` and `lifecycleRuntimeKtx = "2.10.0"` in
   `libs.versions.toml`.
2. **`Type 'State<PostsUiState>' has no method 'getValue'`** — the `by`
   delegate syntax on Compose `State` needs
   `import androidx.compose.runtime.getValue` explicitly; it's easy to miss
   since `remember { mutableStateOf(...) }` examples often already have it
   imported for other reasons.

---

## Next step

Swap `PostRepository()`'s hardcoded default constructor value for real
constructor injection, so a fake repository can be passed in during unit
tests without touching the network.
