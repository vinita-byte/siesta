package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "posts")
data class PostEntity(
    @PrimaryKey val id: String,
    val title: String,
    val text: String,
    val imageUrl: String, // Empty if no image
    val isAiGenerated: Boolean,
    val isImageAiGenerated: Boolean,
    val authorEmail: String,
    val authorName: String,
    val timestamp: Long = System.currentTimeMillis(),
    val likeCount: Int = 0,
    val repostCount: Int = 0,
    val commentCount: Int = 0,
    val hasLiked: Boolean = false,
    val hasReposted: Boolean = false,
    val category: String = "General",
    val viewCount: Int = 0
)

@Entity(tableName = "comments")
data class CommentEntity(
    @PrimaryKey val id: String,
    val postId: String,
    val text: String,
    val authorEmail: String,
    val authorName: String,
    val timestamp: Long = System.currentTimeMillis()
)

@Entity(tableName = "notifications")
data class NotificationEntity(
    @PrimaryKey val id: String,
    val type: String, // "LIKE", "COMMENT", "REPOST", "SYSTEM"
    val title: String,
    val body: String,
    val postId: String,
    val timestamp: Long = System.currentTimeMillis(),
    val isRead: Boolean = false
)

@Entity(tableName = "user_profile")
data class UserProfileEntity(
    @PrimaryKey val email: String,
    val name: String,
    val bio: String,
    val isVerified: Boolean = false,
    val verificationCode: String = "",
    val signupTimestamp: Long = System.currentTimeMillis()
)
