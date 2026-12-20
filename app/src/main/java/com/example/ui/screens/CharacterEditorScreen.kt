package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.PortraitRequest
import com.example.data.local.CharacterEntity
import com.example.ui.components.CharacterAvatar
import com.example.ui.components.ConfirmActionDialog
import com.example.ui.viewmodel.PortraitGenUiState
import kotlinx.coroutines.launch

private val genderOptions = listOf("Женский", "Мужской", "Небинарный", "Другой")
private val temperamentOptions = listOf("Спокойный", "Весёлый", "Серьёзный", "Мечтательный", "Решительный", "Чуткий")
private val relationshipOptions = listOf("Друг", "Близкий человек", "Наставник", "Коллега", "Творческий партнёр", "Собеседник")
private val hairColors = listOf("Чёрные", "Каштановые", "Русые", "Светлые", "Рыжие", "Пепельные", "Необычный цвет")
private val eyeColors = listOf("Карие", "Голубые", "Зелёные", "Серые", "Янтарные", "Фиалковые")
private val clothingStyles = listOf("Повседневный", "Классический", "Уличный", "Фэнтези", "Киберпанк", "Минимализм")

@Composable
fun CharacterEditorScreen(
    editingCharacterId: Long?,
    portraitState: PortraitGenUiState,
    loadCharacter: suspend (Long) -> CharacterEntity?,
    saveAvatarFromUri: suspend (android.net.Uri) -> String?,
    onGeneratePortrait: (PortraitRequest) -> Unit,
    onResetPortraitState: () -> Unit,
    onSave: (CharacterEntity, String?) -> Unit,
    onDelete: (CharacterEntity) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler {
        onResetPortraitState()
        onBack()
    }

    val scope = rememberCoroutineScope()
    var loadedCharacter by remember { mutableStateOf<CharacterEntity?>(null) }
    var isInitialized by remember(editingCharacterId) { mutableStateOf(editingCharacterId == null) }

    var name by remember { mutableStateOf("") }
    var age by remember { mutableStateOf("") }
    var gender by remember { mutableStateOf("Женский") }
    var traits by remember { mutableStateOf("") }
    var temperament by remember { mutableStateOf("Спокойный") }
    var communicationStyle by remember { mutableStateOf("") }
    var interests by remember { mutableStateOf("") }
    var hobbies by remember { mutableStateOf("") }
    var biography by remember { mutableStateOf("") }
    var relationship by remember { mutableStateOf("Друг") }
    var speechStyle by remember { mutableStateOf("") }
    var quirks by remember { mutableStateOf("") }
    var freeformDescription by remember { mutableStateOf("") }

    var avatarPath by remember { mutableStateOf<String?>(null) }
    var originalAvatarPath by remember { mutableStateOf<String?>(null) }
    var appearanceMode by remember { mutableIntStateOf(0) } // 0 = Photo, 1 = AI

    var hairColor by remember { mutableStateOf("") }
    var hairstyle by remember { mutableStateOf("") }
    var eyeColor by remember { mutableStateOf("") }
    var approxAge by remember { mutableStateOf("") }
    var clothingStyle by remember { mutableStateOf("") }
    var appearanceFeatures by remember { mutableStateOf("") }

    var nameError by remember { mutableStateOf(false) }
    var showDeleteDialog by remember { mutableStateOf(false) }
    var isSavingPhoto by remember { mutableStateOf(false) }

    LaunchedEffect(editingCharacterId) {
        onResetPortraitState()
        if (editingCharacterId != null) {
            val ch = loadCharacter(editingCharacterId)
            if (ch != null) {
                loadedCharacter = ch
                name = ch.name
                age = ch.age
                gender = ch.gender.ifBlank { "Женский" }
                traits = ch.traits
                temperament = ch.temperament.ifBlank { "Спокойный" }
                communicationStyle = ch.communicationStyle
                interests = ch.interests
                hobbies = ch.hobbies
                biography = ch.biography
                relationship = ch.relationshipToUser.ifBlank { "Друг" }
                speechStyle = ch.speechStyle
                quirks = ch.quirks
                freeformDescription = ch.freeformDescription
                avatarPath = ch.avatarPath
                originalAvatarPath = ch.avatarPath
                hairColor = ch.hairColor
                hairstyle = ch.hairstyle
                eyeColor = ch.eyeColor
                approxAge = ch.approxAge
                clothingStyle = ch.clothingStyle
                appearanceFeatures = ch.appearanceFeatures
            }
            isInitialized = true
        }
    }

    LaunchedEffect(portraitState) {
        if (portraitState is PortraitGenUiState.Success) {
            avatarPath = portraitState.path
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                isSavingPhoto = true
                val saved = saveAvatarFromUri(uri)
                if (saved != null) {
                    avatarPath = saved
                }
                isSavingPhoto = false
            }
        }
    }

    val isEditing = editingCharacterId != null && loadedCharacter != null

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.statusBars)
            .imePadding(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp)
        ) {
            // Top bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = {
                        onResetPortraitState()
                        onBack()
                    },
                    modifier = Modifier.testTag("editor_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.chat_back_cd)
                    )
                }
                Text(
                    text = stringResource(
                        if (isEditing) R.string.edit_character_title else R.string.create_character_title
                    ),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.weight(1f)
                )
                if (isEditing) {
                    IconButton(
                        onClick = { showDeleteDialog = true },
                        modifier = Modifier.testTag("editor_delete_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Delete,
                            contentDescription = stringResource(R.string.action_delete_character),
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                } else {
                    androidx.compose.material3.TextButton(
                        onClick = {
                            onResetPortraitState()
                            onBack()
                        },
                        modifier = Modifier.testTag("editor_cancel_top_button")
                    ) {
                        Text(
                            text = stringResource(R.string.action_cancel),
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }
            }

            if (!isInitialized) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // Appearance card
                    item {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(24.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
                        ) {
                            Column(
                                modifier = Modifier.padding(18.dp),
                                verticalArrangement = Arrangement.spacedBy(14.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = stringResource(R.string.appearance_section_title),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.fillMaxWidth()
                                )

                                Box(contentAlignment = Alignment.Center) {
                                    CharacterAvatar(
                                        name = name.ifBlank { "S" },
                                        avatarPath = avatarPath,
                                        size = 112.dp,
                                        showRing = true
                                    )
                                    if (isSavingPhoto) {
                                        CircularProgressIndicator(modifier = Modifier.size(36.dp))
                                    }
                                }

                                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                                    SegmentedButton(
                                        selected = appearanceMode == 0,
                                        onClick = { appearanceMode = 0 },
                                        shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                                        modifier = Modifier.testTag("appearance_mode_photo")
                                    ) {
                                        Text(stringResource(R.string.appearance_tab_photo), maxLines = 1)
                                    }
                                    SegmentedButton(
                                        selected = appearanceMode == 1,
                                        onClick = { appearanceMode = 1 },
                                        shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                                        modifier = Modifier.testTag("appearance_mode_ai")
                                    ) {
                                        Text(stringResource(R.string.appearance_tab_ai), maxLines = 1)
                                    }
                                }

                                AnimatedContent(targetState = appearanceMode, label = "appearance_mode") { mode ->
                                    if (mode == 0) {
                                        OutlinedButton(
                                            onClick = {
                                                photoPickerLauncher.launch(
                                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                                )
                                            },
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(50.dp)
                                                .testTag("pick_photo_button"),
                                            shape = RoundedCornerShape(16.dp)
                                        ) {
                                            Icon(Icons.Outlined.PhotoLibrary, contentDescription = null)
                                            Spacer(Modifier.width(8.dp))
                                            Text(
                                                stringResource(
                                                    if (avatarPath == null) R.string.pick_photo_button else R.string.change_photo_button
                                                )
                                            )
                                        }
                                    } else {
                                        Column(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            ChipSelectorRow(
                                                label = stringResource(R.string.field_hair_color),
                                                options = hairColors,
                                                selected = hairColor,
                                                onSelect = { hairColor = it }
                                            )
                                            OutlinedTextField(
                                                value = hairstyle,
                                                onValueChange = { hairstyle = it },
                                                label = { Text(stringResource(R.string.field_hairstyle)) },
                                                singleLine = true,
                                                shape = RoundedCornerShape(14.dp),
                                                modifier = Modifier.fillMaxWidth()
                                            )
                                            ChipSelectorRow(
                                                label = stringResource(R.string.field_eye_color),
                                                options = eyeColors,
                                                selected = eyeColor,
                                                onSelect = { eyeColor = it }
                                            )
                                            OutlinedTextField(
                                                value = approxAge,
                                                onValueChange = { approxAge = it },
                                                label = { Text(stringResource(R.string.field_approx_age)) },
                                                singleLine = true,
                                                shape = RoundedCornerShape(14.dp),
                                                modifier = Modifier.fillMaxWidth()
                                            )
                                            ChipSelectorRow(
                                                label = stringResource(R.string.field_clothing_style),
                                                options = clothingStyles,
                                                selected = clothingStyle,
                                                onSelect = { clothingStyle = it }
                                            )
                                            OutlinedTextField(
                                                value = appearanceFeatures,
                                                onValueChange = { appearanceFeatures = it },
                                                label = { Text(stringResource(R.string.field_appearance_features)) },
                                                minLines = 2,
                                                shape = RoundedCornerShape(14.dp),
                                                modifier = Modifier.fillMaxWidth()
                                            )
                                            Button(
                                                onClick = {
                                                    onGeneratePortrait(
                                                        PortraitRequest(
                                                            hairColor = hairColor,
                                                            hairstyle = hairstyle,
                                                            eyeColor = eyeColor,
                                                            approxAge = approxAge.ifBlank { age },
                                                            clothingStyle = clothingStyle,
                                                            appearanceFeatures = appearanceFeatures,
                                                            extraDescription = freeformDescription
                                                        )
                                                    )
                                                },
                                                enabled = portraitState !is PortraitGenUiState.Loading,
                                                shape = RoundedCornerShape(16.dp),
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(50.dp)
                                                    .testTag("generate_portrait_button")
                                            ) {
                                                if (portraitState is PortraitGenUiState.Loading) {
                                                    CircularProgressIndicator(
                                                        modifier = Modifier.size(18.dp),
                                                        strokeWidth = 2.dp,
                                                        color = MaterialTheme.colorScheme.onPrimary
                                                    )
                                                    Spacer(Modifier.width(8.dp))
                                                    Text(stringResource(R.string.generating_portrait))
                                                } else {
                                                    Icon(Icons.Outlined.AutoAwesome, contentDescription = null)
                                                    Spacer(Modifier.width(8.dp))
                                                    Text(stringResource(R.string.generate_portrait_button))
                                                }
                                            }

                                            when (portraitState) {
                                                is PortraitGenUiState.Notice -> {
                                                    Surface(
                                                        shape = RoundedCornerShape(14.dp),
                                                        color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.7f),
                                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.35f))
                                                    ) {
                                                        Text(
                                                            text = portraitState.message,
                                                            style = MaterialTheme.typography.bodySmall,
                                                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                                                            modifier = Modifier.padding(12.dp)
                                                        )
                                                    }
                                                }
                                                is PortraitGenUiState.Error -> {
                                                    Surface(
                                                        shape = RoundedCornerShape(14.dp),
                                                        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f),
                                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.35f))
                                                    ) {
                                                        Column(
                                                            modifier = Modifier.padding(12.dp),
                                                            verticalArrangement = Arrangement.spacedBy(8.dp)
                                                        ) {
                                                            Text(
                                                                text = portraitState.message,
                                                                style = MaterialTheme.typography.bodySmall,
                                                                color = MaterialTheme.colorScheme.onErrorContainer
                                                            )
                                                            OutlinedButton(
                                                                onClick = {
                                                                    photoPickerLauncher.launch(
                                                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                                                    )
                                                                },
                                                                shape = RoundedCornerShape(12.dp),
                                                                modifier = Modifier.fillMaxWidth()
                                                            ) {
                                                                Icon(Icons.Outlined.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                                                                Spacer(Modifier.width(8.dp))
                                                                Text(stringResource(R.string.pick_photo_button))
                                                            }
                                                        }
                                                    }
                                                }
                                                else -> Unit
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Basic info
                    item {
                        EditorSectionCard(title = "Основное") {
                            OutlinedTextField(
                                value = name,
                                onValueChange = {
                                    name = it
                                    if (it.isNotBlank()) nameError = false
                                },
                                label = { Text(stringResource(R.string.field_name)) },
                                isError = nameError,
                                supportingText = if (nameError) {
                                    { Text(stringResource(R.string.error_name_required)) }
                                } else null,
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("character_name_input")
                            )
                            OutlinedTextField(
                                value = age,
                                onValueChange = { age = it },
                                label = { Text(stringResource(R.string.field_age)) },
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("character_age_input")
                            )
                            ChipSelectorRow(
                                label = stringResource(R.string.field_gender),
                                options = genderOptions,
                                selected = gender,
                                onSelect = { gender = it }
                            )
                        }
                    }

                    // Personality
                    item {
                        EditorSectionCard(title = "Личность и манера общения") {
                            OutlinedTextField(
                                value = traits,
                                onValueChange = { traits = it },
                                label = { Text(stringResource(R.string.field_traits)) },
                                minLines = 2,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("character_traits_input")
                            )
                            ChipSelectorRow(
                                label = stringResource(R.string.field_temperament),
                                options = temperamentOptions,
                                selected = temperament,
                                onSelect = { temperament = it }
                            )
                            OutlinedTextField(
                                value = communicationStyle,
                                onValueChange = { communicationStyle = it },
                                label = { Text(stringResource(R.string.field_comm_style)) },
                                minLines = 2,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth()
                            )
                            ChipSelectorRow(
                                label = stringResource(R.string.field_relationship),
                                options = relationshipOptions,
                                selected = relationship,
                                onSelect = { relationship = it }
                            )
                            OutlinedTextField(
                                value = speechStyle,
                                onValueChange = { speechStyle = it },
                                label = { Text(stringResource(R.string.field_speech_style)) },
                                minLines = 2,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = quirks,
                                onValueChange = { quirks = it },
                                label = { Text(stringResource(R.string.field_quirks)) },
                                minLines = 2,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }

                    // Background & freeform
                    item {
                        EditorSectionCard(title = "Интересы и история") {
                            OutlinedTextField(
                                value = interests,
                                onValueChange = { interests = it },
                                label = { Text(stringResource(R.string.field_interests)) },
                                minLines = 2,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = hobbies,
                                onValueChange = { hobbies = it },
                                label = { Text(stringResource(R.string.field_hobbies)) },
                                minLines = 2,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = biography,
                                onValueChange = { biography = it },
                                label = { Text(stringResource(R.string.field_bio)) },
                                minLines = 3,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = freeformDescription,
                                onValueChange = { freeformDescription = it },
                                label = { Text(stringResource(R.string.field_freeform_desc)) },
                                placeholder = { Text(stringResource(R.string.field_freeform_hint)) },
                                minLines = 4,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("character_freeform_input")
                            )
                        }
                    }

                    item { Spacer(Modifier.height(12.dp)) }
                }

                // Bottom submit CTA
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = 20.dp, vertical = 14.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = {
                                onResetPortraitState()
                                onBack()
                            },
                            modifier = Modifier
                                .height(54.dp)
                                .testTag("cancel_character_button"),
                            shape = RoundedCornerShape(18.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.action_cancel),
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                        Button(
                            onClick = {
                                if (name.isBlank()) {
                                    nameError = true
                                    return@Button
                                }
                                val entity = CharacterEntity(
                                    id = loadedCharacter?.id ?: 0L,
                                    name = name.trim(),
                                    age = age.trim(),
                                    gender = gender.trim(),
                                    traits = traits.trim(),
                                    temperament = temperament.trim(),
                                    communicationStyle = communicationStyle.trim(),
                                    interests = interests.trim(),
                                    hobbies = hobbies.trim(),
                                    biography = biography.trim(),
                                    relationshipToUser = relationship.trim(),
                                    speechStyle = speechStyle.trim(),
                                    quirks = quirks.trim(),
                                    freeformDescription = freeformDescription.trim(),
                                    avatarPath = avatarPath,
                                    hairColor = hairColor.trim(),
                                    hairstyle = hairstyle.trim(),
                                    eyeColor = eyeColor.trim(),
                                    approxAge = approxAge.trim(),
                                    clothingStyle = clothingStyle.trim(),
                                    appearanceFeatures = appearanceFeatures.trim(),
                                    createdAt = loadedCharacter?.createdAt ?: System.currentTimeMillis()
                                )
                                onSave(entity, originalAvatarPath)
                            },
                            modifier = Modifier
                                .weight(1f)
                                .height(54.dp)
                                .testTag("save_character_button"),
                            shape = RoundedCornerShape(18.dp)
                        ) {
                            Text(
                                text = stringResource(
                                    if (isEditing) R.string.action_save_changes else R.string.action_create_character
                                ),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }

    if (showDeleteDialog && loadedCharacter != null) {
        ConfirmActionDialog(
            title = stringResource(R.string.delete_character_confirm_title),
            body = stringResource(R.string.delete_character_confirm_body),
            confirmText = stringResource(R.string.action_delete),
            onConfirm = {
                showDeleteDialog = false
                onDelete(loadedCharacter!!)
            },
            onDismiss = { showDeleteDialog = false }
        )
    }
}

@Composable
private fun EditorSectionCard(
    title: String,
    content: @Composable () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            content()
        }
    }
}

@Composable
private fun ChipSelectorRow(
    label: String,
    options: List<String>,
    selected: String,
    onSelect: (String) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            options.forEach { option ->
                FilterChip(
                    selected = selected == option,
                    onClick = { onSelect(option) },
                    label = { Text(option, maxLines = 1) }
                )
            }
        }
    }
}
