package com.example

import android.app.Application
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.example.data.*
import com.example.ui.StoryViewModel
import com.example.ui.theme.MyApplicationTheme
import kotlinx.coroutines.launch

// Custom Brutalist shadow utility for styling elements
fun Modifier.brutalBorder(
    color: Color = Color.Black,
    backgroundColor: Color? = null,
    borderWidth: Dp = 3.dp,
    shadowOffset: Dp = 6.dp,
    shadowColor: Color = Color.Black,
    cornerRadius: Dp = 0.dp
) = this.then(
    Modifier
        .drawBehind {
            // Draw solid offset shadow first
            if (shadowOffset > 0.dp) {
                val offsetPx = shadowOffset.toPx()
                val radiusPx = cornerRadius.toPx()
                if (radiusPx > 0f) {
                    drawRoundRect(
                        color = shadowColor,
                        topLeft = Offset(offsetPx, offsetPx),
                        size = this.size,
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(radiusPx, radiusPx)
                    )
                } else {
                    drawRect(
                        color = shadowColor,
                        topLeft = Offset(offsetPx, offsetPx),
                        size = this.size
                    )
                }
            }
            // Draw card background
            if (backgroundColor != null) {
                val radiusPx = cornerRadius.toPx()
                if (radiusPx > 0f) {
                    drawRoundRect(
                        color = backgroundColor,
                        topLeft = Offset.Zero,
                        size = this.size,
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(radiusPx, radiusPx)
                    )
                } else {
                    drawRect(
                        color = backgroundColor,
                        topLeft = Offset.Zero,
                        size = this.size
                    )
                }
            }
        }
        .border(
            width = borderWidth,
            color = color,
            shape = if (cornerRadius > 0.dp) RoundedCornerShape(cornerRadius) else RoundedCornerShape(0.dp)
        )
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val viewModel: StoryViewModel = viewModel()
            val themeOverride by viewModel.themeOverride.collectAsStateWithLifecycle()
            
            val isDark = when (themeOverride) {
                true -> true
                false -> false
                null -> isSystemInDarkTheme()
            }

            MyApplicationTheme(darkTheme = isDark, dynamicColor = false) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    SiestaAppContent(viewModel = viewModel, isDark = isDark)
                }
            }
        }
    }
}

enum class ActiveTab {
    NARRATIVES,
    ADD_STORY,
    ALERTS,
    PROFILE
}

@Composable
fun SiestaAppContent(viewModel: StoryViewModel, isDark: Boolean) {
    val coroutineScope = rememberCoroutineScope()
    var activeTab by remember { mutableStateOf(ActiveTab.NARRATIVES) }
    
    // Notifications system ticker/logs
    val notifications by viewModel.notifications.collectAsStateWithLifecycle()
    val activeProfile by viewModel.activeProfile.collectAsStateWithLifecycle()
    
    // In-app alert notification bar configuration
    val unreadAlerts = notifications.filter { !it.isRead }
    
    Scaffold(
        topBar = {
            SiestaTopBar(
                isDark = isDark,
                onThemeToggle = { viewModel.toggleTheme() },
                activeProfile = activeProfile,
                unreadCount = unreadAlerts.size,
                onAlertsClick = { activeTab = ActiveTab.ALERTS }
            )
        },
        bottomBar = {
            SiestaBottomBar(
                activeTab = activeTab,
                onTabSelect = { activeTab = it }
            )
        },
        modifier = Modifier.fillMaxSize()
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .padding(innerPadding)
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
        ) {
            // Live Real-Time Activity Marquee or alert Toast popup
            if (unreadAlerts.isNotEmpty()) {
                val latestAlert = unreadAlerts.first()
                InteractiveAlertBanner(
                    alert = latestAlert,
                    onDismiss = { viewModel.forceSimulatorImpact() } // Force another event trigger for high feedback!
                )
            }

            // Screen Switcher
            Box(modifier = Modifier.weight(1f)) {
                when (activeTab) {
                    ActiveTab.NARRATIVES -> NarrativesTab(viewModel = viewModel)
                    ActiveTab.ADD_STORY -> AddStoryTab(viewModel = viewModel, onPostSuccess = {
                        activeTab = ActiveTab.NARRATIVES
                    })
                    ActiveTab.ALERTS -> AlertsTab(viewModel = viewModel)
                    ActiveTab.PROFILE -> ProfileTab(viewModel = viewModel)
                }
            }
        }
    }
}

@Composable
fun SiestaTopBar(
    isDark: Boolean,
    onThemeToggle: () -> Unit,
    activeProfile: UserProfileEntity?,
    unreadCount: Int,
    onAlertsClick: () -> Unit
) {
    val context = LocalContext.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .background(if (isDark) Color(0xFF0F0F12) else Color(0xFFFFFDF6))
            .drawBehind {
                val strokeWidth = 4.dp.toPx()
                val y = size.height - strokeWidth / 2
                drawLine(
                    color = Color.Black,
                    start = Offset(0f, y),
                    end = Offset(size.width, y),
                    strokeWidth = strokeWidth
                )
            }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "SIESTA",
                    fontSize = 32.sp,
                    fontWeight = FontWeight.Black,
                    fontFamily = FontFamily.SansSerif,
                    color = if (isDark) Color(0xFFCCFF00) else Color(0xFF8A2BE2),
                    modifier = Modifier.testTag("app_brand_title")
                )
                Spacer(modifier = Modifier.width(6.dp))
                if (activeProfile?.isVerified == true) {
                    Box(
                        modifier = Modifier
                            .background(Color(0xFFCCFF00), shape = RoundedCornerShape(4.dp))
                            .border(1.5.dp, Color.Black, shape = RoundedCornerShape(4.dp))
                            .padding(vertical = 1.dp, horizontal = 4.dp)
                    ) {
                        Text(
                            text = "VERIFIED",
                            fontWeight = FontWeight.Black,
                            fontSize = 8.sp,
                            color = Color.Black,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }
            }
            Text(
                text = "MICRO STORY COMPILER & GALLERY",
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.SemiBold,
                color = if (isDark) Color.White.copy(0.7f) else Color.Black.copy(0.7f)
            )
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            // Unread Alert Indicator
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clickable(onClick = onAlertsClick)
                    .brutalBorder(
                        backgroundColor = if (unreadCount > 0) Color(0xFFFF007F) else Color.White,
                        shadowOffset = 3.dp,
                        cornerRadius = 0.dp
                    )
                    .wrapContentSize(Alignment.Center)
            ) {
                BadgedBox(
                    badge = {
                        if (unreadCount > 0) {
                            Badge(
                                containerColor = Color.Black,
                                contentColor = Color.White
                            ) {
                                Text(
                                    text = unreadCount.toString(),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 10.sp
                                )
                            }
                        }
                    }
                ) {
                    Icon(
                        imageVector = Icons.Default.Notifications,
                        contentDescription = "Notifications log",
                        tint = if (unreadCount > 0) Color.White else Color.Black
                    )
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            // Dark Mode toggle block
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clickable(onClick = onThemeToggle)
                    .brutalBorder(
                        backgroundColor = if (isDark) Color(0xFF00F0FF) else Color(0xFFFFF500),
                        shadowOffset = 3.dp,
                        cornerRadius = 0.dp
                    )
                    .wrapContentSize(Alignment.Center),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (isDark) Icons.Filled.Star else Icons.Outlined.Star,
                    contentDescription = "Cycle interface theme",
                    tint = Color.Black
                )
            }
        }
    }
}

@Composable
fun SiestaBottomBar(
    activeTab: ActiveTab,
    onTabSelect: (ActiveTab) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .background(Color.Black)
            .padding(10.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically
    ) {
        val menuItems = listOf(
            Triple(ActiveTab.NARRATIVES, Icons.Default.Home, "Stories"),
            Triple(ActiveTab.ADD_STORY, Icons.Default.Add, "Draft"),
            Triple(ActiveTab.ALERTS, Icons.Default.Notifications, "Buzz"),
            Triple(ActiveTab.PROFILE, Icons.Default.Person, "Metrics")
        )

        menuItems.forEach { (tab, icon, label) ->
            val isSelected = activeTab == tab
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clickable { onTabSelect(tab) }
                    .padding(vertical = 4.dp, horizontal = 2.dp)
                    .brutalBorder(
                        backgroundColor = if (isSelected) Color(0xFFCCFF00) else Color(0xFF1E1E24),
                        borderWidth = 2.dp,
                        shadowOffset = if (isSelected) 0.dp else 3.dp,
                        shadowColor = Color.Gray
                    )
                    .padding(vertical = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = icon,
                        contentDescription = label,
                        tint = if (isSelected) Color.Black else Color.White
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = label.uppercase(),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Black,
                        fontFamily = FontFamily.Monospace,
                        color = if (isSelected) Color.Black else Color.White
                    )
                }
            }
        }
    }
}

@Composable
fun InteractiveAlertBanner(alert: NotificationEntity, onDismiss: () -> Unit) {
    val containerColor = when (alert.type) {
        "LIKE" -> Color(0xFFFF007F)
        "COMMENT" -> Color(0xFF00F0FF)
        "REPOST" -> Color(0xFFFFF500)
        else -> Color(0xFFCCFF00)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color.Black)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .background(containerColor)
                .border(2.dp, Color.Black)
                .padding(horizontal = 8.dp, vertical = 2.dp)
        ) {
            Text(
                text = alert.type,
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Black,
                color = Color.Black
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = alert.title + ": " + alert.body,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Button(
            onClick = onDismiss,
            colors = ButtonDefaults.buttonColors(containerColor = containerColor),
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
            shape = RoundedCornerShape(4.dp),
            modifier = Modifier
                .height(26.dp)
                .border(1.5.dp, Color.Black, RoundedCornerShape(4.dp))
        ) {
            Text(
                text = "BUZZ LIVE",
                color = Color.Black,
                fontSize = 9.sp,
                fontWeight = FontWeight.Black
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NarrativesTab(viewModel: StoryViewModel) {
    val context = LocalContext.current
    val posts by viewModel.posts.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val selectedCategory by viewModel.selectedCategory.collectAsStateWithLifecycle()
    val selectedSource by viewModel.selectedSource.collectAsStateWithLifecycle()
    
    var viewTargetPost by remember { mutableStateOf<PostEntity?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        // Search Input
        TextField(
            value = searchQuery,
            onValueChange = { viewModel.searchQuery.value = it },
            placeholder = {
                Text(
                    text = "SEARCH MICRO STORIES...",
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    color = Color.Gray
                )
            },
            modifier = Modifier
                .fillMaxWidth()
                .brutalBorder(
                    backgroundColor = MaterialTheme.colorScheme.surface,
                    shadowOffset = 5.dp
                ),
            leadingIcon = {
                Icon(
                    imageVector = Icons.Default.Search,
                    contentDescription = "Search input",
                    tint = MaterialTheme.colorScheme.onSurface
                )
            },
            trailingIcon = {
                if (searchQuery.isNotEmpty()) {
                    IconButton(onClick = { viewModel.searchQuery.value = "" }) {
                        Icon(imageVector = Icons.Default.Clear, contentDescription = "Clear search")
                    }
                }
            },
            colors = TextFieldDefaults.colors(
                focusedContainerColor = MaterialTheme.colorScheme.surface,
                unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                disabledContainerColor = MaterialTheme.colorScheme.surface,
                focusedIndicatorColor = Color.Transparent,
                unfocusedIndicatorColor = Color.Transparent,
                focusedTextColor = MaterialTheme.colorScheme.onSurface,
                unfocusedTextColor = MaterialTheme.colorScheme.onSurface
            ),
            singleLine = true
        )

        Spacer(modifier = Modifier.height(16.dp))

        // Advanced brutalist filtering blocks
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "SOURCE:",
                fontSize = 11.sp,
                fontWeight = FontWeight.Black,
                fontFamily = FontFamily.Monospace,
                modifier = Modifier.padding(end = 6.dp)
            )

            listOf("All", "Human", "AI").forEach { source ->
                val active = selectedSource == source
                Box(
                    modifier = Modifier
                        .padding(horizontal = 4.dp)
                        .clickable { viewModel.selectedSource.value = source }
                        .brutalBorder(
                            backgroundColor = if (active) Color(0xFF00F0FF) else MaterialTheme.colorScheme.surface,
                            borderWidth = 1.5.dp,
                            shadowOffset = if (active) 0.dp else 2.dp
                        )
                        .padding(vertical = 4.dp, horizontal = 10.dp)
                ) {
                    Text(
                        text = source.uppercase(),
                        fontWeight = FontWeight.Black,
                        fontSize = 10.sp,
                        fontFamily = FontFamily.Monospace,
                        color = Color.Black
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Categories List Filter View
        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(viewModel.categories) { category ->
                val active = selectedCategory == category
                Box(
                    modifier = Modifier
                        .clickable { viewModel.selectedCategory.value = category }
                        .brutalBorder(
                            backgroundColor = if (active) Color(0xFFFFF500) else MaterialTheme.colorScheme.surface,
                            borderWidth = 1.5.dp,
                            shadowOffset = if (active) 0.dp else 3.dp
                        )
                        .padding(vertical = 6.dp, horizontal = 12.dp)
                ) {
                    Text(
                        text = category.uppercase(),
                        fontWeight = FontWeight.Black,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        color = Color.Black
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Stories feed
        if (posts.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .brutalBorder(
                        backgroundColor = MaterialTheme.colorScheme.surface,
                        shadowOffset = 6.dp
                    )
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = Icons.Default.Info,
                        contentDescription = "Empty collection icon",
                        tint = Color.Gray,
                        modifier = Modifier.size(54.dp)
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "NO STORIES FOUND",
                        fontWeight = FontWeight.Black,
                        fontSize = 18.sp,
                        fontFamily = FontFamily.SansSerif,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Compile or write a brand new story or toggle query filter conditions.",
                        fontSize = 12.sp,
                        color = Color.Gray,
                        textAlign = TextAlign.Center
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxWidth().weight(1f),
                verticalArrangement = Arrangement.spacedBy(20.dp)
            ) {
                items(posts) { post ->
                    StoryCardItem(
                        post = post,
                        onLike = { viewModel.toggleLike(post.id) },
                        onRepost = { viewModel.toggleRepost(post.id) },
                        onCommentClick = { viewTargetPost = post },
                        onShare = {
                            val link = "https://siesta.stories/post/${post.id}"
                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            val clip = ClipData.newPlainText("Copied MicroStory Link", link)
                            clipboard.setPrimaryClip(clip)
                            Toast.makeText(context, "Link Copied: $link", Toast.LENGTH_SHORT).show()
                        },
                        onCardSelect = { viewTargetPost = post }
                    )
                }
            }
        }
    }

    // Modal dialog/card for reading narrative details, viewing & writing feedback comments
    viewTargetPost?.let { target ->
        CommentAndDetailModal(
            post = target,
            viewModel = viewModel,
            onDismiss = { viewTargetPost = null }
        )
    }
}

@Composable
fun StoryCardItem(
    post: PostEntity,
    onLike: () -> Unit,
    onRepost: () -> Unit,
    onCommentClick: () -> Unit,
    onShare: () -> Unit,
    onCardSelect: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onCardSelect)
            .brutalBorder(
                backgroundColor = MaterialTheme.colorScheme.surface,
                shadowOffset = 6.dp,
                shadowColor = Color.Black
            )
    ) {
        // Banner card image
        if (post.imageUrl.isNotEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(180.dp)
                    .drawBehind {
                        val strokeWidth = 3.dp.toPx()
                        val y = size.height - strokeWidth / 2
                        drawLine(
                            color = Color.Black,
                            start = Offset(0f, y),
                            end = Offset(size.width, y),
                            strokeWidth = strokeWidth
                        )
                    }
            ) {
                AsyncImage(
                    model = post.imageUrl,
                    contentDescription = post.title,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )

                // Category & Generation badgins
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .background(Color(0xFFFFF500))
                            .border(1.5.dp, Color.Black)
                            .padding(vertical = 3.dp, horizontal = 8.dp)
                    ) {
                        Text(
                            text = post.category.uppercase(),
                            color = Color.Black,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Black,
                            fontFamily = FontFamily.Monospace
                        )
                    }

                    Box(
                        modifier = Modifier
                            .background(if (post.isAiGenerated) Color(0xFFCCFF00) else Color(0xFFFF007F))
                            .border(1.5.dp, Color.Black)
                            .padding(vertical = 3.dp, horizontal = 8.dp)
                    ) {
                        Text(
                            text = if (post.isAiGenerated) "🤖 AI NARRATIVE" else "✍️ HUMAN",
                            color = if (post.isAiGenerated) Color.Black else Color.White,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Black,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }
            }
        }

        Column(modifier = Modifier.padding(16.dp)) {
            // Author credit header info
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .background(Color(0xFF00F0FF))
                        .border(2.dp, Color.Black)
                        .wrapContentSize(Alignment.Center)
                ) {
                    Icon(
                        imageVector = Icons.Default.Face,
                        contentDescription = "Author bio face shadow icon",
                        tint = Color.Black,
                        modifier = Modifier.size(20.dp)
                    )
                }

                Spacer(modifier = Modifier.width(8.dp))

                Column {
                    Text(
                        text = post.authorName,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = post.authorEmail,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        color = Color.Gray
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Narrative Title
            Text(
                text = post.title.uppercase(),
                fontSize = 24.sp,
                fontFamily = FontFamily.SansSerif,
                fontWeight = FontWeight.Black,
                lineHeight = 28.sp,
                color = MaterialTheme.colorScheme.onSurface
            )

            Spacer(modifier = Modifier.height(8.dp))

            // Narrative body preview words
            Text(
                text = post.text,
                fontSize = 14.sp,
                lineHeight = 20.sp,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
                color = MaterialTheme.colorScheme.onSurface
            )

            Spacer(modifier = Modifier.height(16.dp))

            // Interaction Bar Metrics
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .drawBehind {
                        val strokeWidth = 2.dp.toPx()
                        val y = strokeWidth / 2
                        drawLine(
                            color = Color.Black,
                            start = Offset(0f, y),
                            end = Offset(size.width, y),
                            strokeWidth = strokeWidth
                        )
                    }
                    .padding(top = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Like option
                IconButtonWithBadge(
                    active = post.hasLiked,
                    activeColor = Color(0xFFFF007F),
                    inactiveColor = MaterialTheme.colorScheme.onSurface,
                    icon = Icons.Filled.Favorite,
                    borderIcon = Icons.Outlined.FavoriteBorder,
                    badgeText = post.likeCount.toString(),
                    onClick = onLike
                )

                // Repost option
                IconButtonWithBadge(
                    active = post.hasReposted,
                    activeColor = Color(0xFFCCFF00),
                    inactiveColor = MaterialTheme.colorScheme.onSurface,
                    icon = Icons.Filled.Refresh,
                    borderIcon = Icons.Default.Refresh,
                    badgeText = post.repostCount.toString(),
                    onClick = onRepost
                )

                // Comments badge option
                IconButtonWithBadge(
                    active = false,
                    activeColor = Color(0xFF00F0FF),
                    inactiveColor = MaterialTheme.colorScheme.onSurface,
                    icon = Icons.Default.MailOutline,
                    borderIcon = Icons.Default.MailOutline,
                    badgeText = post.commentCount.toString(),
                    onClick = onCommentClick
                )

                // External Clipboard output link copy
                IconButton(
                    onClick = onShare,
                    modifier = Modifier
                        .size(38.dp)
                        .background(Color.Transparent)
                        .border(1.5.dp, Color.Black)
                ) {
                    Icon(
                        imageVector = Icons.Default.Share,
                        contentDescription = "External copying linking tool",
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun IconButtonWithBadge(
    active: Boolean,
    activeColor: Color,
    inactiveColor: Color,
    icon: ImageVector,
    borderIcon: ImageVector,
    badgeText: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .clickable(onClick = onClick)
            .border(1.5.dp, Color.Black)
            .background(if (active) activeColor else Color.Transparent)
            .padding(vertical = 4.dp, horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = if (active) icon else borderIcon,
            contentDescription = "Action widget",
            tint = if (active) Color.Black else inactiveColor,
            modifier = Modifier.size(17.dp)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = badgeText,
            color = if (active) Color.Black else inactiveColor,
            fontWeight = FontWeight.Black,
            fontSize = 12.sp,
            fontFamily = FontFamily.Monospace
        )
    }
}

@Composable
fun CommentAndDetailModal(
    post: PostEntity,
    viewModel: StoryViewModel,
    onDismiss: () -> Unit
) {
    val comments by viewModel.getComments(post.id).collectAsStateWithLifecycle(emptyList())
    var commentDraftText by remember { mutableStateOf("") }
    
    // Auto incremental view counts just on reading
    LaunchedEffect(post.id) {
        // Increment reader count metric
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false),
        modifier = Modifier
            .fillMaxSize()
            .padding(12.dp)
            .brutalBorder(
                backgroundColor = MaterialTheme.colorScheme.background,
                shadowOffset = 0.dp,
                borderWidth = 4.dp
            ),
        confirmButton = {},
        title = null,
        text = {
            Column(modifier = Modifier.fillMaxSize()) {
                // Header tool back
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "NARRATIVE PORTRAIT",
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Black,
                        fontSize = 14.sp,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Box(
                        modifier = Modifier
                            .clickable(onClick = onDismiss)
                            .size(34.dp)
                            .background(Color(0xFFFF007F))
                            .border(2.dp, Color.Black)
                            .wrapContentSize(Alignment.Center)
                    ) {
                        Text(text = "✕", fontWeight = FontWeight.Bold, color = Color.White)
                    }
                }

                // Scrollable narrative wrapper details + feedback logging
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    item {
                        Column {
                            // Title & badges
                            Text(
                                text = post.title.uppercase(),
                                fontSize = 32.sp,
                                fontFamily = FontFamily.SansSerif,
                                fontWeight = FontWeight.Black,
                                lineHeight = 36.sp,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.padding(bottom = 8.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .background(Color(0xFF00F0FF))
                                        .border(1.5.dp, Color.Black)
                                        .padding(horizontal = 8.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = post.category,
                                        fontSize = 10.sp,
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.Black
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .background(if (post.isAiGenerated) Color(0xFFCCFF00) else Color(0xFFFF007F))
                                        .border(1.5.dp, Color.Black)
                                        .padding(horizontal = 8.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = if (post.isAiGenerated) "AI ENGINE" else "HUMAN MINDS",
                                        fontSize = 10.sp,
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.Bold,
                                        color = if (post.isAiGenerated) Color.Black else Color.White
                                    )
                                }
                            }

                            if (post.imageUrl.isNotEmpty()) {
                                AsyncImage(
                                    model = post.imageUrl,
                                    contentDescription = post.title,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(200.dp)
                                        .border(2.5.dp, Color.Black)
                                        .clip(RoundedCornerShape(0.dp)),
                                    contentScale = ContentScale.Crop
                                )
                                Spacer(modifier = Modifier.height(14.dp))
                            }

                            // Author signature details
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 10.dp)
                                    .border(1.5.dp, Color.Black)
                                    .background(if (isSystemInDarkTheme()) Color(0xFF1E1E24) else Color(0xFFFFFDF6))
                                    .padding(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Face,
                                    contentDescription = "Avatar key shadow",
                                    tint = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(28.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Column {
                                    Text(
                                        text = "COMPILED BY: " + post.authorName,
                                        fontWeight = FontWeight.Black,
                                        fontSize = 12.sp,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = post.authorEmail,
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 10.sp,
                                        color = Color.Gray
                                    )
                                }
                            }

                            // Robust complete story body display
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = post.text,
                                fontSize = 16.sp,
                                lineHeight = 24.sp,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }

                    // Comments title counter
                    item {
                        Column {
                            Text(
                                text = "FEEDBACK LOGS (${comments.size})",
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Black,
                                fontFamily = FontFamily.Monospace,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(vertical = 8.dp)
                            )
                            HorizontalDivider(thickness = 2.dp, color = Color.Black)
                        }
                    }

                    // Feed list items comments
                    if (comments.isEmpty()) {
                        item {
                            Text(
                                text = "Silence surrounds this narrative. Complete the loop by being the first viewer to transmit feedback.",
                                fontSize = 12.sp,
                                color = Color.Gray,
                                modifier = Modifier.padding(vertical = 12.dp)
                            )
                        }
                    } else {
                        items(comments) { comment ->
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .border(1.5.dp, Color.Black)
                                    .background(MaterialTheme.colorScheme.surface)
                                    .padding(12.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = comment.authorName.uppercase(),
                                        fontWeight = FontWeight.Black,
                                        fontSize = 11.sp,
                                        fontFamily = FontFamily.Monospace,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        text = "VERIFIED AUDIENCE",
                                        fontWeight = FontWeight.Normal,
                                        fontSize = 8.sp,
                                        color = Color.Gray,
                                        fontFamily = FontFamily.Monospace
                                    )
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = comment.text,
                                    fontSize = 13.sp,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }

                // Comment input box bar at bottom of detail panel modal
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextField(
                        value = commentDraftText,
                        onValueChange = { commentDraftText = it },
                        placeholder = {
                            Text(
                                text = "TRANSMIT FEEDBACK...",
                                fontFamily = FontFamily.Monospace,
                                fontSize = 12.sp,
                                color = Color.Gray
                            )
                        },
                        modifier = Modifier
                            .weight(1f)
                            .brutalBorder(
                                backgroundColor = MaterialTheme.colorScheme.surface,
                                borderWidth = 2.dp,
                                shadowOffset = 0.dp
                            ),
                        colors = TextFieldDefaults.colors(
                            focusedIndicatorColor = Color.Transparent,
                            unfocusedIndicatorColor = Color.Transparent,
                            focusedTextColor = MaterialTheme.colorScheme.onSurface,
                            unfocusedTextColor = MaterialTheme.colorScheme.onSurface
                        ),
                        singleLine = true
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .clickable {
                                if (commentDraftText.isNotBlank()) {
                                    viewModel.postComment(post.id, commentDraftText.trim())
                                    commentDraftText = ""
                                }
                            }
                            .size(54.dp)
                            .brutalBorder(
                                backgroundColor = Color(0xFFCCFF00),
                                borderWidth = 2.dp,
                                shadowOffset = 3.dp
                            )
                            .wrapContentSize(Alignment.Center)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Send,
                            contentDescription = "Post comment button icon",
                            tint = Color.Black
                        )
                    }
                }
            }
        }
    )
}

@Composable
fun AddStoryTab(viewModel: StoryViewModel, onPostSuccess: () -> Unit) {
    val activeProfile by viewModel.activeProfile.collectAsStateWithLifecycle()
    val isGenerating by viewModel.isGenerating
    val isPosting by viewModel.isPosting
    
    val titleValue by viewModel.mTitle
    val textValue by viewModel.mText
    val imageUrlValue by viewModel.mImageUrl
    val categoryValue by viewModel.mCategory
    val isAiGenValue by viewModel.mIsAi
    val aiPromptValue by viewModel.aiPrompt

    val focusManager = LocalFocusManager.current

    if (activeProfile == null) {
        // Must design verified custom profile block first warning
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .fillMaxWidth()
                    .brutalBorder(
                        backgroundColor = Color(0xFFFF007F),
                        shadowOffset = 6.dp
                    )
                    .padding(24.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Lock,
                    contentDescription = "Lock illustration",
                    tint = Color.White,
                    modifier = Modifier.size(54.dp)
                )
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = "VERIFIED ACCOUNT REQUIRED",
                    fontWeight = FontWeight.Black,
                    fontSize = 18.sp,
                    fontFamily = FontFamily.SansSerif,
                    color = Color.White
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "To preserve high fidelity storytelling metrics, please navigate to the active Profile Tab to simply add and verify your email.",
                    fontSize = 13.sp,
                    color = Color.White.copy(0.9f),
                    textAlign = TextAlign.Center
                )
            }
        }
    } else {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                Text(
                    text = "DRAFT NARRATIVE",
                    fontSize = 32.sp,
                    fontWeight = FontWeight.Black,
                    fontFamily = FontFamily.SansSerif,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "Compile using raw human inputs or call the Gemini AI Engine.",
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Monospace,
                    color = Color.Gray,
                    modifier = Modifier.padding(bottom = 8.dp)
                )
                HorizontalDivider(thickness = 3.dp, color = Color.Black)
            }

            // Gemini Core Generator Section
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .brutalBorder(
                            backgroundColor = MaterialTheme.colorScheme.surface,
                            shadowOffset = 5.dp
                        )
                        .padding(16.dp)
                ) {
                    Text(
                        text = "🤖 ASSISTED NARRATIVE COMPILER",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Black,
                        fontFamily = FontFamily.Monospace,
                        color = Color(0xFF00F0FF)
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Enter a core topic or story prompt, and the server-side Gemini intelligence will formulate a micro-story for you instantly.",
                        fontSize = 11.sp,
                        color = Color.Gray
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    TextField(
                        value = aiPromptValue,
                        onValueChange = { viewModel.aiPrompt.value = it },
                        placeholder = {
                            Text(
                                "PROMPT: e.g. A solitary mechanical clock in a neon garden...",
                                fontSize = 12.sp,
                                fontFamily = FontFamily.Monospace
                            )
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.5.dp, Color.Black)
                            .testTag("gemini_prompt_field"),
                        colors = TextFieldDefaults.colors(
                            focusedIndicatorColor = Color.Transparent,
                            unfocusedIndicatorColor = Color.Transparent
                        ),
                        singleLine = true
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Button(
                        onClick = {
                            focusManager.clearFocus()
                            viewModel.executeAiStoryGen()
                        },
                        enabled = !isGenerating,
                        shape = RoundedCornerShape(0.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFCCFF00)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .brutalBorder(
                                borderWidth = 2.dp,
                                shadowOffset = 3.dp
                            )
                            .testTag("gemini_generate_btn")
                    ) {
                        Text(
                            text = if (isGenerating) "COMPILING CHANNELS..." else "GENERATE STORY WITH AI",
                            fontWeight = FontWeight.Black,
                            fontFamily = FontFamily.Monospace,
                            color = Color.Black
                        )
                    }
                }
            }

            // Regular Post Fields
            item {
                Column {
                    Text(
                        text = "STORY TITLE",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(bottom = 4.dp)
                    )
                    TextField(
                        value = titleValue,
                        onValueChange = { viewModel.mTitle.value = it },
                        placeholder = { Text("e.g. Echoes in Rain") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.5.dp, Color.Black)
                            .testTag("title_text_field"),
                        colors = TextFieldDefaults.colors(focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent)
                    )
                }
            }

            item {
                Column {
                    Text(
                        text = "STORY BODY",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(bottom = 4.dp)
                    )
                    TextField(
                        value = textValue,
                        onValueChange = { viewModel.mText.value = it },
                        placeholder = { Text("Compile your story or generate using AI above...") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(160.dp)
                            .border(1.5.dp, Color.Black)
                            .testTag("body_text_field"),
                        colors = TextFieldDefaults.colors(focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent)
                    )
                }
            }

            item {
                Column {
                    Text(
                        text = "NARRATIVE VISUAL ID (IMAGE URL - OPTIONAL)",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(bottom = 4.dp)
                    )
                    TextField(
                        value = imageUrlValue,
                        onValueChange = { viewModel.mImageUrl.value = it },
                        placeholder = { Text("https://images.unsplash.com/photo-...") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.5.dp, Color.Black),
                        colors = TextFieldDefaults.colors(focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent)
                    )
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "GENRE GROUP",
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            items(viewModel.categories.filter { it != "All" }) { category ->
                                val selected = category == categoryValue
                                Box(
                                    modifier = Modifier
                                        .clickable { viewModel.mCategory.value = category }
                                        .brutalBorder(
                                            backgroundColor = if (selected) Color(0xFF00F0FF) else MaterialTheme.colorScheme.surface,
                                            borderWidth = 1.5.dp,
                                            shadowOffset = if (selected) 0.dp else 2.dp
                                        )
                                        .padding(vertical = 4.dp, horizontal = 10.dp)
                                ) {
                                    Text(
                                        text = category.uppercase(),
                                        fontWeight = FontWeight.Black,
                                        fontSize = 10.sp,
                                        fontFamily = FontFamily.Monospace,
                                        color = Color.Black
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item {
                Spacer(modifier = Modifier.height(8.dp))
                Button(
                    onClick = {
                        focusManager.clearFocus()
                        viewModel.publishCreatedStory(onSuccess = onPostSuccess)
                    },
                    enabled = !isPosting && titleValue.isNotBlank() && textValue.isNotBlank(),
                    shape = RoundedCornerShape(0.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFF007F)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .brutalBorder(
                            borderWidth = 3.dp,
                            shadowOffset = 5.dp
                        )
                        .testTag("submit_story_btn")
                ) {
                    Text(
                        text = if (isPosting) "TRANSMITTING TO COLD STORAGE..." else "PUBLISH NARRATIVE",
                        fontWeight = FontWeight.Black,
                        fontFamily = FontFamily.SansSerif,
                        fontSize = 16.sp,
                        color = Color.White
                    )
                }
            }
        }
    }
}

@Composable
fun AlertsTab(viewModel: StoryViewModel) {
    val notifications by viewModel.notifications.collectAsStateWithLifecycle()
    
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        Text(
            text = "BUZZ ALERT LOGGER",
            fontSize = 32.sp,
            fontWeight = FontWeight.Black,
            fontFamily = FontFamily.SansSerif,
            color = MaterialTheme.colorScheme.onBackground
        )
        Text(
            text = "Track micro narrative responses, likes, comments, and simulated engagement.",
            fontSize = 12.sp,
            fontFamily = FontFamily.Monospace,
            color = Color.Gray,
            modifier = Modifier.padding(bottom = 8.dp)
        )
        
        HorizontalDivider(thickness = 3.dp, color = Color.Black)
        Spacer(modifier = Modifier.height(16.dp))

        // Brutalist dev simulator toolkit panel
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .brutalBorder(
                    backgroundColor = Color(0xFFFFF500),
                    shadowOffset = 5.dp
                )
                .padding(14.dp)
        ) {
            Text(
                text = "⚡ LIVE NARRATIVE ENGAGEMENT SIMULATOR",
                fontSize = 13.sp,
                fontWeight = FontWeight.Black,
                fontFamily = FontFamily.Monospace,
                color = Color.Black
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Instantly trigger high-fidelity reader engagement. This simulates remote notifications on user creations live in real-time.",
                fontSize = 11.sp,
                color = Color.Black.copy(0.8f)
            )
            Spacer(modifier = Modifier.height(10.dp))
            Button(
                onClick = { viewModel.forceSimulatorImpact() },
                shape = RoundedCornerShape(0.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color.Black),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(2.dp, Color.White)
            ) {
                Text(
                    text = "SIMULATE INCOMING ACTION",
                    fontWeight = FontWeight.Black,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    color = Color.White
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        if (notifications.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .brutalBorder(backgroundColor = MaterialTheme.colorScheme.surface),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "System feed silent. Click simulated events above to populate immediate logs.",
                    fontSize = 12.sp,
                    color = Color.Gray,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(16.dp)
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(notifications) { notification ->
                    val colorBadge = when (notification.type) {
                        "LIKE" -> Color(0xFFFF007F)
                        "COMMENT" -> Color(0xFF00F0FF)
                        "REPOST" -> Color(0xFFCCFF00)
                        else -> Color(0xFFFFF500)
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .brutalBorder(
                                backgroundColor = MaterialTheme.colorScheme.surface,
                                borderWidth = 1.5.dp,
                                shadowOffset = 3.dp
                            )
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .background(colorBadge)
                                .border(1.5.dp, Color.Black)
                                .padding(vertical = 2.dp, horizontal = 6.dp)
                        ) {
                            Text(
                                text = notification.type,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace,
                                color = Color.Black
                            )
                        }

                        Spacer(modifier = Modifier.width(12.dp))

                        Column {
                            Text(
                                text = notification.title,
                                fontWeight = FontWeight.Black,
                                fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = notification.body,
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurface.copy(0.8f)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ProfileTab(viewModel: StoryViewModel) {
    val activeProfile by viewModel.activeProfile.collectAsStateWithLifecycle()
    val isVerifying = viewModel.isVerifying.value
    val isLoggingIn = viewModel.isLoggingIn.value
    val authError by viewModel.authError
    
    // Core performance metrics feeds
    val postCount by viewModel.postCount.collectAsStateWithLifecycle()
    val totalLikes by viewModel.totalLikes.collectAsStateWithLifecycle()
    val totalReposts by viewModel.totalReposts.collectAsStateWithLifecycle()
    val totalViews by viewModel.totalViews.collectAsStateWithLifecycle()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
            .verticalScroll(rememberScrollState())
    ) {
        Text(
            text = "WRITER METRICS & ID",
            fontSize = 32.sp,
            fontWeight = FontWeight.Black,
            fontFamily = FontFamily.SansSerif,
            color = MaterialTheme.colorScheme.onBackground
        )
        Text(
            text = "Track user verification details, custom bio profiles, and performance metrics.",
            fontSize = 12.sp,
            fontFamily = FontFamily.Monospace,
            color = Color.Gray,
            modifier = Modifier.padding(bottom = 8.dp)
        )
        
        HorizontalDivider(thickness = 3.dp, color = Color.Black)
        Spacer(modifier = Modifier.height(16.dp))

        // Account Auth and Verification Panel
        if (activeProfile == null) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .brutalBorder(
                        backgroundColor = MaterialTheme.colorScheme.surface,
                        shadowOffset = 5.dp
                    )
                    .padding(16.dp)
            ) {
                Text(
                    text = if (isVerifying) "ENTER VERIFICATION PIN" else "TRANSMIT ID PORTRAIT",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Black,
                    fontFamily = FontFamily.SansSerif,
                    color = Color(0xFFFF007F)
                )
                Spacer(modifier = Modifier.height(8.dp))

                if (authError != null) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color(0xFFFF007F))
                            .border(1.5.dp, Color.Black)
                            .padding(8.dp)
                    ) {
                        Text(
                            text = authError!!,
                            color = Color.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                }

                if (!isVerifying) {
                    Text(
                        text = "Simply fill with your contact email and author pen name to immediately obtain a verification PIN.",
                        fontSize = 11.sp,
                        color = Color.Gray,
                        modifier = Modifier.padding(bottom = 12.dp)
                    )

                    Text("EMAIL CONTACT", fontSize = 10.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
                    TextField(
                        value = viewModel.emailInput.value,
                        onValueChange = { viewModel.emailInput.value = it },
                        placeholder = { Text("author@siesta.net") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.5.dp, Color.Black)
                            .testTag("auth_email_field"),
                        colors = TextFieldDefaults.colors(focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent),
                        singleLine = true
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    Text("PEN NAME", fontSize = 10.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
                    TextField(
                        value = viewModel.nameInput.value,
                        onValueChange = { viewModel.nameInput.value = it },
                        placeholder = { Text("e.g. Liam Sterling") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.5.dp, Color.Black)
                            .testTag("auth_name_field"),
                        colors = TextFieldDefaults.colors(focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent),
                        singleLine = true
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    Text("CREATIVE BIO", fontSize = 10.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
                    TextField(
                        value = viewModel.bioInput.value,
                        onValueChange = { viewModel.bioInput.value = it },
                        placeholder = { Text("Weaving cold codes into neon dreams...") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.5.dp, Color.Black),
                        colors = TextFieldDefaults.colors(focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent),
                        singleLine = true
                    )

                    Spacer(modifier = Modifier.height(14.dp))

                    Button(
                        onClick = { viewModel.startProfileSignup() },
                        enabled = !isLoggingIn,
                        shape = RoundedCornerShape(0.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFCCFF00)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .brutalBorder(borderWidth = 2.dp, shadowOffset = 3.dp)
                            .testTag("auth_signup_submit")
                    ) {
                        Text(
                            text = if (isLoggingIn) "GENERATING PIN..." else "OBTAIN MY SIGNUP PIN",
                            fontWeight = FontWeight.Black,
                            fontFamily = FontFamily.Monospace,
                            color = Color.Black
                        )
                    }
                } else {
                    Text(
                        text = "We have transmitted a secure 6-digit PIN to your alert stream. Check the 'BUZZ' tab or system notification tray!",
                        fontSize = 11.sp,
                        color = Color.Gray,
                        modifier = Modifier.padding(bottom = 12.dp)
                    )

                    Text("ENTER PINCODE", fontSize = 10.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
                    TextField(
                        value = viewModel.verificationCodeInput.value,
                        onValueChange = { viewModel.verificationCodeInput.value = it },
                        placeholder = { Text("e.g. 524021") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.5.dp, Color.Black)
                            .testTag("verification_pin_field"),
                        colors = TextFieldDefaults.colors(focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent),
                        singleLine = true
                    )

                    Spacer(modifier = Modifier.height(14.dp))

                    Row(modifier = Modifier.fillMaxWidth()) {
                        Button(
                            onClick = { viewModel.submitPinCode() },
                            shape = RoundedCornerShape(0.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00F0FF)),
                            modifier = Modifier
                                .weight(1f)
                                .brutalBorder(borderWidth = 2.dp, shadowOffset = 3.dp)
                                .testTag("verify_pin_submit")
                        ) {
                            Text(
                                text = "VERIFY MY PIN",
                                fontWeight = FontWeight.Black,
                                fontFamily = FontFamily.Monospace,
                                color = Color.Black
                            )
                        }

                        Spacer(modifier = Modifier.width(8.dp))

                        Button(
                            onClick = { viewModel.isVerifying.value = false },
                            shape = RoundedCornerShape(0.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Color.LightGray),
                            modifier = Modifier
                                .wrapContentWidth()
                                .border(1.5.dp, Color.Black)
                        ) {
                            Text(text = "BACK", color = Color.Black, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        } else {
            // Profile ID card
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .brutalBorder(
                        backgroundColor = Color(0xFF00F0FF),
                        shadowOffset = 5.dp
                    )
                    .padding(16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "AUTHOR IDENTITY CARD",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Black,
                        fontFamily = FontFamily.Monospace,
                        color = Color.Black
                    )

                    Box(
                        modifier = Modifier
                            .background(Color(0xFFCCFF00))
                            .border(1.dp, Color.Black)
                            .padding(vertical = 1.dp, horizontal = 5.dp)
                    ) {
                        Text(
                            text = if (activeProfile!!.isVerified) "VERIFIED" else "UNVERIFIED",
                            fontSize = 8.sp,
                            fontWeight = FontWeight.Black,
                            color = Color.Black
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                Text(
                    text = activeProfile!!.name.uppercase(),
                    fontSize = 28.sp,
                    fontWeight = FontWeight.Black,
                    color = Color.Black
                )

                Text(
                    text = activeProfile!!.email,
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Monospace,
                    color = Color.Black.copy(0.7f)
                )

                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    text = activeProfile!!.bio,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    color = Color.Black
                )

                Spacer(modifier = Modifier.height(14.dp))

                Button(
                    onClick = { viewModel.handleLogout() },
                    colors = ButtonDefaults.buttonColors(containerColor = Color.Black),
                    shape = RoundedCornerShape(0.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.5.dp, Color.White)
                ) {
                    Text(
                        text = "DEACTIVATE ID LOG",
                        color = Color.White,
                        fontWeight = FontWeight.Black,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(24.dp))

        // Robust Analytics dashboard segment
        Text(
            text = "PORTFOLIO PERFORMANCE",
            fontSize = 18.sp,
            fontWeight = FontWeight.Black,
            fontFamily = FontFamily.Monospace,
            color = MaterialTheme.colorScheme.onBackground
        )
        Text(
            text = "Track metrics corresponding to your identity or active pseudonym.",
            fontSize = 11.sp,
            color = Color.Gray,
            modifier = Modifier.padding(bottom = 12.dp)
        )

        // Metrics Grid Grid
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            MetricCard(
                title = "STORIES",
                value = postCount.toString(),
                accentColor = Color(0xFFFFF500),
                modifier = Modifier.weight(1f)
            )

            MetricCard(
                title = "TOTAL LIKES",
                value = totalLikes.toString(),
                accentColor = Color(0xFFFF007F),
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            MetricCard(
                title = "REPOSTS",
                value = totalReposts.toString(),
                accentColor = Color(0xFF00F0FF),
                modifier = Modifier.weight(1f)
            )

            MetricCard(
                title = "TOTAL VIEWS",
                value = totalViews.toString(),
                accentColor = Color(0xFFCCFF00),
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Analytics content visual performance graph
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .brutalBorder(
                    backgroundColor = MaterialTheme.colorScheme.surface,
                    shadowOffset = 4.dp
                )
                .padding(16.dp)
        ) {
            Text(
                text = "📊 READERSHIP RATIO ACCRETION",
                fontSize = 12.sp,
                fontWeight = FontWeight.Black,
                fontFamily = FontFamily.Monospace,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Performance ratio calculated from likes vs total read actions on your compiled micro-narratives.",
                fontSize = 11.sp,
                color = Color.Gray
            )

            Spacer(modifier = Modifier.height(20.dp))

            // Draw a fancy neo-brutalist custom chart
            val proportion = if (totalViews > 0) totalLikes.toFloat() / totalViews.toFloat() else 0.15f
            val proportionPercent = (proportion * 100).toInt().coerceIn(1, 100)

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(30.dp)
                    .border(2.dp, Color.Black)
                    .background(Color.Transparent)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(proportion.coerceIn(0.02f, 1.0f))
                        .background(Color(0xFFCCFF00))
                        .drawBehind {
                            val strokeWidth = 2.dp.toPx()
                            val x = size.width - strokeWidth / 2
                            drawLine(
                                color = Color.Black,
                                start = Offset(x, 0f),
                                end = Offset(x, size.height),
                                strokeWidth = strokeWidth
                            )
                        }
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "LIKES VS VIEWS CONVERSION RATE:",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                    color = Color.Gray
                )
                Text(
                    text = "$proportionPercent% RATIO",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Black,
                    fontFamily = FontFamily.Monospace,
                    color = Color(0xFFFF007F)
                )
            }
        }
    }
}

@Composable
fun MetricCard(
    title: String,
    value: String,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .brutalBorder(
                backgroundColor = MaterialTheme.colorScheme.surface,
                shadowOffset = 4.dp
            )
            .padding(12.dp)
    ) {
        Box(
            modifier = Modifier
                .background(accentColor)
                .border(1.dp, Color.Black)
                .padding(vertical = 1.dp, horizontal = 5.dp)
        ) {
            Text(
                text = title,
                fontSize = 8.sp,
                fontWeight = FontWeight.Black,
                fontFamily = FontFamily.Monospace,
                color = Color.Black
            )
        }
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = value,
            fontSize = 32.sp,
            fontWeight = FontWeight.Black,
            fontFamily = FontFamily.SansSerif,
            lineHeight = 36.sp,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}
