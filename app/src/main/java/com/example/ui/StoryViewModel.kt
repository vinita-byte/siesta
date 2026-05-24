package com.example.ui

import android.app.Application
import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AppDatabase
import com.example.data.CommentEntity
import com.example.data.NotificationEntity
import com.example.data.PostEntity
import com.example.data.Repository
import com.example.data.UserProfileEntity
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class StoryViewModel(application: Application) : AndroidViewModel(application) {

    private val db = AppDatabase.getDatabase(application)
    private val repository = Repository(application, db)

    // Dark theme override state: null means system default, true means force dark, false means force light
    val themeOverride = MutableStateFlow<Boolean?>(null)

    // Auth Flows
    val activeProfile: StateFlow<UserProfileEntity?> = repository.activeProfileFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val emailInput = mutableStateOf("")
    val nameInput = mutableStateOf("")
    val bioInput = mutableStateOf("")
    
    val verificationCodeInput = mutableStateOf("")
    val isVerifying = mutableStateOf(false)
    val isLoggingIn = mutableStateOf(false)
    val authError = mutableStateOf<String?>(null)

    // Filter controls
    val searchQuery = MutableStateFlow("")
    val selectedCategory = MutableStateFlow("All")
    val selectedSource = MutableStateFlow("All") // "All", "AI", "Human"

    // Unified Post Listing Flow
    val posts: StateFlow<List<PostEntity>> = combine(
        searchQuery,
        selectedCategory,
        selectedSource
    ) { query, category, source ->
        Triple(query, category, source)
    }.flatMapLatest { (q, cat, src) ->
        repository.searchPosts(q, cat, src)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Notifications
    val notifications: StateFlow<List<NotificationEntity>> = repository.notificationsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Create story state
    val mTitle = mutableStateOf("")
    val mText = mutableStateOf("")
    val mImageUrl = mutableStateOf("")
    val mCategory = mutableStateOf("Sci-Fi")
    val mIsAi = mutableStateOf(false)
    val aiPrompt = mutableStateOf("")
    val isGenerating = mutableStateOf(false)
    val isPosting = mutableStateOf(false)

    // Categories
    val categories = listOf("All", "Sci-Fi", "Drama", "Poetry", "Mystery", "Romance")

    // Active analytics flows (dynamically recalculates based on logged in user)
    val authorEmailFlow = activeProfile.map { it?.email ?: "guest@example.com" }

    val postCount: StateFlow<Int> = authorEmailFlow.flatMapLatest { email ->
        repository.getPostCount(email)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val totalLikes: StateFlow<Int> = authorEmailFlow.flatMapLatest { email ->
        repository.getTotalLikes(email).map { it ?: 0 }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val totalReposts: StateFlow<Int> = authorEmailFlow.flatMapLatest { email ->
        repository.getTotalReposts(email).map { it ?: 0 }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val totalViews: StateFlow<Int> = authorEmailFlow.flatMapLatest { email ->
        repository.getTotalViews(email).map { it ?: 0 }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    init {
        // Kickstart seed data & continuous live reaction system
        viewModelScope.launch {
            repository.seedDatabaseIfEmpty()
            // Periodic engagement updates over time
            while (isActive) {
                delay(30000) // every 30 seconds
                repository.simulateLiveActivity()
            }
        }
    }

    // Toggle theme Override
    fun toggleTheme() {
        themeOverride.value = when (themeOverride.value) {
            true -> false
            false -> null
            null -> true
        }
    }

    // Interactive Trigger to test simulator instantly
    fun forceSimulatorImpact() {
        viewModelScope.launch {
            repository.simulateLiveActivity()
        }
    }

    // Authenticate
    fun startProfileSignup() {
        if (emailInput.value.isBlank() || nameInput.value.isBlank()) {
            authError.value = "Email and Name cannot be empty"
            return
        }
        if (!android.util.Patterns.EMAIL_ADDRESS.matcher(emailInput.value).matches()) {
            authError.value = "Please enter a valid email address"
            return
        }
        
        authError.value = null
        isLoggingIn.value = true
        
        viewModelScope.launch {
            repository.insertProfile(
                email = emailInput.value.trim(),
                name = nameInput.value.trim(),
                bio = bioInput.value.trim()
            )
            isLoggingIn.value = false
            isVerifying.value = true
        }
    }

    fun submitPinCode() {
        if (verificationCodeInput.value.length < 4) {
            authError.value = "Pin must be 6 digits"
            return
        }
        authError.value = null
        
        viewModelScope.launch {
            val success = repository.verifyEmailCode(verificationCodeInput.value.trim())
            if (success) {
                isVerifying.value = false
                verificationCodeInput.value = ""
                // Reset inputs
                emailInput.value = ""
                nameInput.value = ""
                bioInput.value = ""
            } else {
                authError.value = "Invalid confirmation code. Try again."
            }
        }
    }

    fun handleLogout() {
        viewModelScope.launch {
            repository.logout()
            isVerifying.value = false
            emailInput.value = ""
            nameInput.value = ""
            bioInput.value = ""
        }
    }

    fun getComments(postId: String): Flow<List<CommentEntity>> {
        return repository.getCommentsForPost(postId)
    }

    fun toggleLike(postId: String) {
        viewModelScope.launch {
            repository.likePost(postId)
        }
    }

    fun toggleRepost(postId: String) {
        viewModelScope.launch {
            repository.repostPost(postId)
        }
    }

    fun postComment(postId: String, text: String) {
        if (text.isBlank()) return
        viewModelScope.launch {
            repository.addComment(postId, text)
        }
    }

    // AI narrative compilation
    fun executeAiStoryGen() {
        if (aiPrompt.value.isBlank()) return
        isGenerating.value = true
        viewModelScope.launch {
            val contentResult = repository.generateStoryWithAI(aiPrompt.value)
            mText.value = contentResult
            mIsAi.value = true
            isGenerating.value = false
        }
    }

    // Submit post
    fun publishCreatedStory(onSuccess: () -> Unit) {
        if (mTitle.value.isBlank() || mText.value.isBlank()) return
        isPosting.value = true
        viewModelScope.launch {
            // Pick a beautiful themed image URL if empty
            val imgUrl = if (mImageUrl.value.isBlank()) {
                val themeImages = mapOf(
                    "Sci-Fi" to "https://images.unsplash.com/photo-1451187580459-43490279c0fa?w=800&q=80",
                    "Mystery" to "https://images.unsplash.com/photo-1509248961158-e54f6934749c?w=800&q=80",
                    "Poetry" to "https://images.unsplash.com/photo-1516414447565-b14be0adf13e?w=800&q=80",
                    "Drama" to "https://images.unsplash.com/photo-1485846234645-a62644f84728?w=800&q=80",
                    "Romance" to "https://images.unsplash.com/photo-1518199266791-5375a83190b7?w=800&q=80"
                )
                themeImages[mCategory.value] ?: "https://images.unsplash.com/photo-1519751138087-5bf79df62d5b?w=800&q=80"
            } else {
                mImageUrl.value.trim()
            }

            repository.createPost(
                title = mTitle.value.trim(),
                text = mText.value.trim(),
                imageUrl = imgUrl,
                isAi = mIsAi.value,
                isImageAi = mIsAi.value, // Match story source or keep configurable
                category = mCategory.value
            )

            // Reset compose variables
            mTitle.value = ""
            mText.value = ""
            mImageUrl.value = ""
            aiPrompt.value = ""
            mIsAi.value = false
            isPosting.value = false
            onSuccess()
        }
    }
}
