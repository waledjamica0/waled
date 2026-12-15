package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Bookmarks
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.ImageSearch
import androidx.compose.material.icons.rounded.AddComment
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bookmarks
import androidx.compose.material.icons.rounded.ChatBubble
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.ImageSearch
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.ai.NibrasAiRepository
import com.example.ai.configureAppCheck
import com.example.auth.AuthScreen
import com.example.auth.attemptAutoSignIn
import com.example.auth.authStateFlow
import com.example.auth.signOut
import com.example.data.FirestoreRepository
import com.example.ui.AppTab
import com.example.ui.ChatScreen
import com.example.ui.NibrasViewModel
import com.example.ui.SavedLibraryScreen
import com.example.ui.ToolsScreen
import com.example.ui.VisionScreen
import com.example.ui.theme.NibrasTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Configure Firebase App Check with launch intent before any UI or ViewModels
        configureAppCheck(this, intent)

        enableEdgeToEdge()
        setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                AppNavigation()
            }
        }
    }
}

@Composable
private fun AppNavigation() {
    val auth = Firebase.auth
    val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    LaunchedEffect(Unit) {
        if (auth.currentUser == null) {
            attemptAutoSignIn(
                context = context,
                credentialManager = credentialManager,
                onAuthSuccess = {},
                onUnauthenticated = {},
                scope = scope
            )
        }
    }

    val user = currentUser
    if (user == null) {
        NibrasTheme(darkTheme = true) {
            AuthScreen(onAuthSuccess = {})
        }
    } else {
        key(user.uid) {
            AuthenticatedNibrasApp(
                user = user,
                onSignOut = {
                    signOut(
                        credentialManager = credentialManager,
                        scope = scope
                    )
                }
            )
        }
    }
}

@Composable
private fun AuthenticatedNibrasApp(
    user: FirebaseUser,
    onSignOut: () -> Unit,
) {
    val uid = user.uid
    val viewModel: NibrasViewModel = viewModel(
        key = uid,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                NibrasViewModel(
                    appContext = app.applicationContext,
                    aiRepository = NibrasAiRepository(),
                    firestoreRepository = FirestoreRepository(db),
                    currentUserId = uid,
                    userDisplayName = user.displayName ?: "مستخدم AboRaHaF Ai",
                    userEmail = user.email,
                    userPhotoUrl = user.photoUrl?.toString(),
                )
            }
        }
    )

    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val conversationsState by viewModel.conversationsState.collectAsStateWithLifecycle()
    val savedNotesState by viewModel.savedNotesState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(uiState.cloudMessage) {
        val msg = uiState.cloudMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearCloudMessage()
        }
    }

    NibrasTheme(darkTheme = uiState.isDarkTheme) {
        NibrasAppScaffold(
            viewModel = viewModel,
            snackbarHostState = snackbarHostState,
            conversationsState = conversationsState,
            savedNotesState = savedNotesState,
            onSignOut = onSignOut
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NibrasAppScaffold(
    viewModel: NibrasViewModel,
    snackbarHostState: SnackbarHostState,
    conversationsState: com.example.ui.CloudDataState<List<com.example.data.Conversation>>,
    savedNotesState: com.example.ui.CloudDataState<List<com.example.data.SavedNote>>,
    onSignOut: () -> Unit,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface,
                        titleContentColor = MaterialTheme.colorScheme.onSurface
                    ),
                    title = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.img_ai_avatar),
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                            )
                            Text(
                                text = stringResource(R.string.app_name),
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    },
                    actions = {
                        if (uiState.activeTab == AppTab.CHAT && uiState.messages.isNotEmpty()) {
                            IconButton(
                                onClick = { viewModel.startNewChat() },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("new_chat_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.AddComment,
                                    contentDescription = stringResource(R.string.new_chat),
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                        IconButton(
                            onClick = { viewModel.toggleTheme() },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("toggle_theme_button")
                        ) {
                            Icon(
                                imageVector = if (uiState.isDarkTheme) {
                                    Icons.Rounded.LightMode
                                } else {
                                    Icons.Rounded.DarkMode
                                },
                                contentDescription = stringResource(R.string.toggle_theme),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(
                            onClick = onSignOut,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("sign_out_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Logout,
                                contentDescription = stringResource(R.string.sign_out),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                )
            },
            bottomBar = {
                if (!useRail) {
                    NavigationBar(
                        windowInsets = WindowInsets.navigationBars,
                        containerColor = MaterialTheme.colorScheme.surface
                    ) {
                        AppTab.entries.forEach { tab ->
                            val selected = uiState.activeTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { viewModel.selectTab(tab) },
                                icon = {
                                    Icon(
                                        imageVector = tabIcon(tab, selected),
                                        contentDescription = stringResource(tabLabelRes(tab))
                                    )
                                },
                                label = { Text(stringResource(tabLabelRes(tab))) },
                                modifier = Modifier.testTag("nav_tab_${tab.name.lowercase()}")
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail(
                        modifier = Modifier.fillMaxHeight(),
                        containerColor = MaterialTheme.colorScheme.surface
                    ) {
                        AppTab.entries.forEach { tab ->
                            val selected = uiState.activeTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { viewModel.selectTab(tab) },
                                icon = {
                                    Icon(
                                        imageVector = tabIcon(tab, selected),
                                        contentDescription = stringResource(tabLabelRes(tab))
                                    )
                                },
                                label = { Text(stringResource(tabLabelRes(tab))) },
                                modifier = Modifier.testTag("rail_tab_${tab.name.lowercase()}")
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.TopCenter
                ) {
                    Box(modifier = Modifier.widthIn(max = 840.dp).fillMaxSize()) {
                        when (uiState.activeTab) {
                            AppTab.CHAT -> ChatScreen(
                                uiState = uiState,
                                onInputChange = viewModel::updateChatInput,
                                onVoiceResult = viewModel::appendVoiceInput,
                                onAttachImage = viewModel::attachChatImage,
                                onRemoveImage = viewModel::removeChatImage,
                                onSendMessage = { viewModel.sendChatMessage() },
                                onStarterClick = viewModel::sendStarterPrompt,
                                onContinueAnswer = viewModel::continueLastAnswer,
                                onRetry = viewModel::retryLastChat
                            )
                            AppTab.TOOLS -> ToolsScreen(
                                uiState = uiState,
                                onSelectCategory = viewModel::selectCategory,
                                onSearchQueryChange = viewModel::updateToolSearchQuery,
                                onSelectTool = viewModel::selectTool,
                                onToolInputChange = viewModel::updateToolInput,
                                onLanguageChange = viewModel::updateTargetLanguage,
                                onToneChange = viewModel::updateWritingTone,
                                onRunTool = viewModel::runSelectedTool,
                                onSaveToCloud = viewModel::saveToolResultToCloud
                            )
                            AppTab.VISION -> VisionScreen(
                                uiState = uiState,
                                onSelectStudioTab = viewModel::selectVisionStudioTab,
                                onSelectImage = viewModel::selectVisionImage,
                                onSelectMode = viewModel::selectVisionMode,
                                onCustomQuestionChange = viewModel::updateVisionCustomQuestion,
                                onAnalyze = viewModel::analyzeVisionImage,
                                onSaveToCloud = viewModel::saveVisionResultToCloud,
                                onUpdateImageGenPrompt = viewModel::updateImageGenPrompt,
                                onSelectImageGenStyle = viewModel::selectImageGenStyle,
                                onAttachImageGenRef = viewModel::attachImageGenReference,
                                onClearImageGenRef = viewModel::clearImageGenReference,
                                onEditGeneratedImage = viewModel::setImageGenReferenceBitmap,
                                onGenerateImage = viewModel::generateOrEditImage
                            )
                            AppTab.SAVED -> SavedLibraryScreen(
                                conversationsState = conversationsState,
                                savedNotesState = savedNotesState,
                                onOpenConversation = viewModel::openSavedConversation,
                                onDeleteConversation = viewModel::deleteSavedConversation,
                                onDeleteNote = viewModel::deleteSavedNote
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun tabLabelRes(tab: AppTab): Int = when (tab) {
    AppTab.CHAT -> R.string.nav_chat
    AppTab.TOOLS -> R.string.nav_tools
    AppTab.VISION -> R.string.nav_vision
    AppTab.SAVED -> R.string.nav_saved
}

private fun tabIcon(tab: AppTab, selected: Boolean) = when (tab) {
    AppTab.CHAT -> if (selected) Icons.Rounded.ChatBubble else Icons.Outlined.ChatBubbleOutline
    AppTab.TOOLS -> if (selected) Icons.Rounded.AutoAwesome else Icons.Outlined.AutoAwesome
    AppTab.VISION -> if (selected) Icons.Rounded.ImageSearch else Icons.Outlined.ImageSearch
    AppTab.SAVED -> if (selected) Icons.Rounded.Bookmarks else Icons.Outlined.Bookmarks
}
