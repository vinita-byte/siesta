package com.example.data

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Dao
interface PostDao {
    @Query("SELECT * FROM posts ORDER BY timestamp DESC")
    fun getAllPosts(): Flow<List<PostEntity>>

    @Query("SELECT * FROM posts WHERE id = :id")
    suspend fun getPostById(id: String): PostEntity?

    @Query("SELECT * FROM posts WHERE id = :id")
    fun getPostByIdFlow(id: String): Flow<PostEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPost(post: PostEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPosts(posts: List<PostEntity>)

    @Query("DELETE FROM posts WHERE id = :id")
    suspend fun deletePostById(id: String)

    @Query("SELECT * FROM posts WHERE (title LIKE '%' || :query || '%' OR text LIKE '%' || :query || '%') AND (:category = 'All' OR category = :category) AND (:source = 'All' OR (:source = 'AI' AND isAiGenerated = 1) OR (:source = 'Human' AND isAiGenerated = 0)) ORDER BY timestamp DESC")
    fun searchFilteredPosts(query: String, category: String, source: String): Flow<List<PostEntity>>

    @Query("SELECT COUNT(*) FROM posts WHERE authorEmail = :email")
    fun getPostCountForAuthor(email: String): Flow<Int>

    @Query("SELECT SUM(likeCount) FROM posts WHERE authorEmail = :email")
    fun getTotalLikesForAuthor(email: String): Flow<Int?>

    @Query("SELECT SUM(repostCount) FROM posts WHERE authorEmail = :email")
    fun getTotalRepostsForAuthor(email: String): Flow<Int?>

    @Query("SELECT SUM(viewCount) FROM posts WHERE authorEmail = :email")
    fun getTotalViewsForAuthor(email: String): Flow<Int?>
}

@Dao
interface CommentDao {
    @Query("SELECT * FROM comments WHERE postId = :postId ORDER BY timestamp ASC")
    fun getCommentsForPost(postId: String): Flow<List<CommentEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertComment(comment: CommentEntity)

    @Query("DELETE FROM comments WHERE id = :id")
    suspend fun deleteComment(id: String)
}

@Dao
interface NotificationDao {
    @Query("SELECT * FROM notifications ORDER BY timestamp DESC")
    fun getAllNotifications(): Flow<List<NotificationEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertNotification(notification: NotificationEntity)

    @Query("UPDATE notifications SET isRead = 1 WHERE id = :id")
    suspend fun markAsRead(id: String)

    @Query("UPDATE notifications SET isRead = 1")
    suspend fun markAllAsRead()
}

@Dao
interface UserProfileDao {
    @Query("SELECT * FROM user_profile LIMIT 1")
    fun getActiveProfileFlow(): Flow<UserProfileEntity?>

    @Query("SELECT * FROM user_profile LIMIT 1")
    suspend fun getActiveProfile(): UserProfileEntity?

    @Query("SELECT * FROM user_profile WHERE email = :email")
    suspend fun getProfileByEmail(email: String): UserProfileEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertProfile(profile: UserProfileEntity)

    @Query("DELETE FROM user_profile")
    suspend fun clearProfiles()
}
