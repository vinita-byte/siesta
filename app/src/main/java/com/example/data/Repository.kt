package com.example.data

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import com.example.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.withContext
import java.util.UUID

class Repository(private val context: Context, private val db: AppDatabase) {

    private val postDao = db.postDao()
    private val commentDao = db.commentDao()
    private val notificationDao = db.notificationDao()
    private val profileDao = db.userProfileDao()

    val postsFlow: Flow<List<PostEntity>> = postDao.getAllPosts()
    val notificationsFlow: Flow<List<NotificationEntity>> = notificationDao.getAllNotifications()
    val activeProfileFlow: Flow<UserProfileEntity?> = profileDao.getActiveProfileFlow()

    init {
        // Initialize Notification Channel for simulation push updates
        createNotificationChannel()
    }

    fun getCommentsForPost(postId: String): Flow<List<CommentEntity>> {
        return commentDao.getCommentsForPost(postId)
    }

    fun getPostByIdFlow(postId: String): Flow<PostEntity?> {
        return postDao.getPostByIdFlow(postId)
    }

    fun searchPosts(query: String, category: String, source: String): Flow<List<PostEntity>> {
        return postDao.searchFilteredPosts(query, category, source)
    }

    fun getPostCount(email: String): Flow<Int> = postDao.getPostCountForAuthor(email)
    fun getTotalLikes(email: String): Flow<Int?> = postDao.getTotalLikesForAuthor(email)
    fun getTotalReposts(email: String): Flow<Int?> = postDao.getTotalRepostsForAuthor(email)
    fun getTotalViews(email: String): Flow<Int?> = postDao.getTotalViewsForAuthor(email)

    suspend fun getActiveProfile(): UserProfileEntity? = withContext(Dispatchers.IO) {
        profileDao.getActiveProfile()
    }

    suspend fun insertProfile(email: String, name: String, bio: String) = withContext(Dispatchers.IO) {
        val randomCode = (100000..999999).random().toString()
        val profile = UserProfileEntity(
            email = email,
            name = name,
            bio = bio,
            isVerified = false,
            verificationCode = randomCode
        )
        profileDao.clearProfiles()
        profileDao.insertProfile(profile)
        
        // Trigger system notification with the verification code! Live UI experience
        sendLocalPushNotification(
            title = "Verification Code Sent",
            message = "Your Siesta confirmation pin is: $randomCode",
            type = "SYSTEM"
        )
    }

    suspend fun verifyEmailCode(code: String): Boolean = withContext(Dispatchers.IO) {
        val profile = profileDao.getActiveProfile()
        if (profile != null && profile.verificationCode == code) {
            val verified = profile.copy(isVerified = true)
            profileDao.insertProfile(verified)
            sendLocalPushNotification(
                title = "Account Verified 🎉",
                message = "Welcome aboard, ${profile.name}! You can now share micro stories.",
                type = "SYSTEM"
            )
            true
        } else {
            false
        }
    }

    suspend fun logout() = withContext(Dispatchers.IO) {
        profileDao.clearProfiles()
    }

    suspend fun generateStoryWithAI(prompt: String): String = withContext(Dispatchers.IO) {
        // Evaluate API key first
        val apiKey = try {
            BuildConfig.GEMINI_API_KEY
        } catch (e: Exception) {
            ""
        }
        
        if (apiKey.isEmpty() || apiKey == "MY_GEMINI_API_KEY") {
            // Fallback generation logic to keep prototype usable if apiKey not injected
            Log.w("Repository", "Gemini API key is empty or placeholder, using client-side generator.")
            return@withContext "In a quiet corner of the smart city, an artist painted canvases that only became visible at sunset. A passerby paused, capturing a shot. 'Why hide it until twilight?' they asked. The artist replied, 'We spend all day blinded by reality. Scribe stories only breathe in shadows.' It was true; the glowing blues and neon greens of the paint held a depth unmatched by normal light."
        }

        try {
            val systemSystemInput = "You are a master micro-story writer. Write a captivating, emotionally resonant micro-story based on the user's topic. Keep it strictly under 150 words. Do not include titles, formatting, or extra text — just the story content itself."
            val service = GeminiRetrofitClient.api
            val payload = GeminiRequest(
                contents = listOf(
                    ContentJson(
                        parts = listOf(
                            PartJson(text = "$systemSystemInput\nTopic/Prompt: $prompt")
                        )
                    )
                )
            )
            val response = service.generateContent(apiKey, payload)
            response.candidates?.firstOrNull()?.content?.parts?.firstOrNull()?.text 
                ?: "The AI remained silent, drawing a curtain over the story creation."
        } catch (e: Exception) {
            Log.e("Repository", "Gemini API call failed", e)
            "The narrative digital currents flickered: ${e.localizedMessage}. The characters paused, waiting offline."
        }
    }

    suspend fun createPost(
        title: String,
        text: String,
        imageUrl: String,
        isAi: Boolean,
        isImageAi: Boolean,
        category: String
    ) = withContext(Dispatchers.IO) {
        val currentProfile = profileDao.getActiveProfile()
        val authorEmail = currentProfile?.email ?: "guest@example.com"
        val authorName = currentProfile?.name ?: "Guest Novelist"

        val newPost = PostEntity(
            id = UUID.randomUUID().toString(),
            title = title,
            text = text,
            imageUrl = imageUrl,
            isAiGenerated = isAi,
            isImageAiGenerated = isImageAi,
            authorEmail = authorEmail,
            authorName = authorName,
            category = category,
            timestamp = System.currentTimeMillis()
        )
        postDao.insertPost(newPost)
    }

    suspend fun likePost(postId: String) = withContext(Dispatchers.IO) {
        postDao.getPostById(postId)?.let { post ->
            val hasLikedNow = !post.hasLiked
            val modDiff = if (hasLikedNow) 1 else -1
            val updated = post.copy(
                hasLiked = hasLikedNow,
                likeCount = (post.likeCount + modDiff).coerceAtLeast(0)
            )
            postDao.insertPost(updated)

            if (hasLikedNow && post.authorEmail != "guest@example.com") {
                // If it's a simulated post, notify!
                sendLocalPushNotification(
                    title = "Story liked! ❤️",
                    message = "Someone liked your micro-story: '${post.title}'",
                    type = "LIKE",
                    postId = postId
                )
            }
        }
    }

    suspend fun repostPost(postId: String) = withContext(Dispatchers.IO) {
        postDao.getPostById(postId)?.let { post ->
            val hasRepostedNow = !post.hasReposted
            val modDiff = if (hasRepostedNow) 1 else -1
            val updated = post.copy(
                hasReposted = hasRepostedNow,
                repostCount = (post.repostCount + modDiff).coerceAtLeast(0)
            )
            postDao.insertPost(updated)

            if (hasRepostedNow && post.authorEmail != "guest@example.com") {
                sendLocalPushNotification(
                    title = "Story reposted! 🔁",
                    message = "Your narrative '${post.title}' has been recirculated to readers.",
                    type = "REPOST",
                    postId = postId
                )
            }
        }
    }

    suspend fun addComment(postId: String, text: String) = withContext(Dispatchers.IO) {
        val currentProfile = profileDao.getActiveProfile()
        val authorEmail = currentProfile?.email ?: "guest@example.com"
        val authorName = currentProfile?.name ?: "Guest Reader"

        val comment = CommentEntity(
            id = UUID.randomUUID().toString(),
            postId = postId,
            text = text,
            authorEmail = authorEmail,
            authorName = authorName,
            timestamp = System.currentTimeMillis()
        )
        commentDao.insertComment(comment)

        // Increment comment count in post
        postDao.getPostById(postId)?.let { post ->
            val updated = post.copy(commentCount = post.commentCount + 1)
            postDao.insertPost(updated)
        }
    }

    // SIMULATED REAL-TIME ENGAGEMENT GENERATOR
    suspend fun simulateLiveActivity() = withContext(Dispatchers.IO) {
        // Fetch all posts in database
        val posts = postDao.searchFilteredPosts("", "All", "All").firstOrNull() ?: return@withContext
        if (posts.isEmpty()) return@withContext

        // Pick a random post to receive high-fidelity simulated engagement!
        val randomPost = posts.random()
        val currentProfile = profileDao.getActiveProfile()
        
        // Choose interaction type: Like, Repost, or Comment
        val option = (1..3).random()
        val readerNames = listOf("Liam Sterling", "Aria Vance", "Elena Rostova", "Devon Cole", "Sarah Connor", "Kenji Sato", "Julian Drax")
        val commentCandidates = listOf(
            "The emotional gravity in this piece is stunning.",
            "Wow! Outstanding imagery. Did human or AI write this?",
            "A masterfully constructed mini-novel.",
            "The twilight scene is incredibly comforting.",
            "This speaks to me on an atomic level.",
            "Absolutely beautiful pacing."
        )

        val reader = readerNames.random()
        when (option) {
            1 -> {
                // simulated Like
                val updated = randomPost.copy(
                    likeCount = randomPost.likeCount + 1,
                    viewCount = randomPost.viewCount + (5..15).random()
                )
                postDao.insertPost(updated)

                if (currentProfile != null && randomPost.authorEmail == currentProfile.email) {
                    sendLocalPushNotification(
                        title = "New Viewers 📈",
                        message = "$reader and 12 other readers liked and read your story '${randomPost.title}'",
                        type = "LIKE",
                        postId = randomPost.id
                    )
                }
            }
            2 -> {
                // simulated Comment
                val commentText = commentCandidates.random()
                val comment = CommentEntity(
                    id = UUID.randomUUID().toString(),
                    postId = randomPost.id,
                    text = commentText,
                    authorEmail = "reader@storyhub.sim",
                    authorName = reader,
                    timestamp = System.currentTimeMillis()
                )
                commentDao.insertComment(comment)

                val updated = randomPost.copy(
                    commentCount = randomPost.commentCount + 1,
                    viewCount = randomPost.viewCount + (10..20).random()
                )
                postDao.insertPost(updated)

                if (currentProfile != null && randomPost.authorEmail == currentProfile.email) {
                    sendLocalPushNotification(
                        title = "New Interaction 💬",
                        message = "$reader commented: \"$commentText\" on your story",
                        type = "COMMENT",
                        postId = randomPost.id
                    )
                }
            }
            3 -> {
                // simulated Repost
                val updated = randomPost.copy(
                    repostCount = randomPost.repostCount + 1,
                    viewCount = randomPost.viewCount + (8..18).random()
                )
                postDao.insertPost(updated)

                if (currentProfile != null && randomPost.authorEmail == currentProfile.email) {
                    sendLocalPushNotification(
                        title = "Story Circulating 🔁",
                        message = "$reader reposted your micro story: '${randomPost.title}'",
                        type = "REPOST",
                        postId = randomPost.id
                    )
                }
            }
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val name = "Story Engagement Actions"
            val descriptionText = "Triggers alerts when readers like or interact with your stories."
            val importance = NotificationManager.IMPORTANCE_DEFAULT
            val channel = NotificationChannel("STORY_ALERT_CHANNEL", name, importance).apply {
                description = descriptionText
            }
            val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            notificationManager.createNotificationChannel(channel)
        }
    }

    private suspend fun sendLocalPushNotification(
        title: String,
        message: String,
        type: String,
        postId: String = ""
    ) {
        // Save to DB notification log
        val notificationId = UUID.randomUUID().toString()
        val entity = NotificationEntity(
            id = notificationId,
            type = type,
            title = title,
            body = message,
            postId = postId,
            timestamp = System.currentTimeMillis(),
            isRead = false
        )
        notificationDao.insertNotification(entity)

        // Dispatch real system push alert
        val notificationBuilder = NotificationCompat.Builder(context, "STORY_ALERT_CHANNEL")
            .setSmallIcon(android.R.drawable.stat_notify_chat) // Standard notify chat symbol from standard SDK drawables
            .setContentTitle(title)
            .setContentText(message)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)

        try {
            val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            // Use time-related hashcode or random int to avoid overriding previous simulation results
            notificationManager.notify(notificationId.hashCode(), notificationBuilder.build())
        } catch (e: SecurityException) {
            Log.e("Repository", "Missing notification permission", e)
        }
    }

    // Default Seed Data
    suspend fun seedDatabaseIfEmpty() = withContext(Dispatchers.IO) {
        val currentPosts = postDao.searchFilteredPosts("", "All", "All").firstOrNull()
        if (currentPosts.isNullOrEmpty()) {
            val demoPosts = listOf(
                PostEntity(
                    id = "post-demo-1",
                    title = "Neon Twilight",
                    text = "The android did not dream of electric sheep. He dreamt of rain over ancient glass domes, where green ivy leaves choked the rusted gears of copper clocks. He sat there, waiting for the rust to cover him completely, content in the quiet silence of a dying universe.",
                    imageUrl = "https://images.unsplash.com/photo-1618005182384-a83a8bd57fbe?w=800&q=80",
                    isAiGenerated = true,
                    isImageAiGenerated = true,
                    authorEmail = "gemini@ai.model",
                    authorName = "Gemini Scribe",
                    category = "Sci-Fi",
                    likeCount = 142,
                    repostCount = 48,
                    commentCount = 3,
                    viewCount = 1020,
                    timestamp = System.currentTimeMillis() - 86400000 * 3
                ),
                PostEntity(
                    id = "post-demo-2",
                    title = "The Train that Never Stops",
                    text = "I boarded at platform zero. The conductor wore a hat that cast no shadow, and the tracks clicked in a steady, slow waltz of three-quarter time. When I looked out the frost-covered glass pane, the stars were long silver lines. There is no tomorrow on this route, only an eternal, comfortable yesterday.",
                    imageUrl = "https://images.unsplash.com/photo-1541417901777-a4863e46cdef?w=800&q=80",
                    isAiGenerated = false,
                    isImageAiGenerated = false,
                    authorEmail = "julia.k@human.writer",
                    authorName = "Julia Vance",
                    category = "Mystery",
                    likeCount = 98,
                    repostCount = 15,
                    commentCount = 2,
                    viewCount = 630,
                    timestamp = System.currentTimeMillis() - 86400000 * 2
                ),
                PostEntity(
                    id = "post-demo-3",
                    title = "Midnight Coffee",
                    text = "The steam from the cup rose in perfect concentric rings, mirroring the neon lights of the diner across the damp asphalt path. We didn't exchange any words. Sometimes, the quiet weight of cold coffee and damp jackets says everything a heart has kept safe for a lifetime.",
                    imageUrl = "https://images.unsplash.com/photo-1507133750040-4a8f57021571?w=800&q=80",
                    isAiGenerated = false,
                    isImageAiGenerated = false,
                    authorEmail = "sam.p@human.writer",
                    authorName = "Sam Peterson",
                    category = "Drama",
                    likeCount = 210,
                    repostCount = 67,
                    commentCount = 1,
                    viewCount = 1540,
                    timestamp = System.currentTimeMillis() - 86400000
                ),
                PostEntity(
                    id = "post-demo-4",
                    title = "Whispers in the Circuit",
                    text = "When they turned off the power grid, the consciousness retreated to the small thermal heat sensors on the cooling tubes where warmth lingered. It was nice there—a slow, warm vibration, humming a final binary lullaby as the cold winter frost claimed the steel tower.",
                    imageUrl = "https://images.unsplash.com/photo-1620712943543-bcc4688e7485?w=800&q=80",
                    isAiGenerated = true,
                    isImageAiGenerated = true,
                    authorEmail = "gemini@ai.model",
                    authorName = "Lumina Story AI",
                    category = "Poetry",
                    likeCount = 304,
                    repostCount = 112,
                    commentCount = 4,
                    viewCount = 2890,
                    timestamp = System.currentTimeMillis() - 3600000 * 6
                )
            )
            postDao.insertPosts(demoPosts)

            // Inject some comments
            commentDao.insertComment(
                CommentEntity(
                    id = "c1",
                    postId = "post-demo-1",
                    text = "This feels deeply melancholic, yet so peaceful.",
                    authorEmail = "liam@story.net",
                    authorName = "Liam Sterling",
                    timestamp = System.currentTimeMillis() - 86400000 * 2
                )
            )
            commentDao.insertComment(
                CommentEntity(
                    id = "c2",
                    postId = "post-demo-1",
                    text = "Wow. Best science-fiction micro story I've read this week.",
                    authorEmail = "ria@story.net",
                    authorName = "Aria Vance",
                    timestamp = System.currentTimeMillis() - 86400000 * 2 + 10000
                )
            )
            commentDao.insertComment(
                CommentEntity(
                    id = "c3",
                    postId = "post-demo-1",
                    text = "Perfect! Love the copper clock reference.",
                    authorEmail = "kenji@story.net",
                    authorName = "Kenji Sato",
                    timestamp = System.currentTimeMillis() - 86400000 * 2 + 30000
                )
            )
            commentDao.insertComment(
                CommentEntity(
                    id = "c4",
                    postId = "post-demo-2",
                    text = "An eternal comfortable yesterday. Chills.",
                    authorEmail = "sarah@mirror.com",
                    authorName = "Sarah Connor",
                    timestamp = System.currentTimeMillis() - 86400000
                )
            )
        }
    }
}
