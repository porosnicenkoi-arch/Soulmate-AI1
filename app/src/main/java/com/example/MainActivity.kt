package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.AvatarStorage
import com.example.data.GeminiApiRepository
import com.example.data.SettingsRepository
import com.example.data.SoulmateRepository
import com.example.data.local.SoulmateDatabase
import com.example.ui.components.MainTab
import com.example.ui.components.SoulmateBottomBar
import com.example.ui.components.SoulmateNavRail
import com.example.ui.screens.CharacterEditorScreen
import com.example.ui.screens.ChatScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.SavedScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.SoulmateTheme
import com.example.ui.viewmodel.SoulmateViewModel

sealed interface AppScreen {
    data object Tabs : AppScreen
    data class Editor(val characterId: Long? = null, val returnToChat: Boolean = false) : AppScreen
    data class Chat(val conversationId: Long) : AppScreen
    data object Settings : AppScreen
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val db = SoulmateDatabase.getInstance(applicationContext)
        val avatarStorage = AvatarStorage(applicationContext)
        val repository = SoulmateRepository(
            characterDao = db.characterDao(),
            conversationDao = db.conversationDao(),
            messageDao = db.messageDao(),
            avatarStorage = avatarStorage
        )
        val settingsRepository = SettingsRepository(applicationContext)
        val aiRepository = GeminiApiRepository(avatarStorage = avatarStorage)

        setContent {
            val viewModel: SoulmateViewModel = viewModel(
                factory = SoulmateViewModel.provideFactory(
                    repository = repository,
                    settingsRepository = settingsRepository,
                    aiRepository = aiRepository
                )
            )
            val settings by viewModel.settings.collectAsStateWithLifecycle()

            SoulmateTheme(themeMode = settings.themeMode) {
                SoulmateApp(viewModel = viewModel)
            }
        }
    }
}

@Composable
private fun SoulmateApp(viewModel: SoulmateViewModel) {
    var currentTab by remember { mutableStateOf(MainTab.HOME) }
    var currentScreen by remember { mutableStateOf<AppScreen>(AppScreen.Tabs) }
    var lastChatConversationId by remember { mutableStateOf<Long?>(null) }

    val summaries by viewModel.characterSummaries.collectAsStateWithLifecycle()
    val characters by viewModel.characters.collectAsStateWithLifecycle()
    val conversations by viewModel.conversations.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val chatState by viewModel.chatState.collectAsStateWithLifecycle()
    val portraitState by viewModel.portraitState.collectAsStateWithLifecycle()
    val characterCount by viewModel.characterCount.collectAsStateWithLifecycle()
    val conversationCount by viewModel.conversationCount.collectAsStateWithLifecycle()
    val messageCount by viewModel.messageCount.collectAsStateWithLifecycle()

    val defaultDialogTitle = stringResource(R.string.default_dialog_title)

    AnimatedContent(
        targetState = currentScreen,
        transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(180)) },
        label = "app_screen_transition"
    ) { screen ->
        when (screen) {
            AppScreen.Tabs -> {
                BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                    val isWide = maxWidth >= 600.dp

                    if (isWide) {
                        Row(modifier = Modifier.fillMaxSize()) {
                            SoulmateNavRail(
                                currentTab = currentTab,
                                onSelectTab = { currentTab = it },
                                onCreateClick = { currentScreen = AppScreen.Editor() }
                            )
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .windowInsetsPadding(WindowInsets.statusBars)
                            ) {
                                TabsContent(
                                    currentTab = currentTab,
                                    summaries = summaries,
                                    characters = characters,
                                    conversations = conversations,
                                    isLiveAiConnected = viewModel.isLiveAiConnected,
                                    onOpenSettings = { currentScreen = AppScreen.Settings },
                                    onCreateCharacter = { currentScreen = AppScreen.Editor() },
                                    onOpenCharacter = { charId ->
                                        viewModel.openCharacterChat(charId, defaultDialogTitle) { convId ->
                                            lastChatConversationId = convId
                                            currentScreen = AppScreen.Chat(convId)
                                        }
                                    },
                                    onOpenConversation = { convId ->
                                        viewModel.openConversation(convId)
                                        lastChatConversationId = convId
                                        currentScreen = AppScreen.Chat(convId)
                                    },
                                    onRenameConversation = viewModel::renameConversation,
                                    onDeleteConversation = viewModel::deleteConversation
                                )
                            }
                        }
                    } else {
                        Scaffold(
                            contentWindowInsets = WindowInsets.statusBars,
                            bottomBar = {
                                SoulmateBottomBar(
                                    currentTab = currentTab,
                                    onSelectTab = { currentTab = it },
                                    onCreateClick = { currentScreen = AppScreen.Editor() }
                                )
                            }
                        ) { innerPadding ->
                            TabsContent(
                                currentTab = currentTab,
                                summaries = summaries,
                                characters = characters,
                                conversations = conversations,
                                isLiveAiConnected = viewModel.isLiveAiConnected,
                                onOpenSettings = { currentScreen = AppScreen.Settings },
                                onCreateCharacter = { currentScreen = AppScreen.Editor() },
                                onOpenCharacter = { charId ->
                                    viewModel.openCharacterChat(charId, defaultDialogTitle) { convId ->
                                        lastChatConversationId = convId
                                        currentScreen = AppScreen.Chat(convId)
                                    }
                                },
                                onOpenConversation = { convId ->
                                    viewModel.openConversation(convId)
                                    lastChatConversationId = convId
                                    currentScreen = AppScreen.Chat(convId)
                                },
                                onRenameConversation = viewModel::renameConversation,
                                onDeleteConversation = viewModel::deleteConversation,
                                modifier = Modifier.padding(top = innerPadding.calculateTopPadding())
                            )
                        }
                    }
                }
            }

            is AppScreen.Editor -> {
                CharacterEditorScreen(
                    editingCharacterId = screen.characterId,
                    portraitState = portraitState,
                    loadCharacter = viewModel::getCharacter,
                    saveAvatarFromUri = viewModel::saveAvatarFromUri,
                    onGeneratePortrait = viewModel::generatePortrait,
                    onResetPortraitState = viewModel::resetPortraitState,
                    onSave = { entity, prevAvatar ->
                        viewModel.saveCharacter(entity, prevAvatar) {
                            val returnConv = lastChatConversationId
                            if (screen.returnToChat && returnConv != null) {
                                currentScreen = AppScreen.Chat(returnConv)
                            } else {
                                currentTab = MainTab.HOME
                                currentScreen = AppScreen.Tabs
                            }
                        }
                    },
                    onDelete = { entity ->
                        viewModel.deleteCharacter(entity) {
                            lastChatConversationId = null
                            currentTab = MainTab.HOME
                            currentScreen = AppScreen.Tabs
                        }
                    },
                    onBack = {
                        val returnConv = lastChatConversationId
                        if (screen.returnToChat && returnConv != null) {
                            currentScreen = AppScreen.Chat(returnConv)
                        } else {
                            currentScreen = AppScreen.Tabs
                        }
                    }
                )
            }

            is AppScreen.Chat -> {
                ChatScreen(
                    state = chatState,
                    isLiveAiConnected = viewModel.isLiveAiConnected,
                    onSendMessage = viewModel::sendMessage,
                    onRetry = viewModel::retryLastMessage,
                    onDismissError = viewModel::clearChatError,
                    onNewConversation = { charId ->
                        viewModel.startNewConversation(charId, defaultDialogTitle) { newConvId ->
                            lastChatConversationId = newConvId
                            currentScreen = AppScreen.Chat(newConvId)
                        }
                    },
                    onRenameConversation = viewModel::renameConversation,
                    onDeleteConversation = { convId ->
                        viewModel.deleteConversation(convId) {
                            lastChatConversationId = null
                            currentScreen = AppScreen.Tabs
                        }
                    },
                    onEditCharacter = { charId ->
                        currentScreen = AppScreen.Editor(characterId = charId, returnToChat = true)
                    },
                    onBack = {
                        currentScreen = AppScreen.Tabs
                    }
                )
            }

            AppScreen.Settings -> {
                SettingsScreen(
                    settings = settings,
                    isLiveAiConnected = viewModel.isLiveAiConnected,
                    characterCount = characterCount,
                    conversationCount = conversationCount,
                    messageCount = messageCount,
                    onSetThemeMode = viewModel::setThemeMode,
                    onSetResponseLength = viewModel::setResponseLength,
                    onSetCreativity = viewModel::setCreativity,
                    onSetStreamingEnabled = viewModel::setStreamingEnabled,
                    onClearAllChats = {
                        viewModel.clearAllConversations()
                        lastChatConversationId = null
                    },
                    onResetAllData = {
                        viewModel.resetAllData()
                        lastChatConversationId = null
                    },
                    onBack = {
                        currentScreen = AppScreen.Tabs
                    }
                )
            }
        }
    }
}

@Composable
private fun TabsContent(
    currentTab: MainTab,
    summaries: List<com.example.data.local.CharacterSummary>,
    characters: List<com.example.data.local.CharacterEntity>,
    conversations: List<com.example.data.local.ConversationWithCharacter>,
    isLiveAiConnected: Boolean,
    onOpenSettings: () -> Unit,
    onCreateCharacter: () -> Unit,
    onOpenCharacter: (Long) -> Unit,
    onOpenConversation: (Long) -> Unit,
    onRenameConversation: (Long, String) -> Unit,
    onDeleteConversation: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    AnimatedContent(
        targetState = currentTab,
        transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(150)) },
        label = "tab_content_transition",
        modifier = modifier
    ) { tab ->
        when (tab) {
            MainTab.HOME -> HomeScreen(
                summaries = summaries,
                latestConversation = conversations.firstOrNull(),
                isLiveAiConnected = isLiveAiConnected,
                onOpenSettings = onOpenSettings,
                onCreateCharacter = onCreateCharacter,
                onOpenCharacter = onOpenCharacter,
                onOpenConversation = onOpenConversation
            )

            MainTab.SAVED -> SavedScreen(
                conversations = conversations,
                characters = characters,
                onOpenConversation = onOpenConversation,
                onRenameConversation = onRenameConversation,
                onDeleteConversation = onDeleteConversation
            )
        }
    }
}
