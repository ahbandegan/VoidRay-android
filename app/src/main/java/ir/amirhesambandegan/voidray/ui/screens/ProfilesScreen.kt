package ir.amirhesambandegan.voidray.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.util.Log
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.filled.Update
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.NetworkCheck
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.VpnKey
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ir.amirhesambandegan.voidray.data.viewModel.ProfileSortMode
import ir.amirhesambandegan.voidray.data.viewModel.ProfilesViewModel
import ir.amirhesambandegan.voidray.domain.model.ServerProfile
import ir.amirhesambandegan.voidray.domain.model.Subscription
import ir.amirhesambandegan.voidray.ui.components.ProtocolBadge
import ir.amirhesambandegan.voidray.ui.components.ServerFlagAvatar
import ir.amirhesambandegan.voidray.ui.components.StarRayCard
import ir.amirhesambandegan.voidray.ui.components.StarRayCircleIconButton
import ir.amirhesambandegan.voidray.ui.components.StarRayEmptyStateCard
import ir.amirhesambandegan.voidray.ui.components.StarRaySwitch
import ir.amirhesambandegan.voidray.ui.components.UiFormatters
import ir.amirhesambandegan.voidray.ui.components.latencyColor
import ir.amirhesambandegan.voidray.ui.theme.VoidRayTheme
import org.koin.compose.viewmodel.koinViewModel

@Composable
fun ProfilesScreen(
    modifier: Modifier = Modifier,
    viewModel: ProfilesViewModel = koinViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current

    var showImportUrlDialog by remember { mutableStateOf(false) }
    var showActionsMenu by remember { mutableStateOf(false) }
    var showAddSubDialog by remember { mutableStateOf(false) }
    var editingProfile by remember { mutableStateOf<ServerProfile?>(null) }
    var deletingProfile by remember { mutableStateOf<ServerProfile?>(null) }
    var deletingSubscription by remember { mutableStateOf<Subscription?>(null) }
    val scrollState = rememberLazyListState()

    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            viewModel.importFromUri(uri)
        }
    }

    LaunchedEffect(Unit) {
        viewModel.message.collect { msg ->
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
        }
    }

    LaunchedEffect(Unit) {
        viewModel.exportedConfig.collect { (name, content) ->
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            clipboard.setPrimaryClip(ClipData.newPlainText(name, content))
            Toast.makeText(context, "Copied '$name' to clipboard", Toast.LENGTH_SHORT).show()
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
    ) {
        // Top Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    start = VoidRayTheme.spacing.pageMargin,
                    end = VoidRayTheme.spacing.pageMargin,
                    top = VoidRayTheme.spacing.gutterLg,
                    bottom = VoidRayTheme.spacing.gutterMd,
                ),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Profiles",
                    style = MaterialTheme.typography.headlineLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Text(
                    text = "Saved VPN configurations and subscriptions",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Box {
                IconButton(onClick = { showActionsMenu = !showActionsMenu }) {
                    Icon(Icons.Rounded.MoreVert, contentDescription = "More options")
                }
                DropdownMenu(
                    expanded = showActionsMenu,
                    onDismissRequest = {
                        showActionsMenu = false
                    },
                ) {
                    DropdownMenuItem(
                        onClick = {
                            viewModel.pingAllProfiles()
                            Toast.makeText(context, "Ping Subscriptions", Toast.LENGTH_SHORT).show()
                            showActionsMenu = false
                        },
                        text = {
                            Text(
                                text = if (uiState.isTestingAll) "Testing..." else "Ping All",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        },
                        leadingIcon = {
                            if (uiState.isTestingAll) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(14.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.NetworkCheck,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }
                    )
                    DropdownMenuItem(
                        onClick = {
                            val clipText = readClipboardText(context)
                            if (clipText.isNullOrBlank()) {
                                Toast.makeText(context, "Clipboard is empty", Toast.LENGTH_SHORT)
                                    .show()
                            } else {
                                viewModel.importSmart(clipText)
                            }
                            showActionsMenu = false
                        },
                        text = {
                            Text(
                                text = "Clipboard",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.ContentPaste,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    )
                    DropdownMenuItem(
                        onClick = {
                            showImportUrlDialog = true
                            showActionsMenu = false
                        },
                        text = {
                            Text(
                                text = "Import URL",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.Link,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    )
                    DropdownMenuItem(
                        onClick = {
                            filePickerLauncher.launch(arrayOf("*/*"))
                            showActionsMenu = false
                        },
                        text = {
                            Text(
                                text = "Import File",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.UploadFile,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    )
                    DropdownMenuItem(
                        onClick = {
                            showAddSubDialog = true
                            showActionsMenu = false
                        },
                        text = {
                            Text(
                                text = "Add Sub",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.PlaylistAdd,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    )
                    DropdownMenuItem(
                        onClick = {
                            viewModel.updateProfiles(uiState.subscriptions)
                            Toast.makeText(context, "Updating Subscriptions", Toast.LENGTH_SHORT).show()
                            showActionsMenu = false
                        },
                        text = {
                            Text(
                                text = "Update Subscriptions",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Default.Update,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    )
                }
            }
        }

        LazyColumn(
            state = scrollState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = VoidRayTheme.spacing.pageMargin,
                end = VoidRayTheme.spacing.pageMargin,
                bottom = VoidRayTheme.spacing.gutterXl,
            ),
            verticalArrangement = Arrangement.spacedBy(VoidRayTheme.spacing.gutterMd),
        ) {
            item(key = "top_anchor") {
                Spacer(Modifier.height(VoidRayTheme.spacing.gutterSm))
            }

            // Active Subscription Banners (with Quota Progress Bar)
            if (uiState.subscriptions.isNotEmpty()) {
                items(
                    items = uiState.subscriptions,
                    key = { "sub_${it.id}" },
                ) { sub ->
                    SubscriptionBannerCard(
                        subscription = sub,
                        isSelectedFilter = uiState.selectedSubscriptionId == sub.id,
                        isRefreshing = sub.id in uiState.refreshingSubscriptionIds,
                        onClick = {
                            val next =
                                if (uiState.selectedSubscriptionId == sub.id) null else sub.id
                            viewModel.selectSubscriptionFilter(next)
                        },
                        onRefresh = { viewModel.refreshSubscription(sub.id) },
                        onDelete = { deletingSubscription = sub },
                    )
                }
            }

            // Panel Notice Banner (non-connectable status/update notices separated cleanly)
            if (uiState.noticeProfiles.isNotEmpty()) {
                item(key = "panel_notices") {
                    SubscriptionNoticesBanner(notices = uiState.noticeProfiles)
                }
            }

            // Search Bar + Filter/Sort Row (shown when user has saved profiles)
            if (uiState.totalProfileCount > 0) {
                item(key = "profile_search") {
                    ProfileSearchField(
                        query = uiState.searchQuery,
                        onQueryChange = viewModel::onSearchQueryChange,
                    )
                }

                item(key = "filter_sort_row") {
                    ProfileFilterAndSortRow(
                        subscriptions = uiState.subscriptions,
                        selectedSubscriptionId = uiState.selectedSubscriptionId,
                        sortMode = uiState.sortMode,
                        onSelectFilter = viewModel::selectSubscriptionFilter,
                        onToggleSort = viewModel::toggleSortMode,
                    )
                }
            }

            // Saved Configurations Header
            item(key = "saved_header") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = VoidRayTheme.spacing.gutterXs),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Saved Configurations",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    val shownCount = uiState.profiles.size
                    Text(
                        text = if (shownCount == 1) "1 config" else "$shownCount configs",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            if (uiState.totalProfileCount == 0) {
                item(key = "empty_profiles") {
                    StarRayEmptyStateCard(
                        icon = Icons.Rounded.VpnKey,
                        title = "No Configurations Saved",
                        subtitle = "Import directly from clipboard (subscription URL, share links, Base64, or JSON) or pick a config file.",
                        actionLabel = "Import from Clipboard",
                        onAction = {
                            val clipText = readClipboardText(context)
                            if (clipText.isNullOrBlank()) {
                                showImportUrlDialog = true
                            } else {
                                viewModel.importSmart(clipText)
                            }
                        },
                    )
                }
            } else if (uiState.profiles.isEmpty()) {
                item(key = "no_matches") {
                    StarRayEmptyStateCard(
                        icon = Icons.Rounded.Search,
                        title = "No Matching Configs",
                        subtitle = "Try clearing your search or switching the subscription filter.",
                    )
                }
            } else {
                items(
                    items = uiState.profiles,
                    key = { "profile_${it.id}" },
                ) { profile ->
                    CompactProfileCard(
                        profile = profile,
                        isFavorite = profile.id in uiState.favoriteIds,
                        isPinging = profile.id in uiState.testingProfileIds,
                        onSelect = { viewModel.selectProfile(profile.id) },
                        onToggleFavorite = { viewModel.toggleFavorite(profile.id) },
                        onPing = { viewModel.pingProfile(profile.id) },
                        onCopy = { viewModel.exportProfile(profile) },
                        onEdit = { editingProfile = profile },
                        onDelete = { deletingProfile = profile },
                    )
                }
            }
        }
    }

    // Dialogs
    if (showImportUrlDialog) {
        ImportUrlDialog(
            onDismiss = { showImportUrlDialog = false },
            onImport = { text, name ->
                showImportUrlDialog = false
                viewModel.importSmart(text, name)
            },
        )
    }

    if (showAddSubDialog) {
        AddSubscriptionDialog(
            onDismiss = { showAddSubDialog = false },
            onAdd = { name, url, autoUpdate ->
                showAddSubDialog = false
                viewModel.addSubscription(name, url, autoUpdate)
            },
        )
    }

    editingProfile?.let { profile ->
        EditProfileDialog(
            profile = profile,
            onDismiss = { editingProfile = null },
            onSave = { updated ->
                editingProfile = null
                viewModel.updateProfile(updated)
            },
        )
    }

    deletingProfile?.let { profile ->
        ConfirmDeleteDialog(
            title = "Delete Profile",
            body = "Remove '${profile.name}'? If this configuration is currently connected, VoidRay will disconnect first.",
            onDismiss = { deletingProfile = null },
            onConfirm = {
                deletingProfile = null
                viewModel.deleteProfile(profile.id)
            },
        )
    }

    deletingSubscription?.let { sub ->
        ConfirmDeleteDialog(
            title = "Remove Subscription",
            body = "Remove '${sub.name}' and its synced profiles?",
            onDismiss = { deletingSubscription = null },
            onConfirm = {
                deletingSubscription = null
                viewModel.deleteSubscription(sub.id, deleteProfiles = true)
            },
        )
    }
}

@Composable
private fun ProfileFilterAndSortRow(
    subscriptions: List<Subscription>,
    selectedSubscriptionId: String?,
    sortMode: ProfileSortMode,
    onSelectFilter: (String?) -> Unit,
    onToggleSort: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(VoidRayTheme.spacing.gutterSm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Sort toggle chip
        val isFastest = sortMode == ProfileSortMode.FASTEST_PING
        Surface(
            onClick = onToggleSort,
            shape = VoidRayTheme.shapes.pill,
            color = if (isFastest) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                MaterialTheme.colorScheme.surface
            },
            border = BorderStroke(
                1.dp,
                if (isFastest) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
            ),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Icon(
                    imageVector = if (isFastest) Icons.Rounded.Bolt else Icons.AutoMirrored.Rounded.Sort,
                    contentDescription = null,
                    tint = if (isFastest) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier.size(15.dp),
                )
                Text(
                    text = sortMode.label,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (isFastest) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                )
            }
        }

        if (subscriptions.isNotEmpty()) {
            FilterChipPill(
                label = "All",
                selected = selectedSubscriptionId == null,
                onClick = { onSelectFilter(null) },
            )
            subscriptions.forEach { sub ->
                FilterChipPill(
                    label = sub.name,
                    selected = selectedSubscriptionId == sub.id,
                    onClick = { onSelectFilter(sub.id) },
                )
            }
            FilterChipPill(
                label = "Manual",
                selected = selectedSubscriptionId == ProfilesViewModel.MANUAL_FILTER_ID,
                onClick = { onSelectFilter(ProfilesViewModel.MANUAL_FILTER_ID) },
            )
        }
    }
}

@Composable
private fun FilterChipPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = VoidRayTheme.shapes.pill,
        color = if (selected) {
            MaterialTheme.colorScheme.secondaryContainer
        } else {
            MaterialTheme.colorScheme.surface
        },
        border = BorderStroke(
            1.dp,
            if (selected) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.outlineVariant,
        ),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = if (selected) {
                MaterialTheme.colorScheme.onSecondaryContainer
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
        )
    }
}

@Composable
private fun SubscriptionNoticesBanner(
    notices: List<ServerProfile>,
) {
    StarRayCard(
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = VoidRayTheme.spacing.gutterMd, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            notices.forEach { notice ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(VoidRayTheme.spacing.gutterSm),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Info,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(15.dp),
                    )
                    Text(
                        text = notice.name,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun ProfileSearchField(
    query: String,
    onQueryChange: (String) -> Unit,
) {
    var isFocused by remember { mutableStateOf(false) }
    val textFieldState = rememberTextFieldState(initialText = query)

    LaunchedEffect(textFieldState.text) {
        val current = textFieldState.text.toString()
        if (current != query) {
            onQueryChange(current)
        }
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = VoidRayTheme.shapes.md,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = 1.dp,
            color = if (isFocused) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.outlineVariant
            },
        ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = VoidRayTheme.spacing.gutterMd, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(VoidRayTheme.spacing.gutterSm),
        ) {
            Icon(
                imageVector = Icons.Rounded.Search,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
            Box(modifier = Modifier.weight(1f)) {
                if (textFieldState.text.isEmpty()) {
                    Text(
                        text = "Search country, profile, or protocol...",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                BasicTextField(
                    state = textFieldState,
                    lineLimits = TextFieldLineLimits.SingleLine,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(
                        color = MaterialTheme.colorScheme.onSurface,
                    ),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    modifier = Modifier
                        .fillMaxWidth()
                        .onFocusChanged { isFocused = it.isFocused },
                )
            }
            if (textFieldState.text.isNotEmpty()) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Clear search",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .size(18.dp)
                        .clickable {
                            textFieldState.clearText()
                            onQueryChange("")
                        },
                )
            }
        }
    }
}

@Composable
private fun QuickActionTile(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    StarRayCard(
        onClick = onClick,
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 6.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(
                VoidRayTheme.spacing.gutterXs,
                Alignment.CenterVertically
            ),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(22.dp),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun SubscriptionBannerCard(
    subscription: Subscription,
    isSelectedFilter: Boolean,
    isRefreshing: Boolean,
    onClick: () -> Unit,
    onRefresh: () -> Unit,
    onDelete: () -> Unit,
) {
    val countLabel =
        if (subscription.profileCount == 1) "1 config" else "${subscription.profileCount} configs"
    val used = subscription.usedBytes
    val total = subscription.totalBytes
    val remaining = subscription.remainingBytes
    val expiry = UiFormatters.formatExpiryDate(subscription.expireTimestamp)

    StarRayCard(
        highlighted = isSelectedFilter,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(VoidRayTheme.spacing.gutterLg),
            verticalArrangement = Arrangement.spacedBy(VoidRayTheme.spacing.gutterMd),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(VoidRayTheme.spacing.gutterMd),
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(VoidRayTheme.shapes.default)
                            .background(MaterialTheme.colorScheme.secondaryContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CloudSync,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.size(20.dp),
                        )
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = subscription.name,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "$countLabel • ${UiFormatters.formatRelativeTime(subscription.lastUpdatedAt)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                Spacer(modifier = Modifier.width(VoidRayTheme.spacing.gutterSm))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(VoidRayTheme.spacing.gutterXs),
                ) {
                    if (isRefreshing) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surface),
                            contentAlignment = Alignment.Center,
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    } else {
                        StarRayCircleIconButton(
                            icon = Icons.Rounded.Refresh,
                            contentDescription = "Refresh subscription",
                            onClick = onRefresh,
                            size = 36.dp,
                            iconSize = 18.dp,
                        )
                    }

                    StarRayCircleIconButton(
                        icon = Icons.Rounded.DeleteOutline,
                        contentDescription = "Delete subscription",
                        onClick = onDelete,
                        size = 36.dp,
                        iconSize = 18.dp,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // Data Quota Progress Bar
            if (used != null && total != null && total > 0L) {
                val fraction = (used.toFloat() / total.toFloat()).coerceIn(0f, 1f)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(fraction.coerceAtLeast(0.02f))
                                .fillMaxHeight()
                                .clip(CircleShape)
                                .background(VoidRayTheme.colors.accentGradient),
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "${UiFormatters.formatBytes(used)} / ${
                                UiFormatters.formatBytes(
                                    total
                                )
                            }",
                            style = VoidRayTheme.mono.monoSm,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        val rightMeta = buildString {
                            if (remaining != null) append("${UiFormatters.formatBytes(remaining)} left")
                            if (expiry != null) {
                                if (isNotEmpty()) append(" • ")
                                append("Exp $expiry")
                            }
                        }
                        if (rightMeta.isNotEmpty()) {
                            Text(
                                text = rightMeta,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Compact, high-density V2Ray-style profile card optimized for multi-link subscriptions:
 * shows Country Flag, Name, Active state, Protocol + Transport + Host, live Ping, Pin, and action menu.
 */
@Composable
private fun CompactProfileCard(
    profile: ServerProfile,
    isFavorite: Boolean,
    isPinging: Boolean,
    onSelect: () -> Unit,
    onToggleFavorite: () -> Unit,
    onPing: () -> Unit,
    onCopy: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    var menuExpanded by remember { mutableStateOf(false) }

    StarRayCard(
        highlighted = profile.isSelected,
        onClick = onSelect,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(VoidRayTheme.spacing.gutterMd),
        ) {
            ServerFlagAvatar(
                serverName = profile.name,
                serverHost = profile.serverAddress,
                size = 38.dp,
            )

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = profile.name,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (profile.isSelected) {
                        Text(
                            text = "Active",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    ProtocolBadge(protocol = profile.protocol)
                    Text(
                        text = UiFormatters.extractTransportSummary(profile),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                Text(
                    text = "${profile.serverAddress}:${profile.serverPort}",
                    style = VoidRayTheme.mono.monoSm,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            // Right side: Ping + Pin + Overflow Menu
            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Box(
                    modifier = Modifier
                        .clip(VoidRayTheme.shapes.sm)
                        .clickable(onClick = onPing)
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    if (isPinging) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(13.dp),
                            strokeWidth = 1.8.dp,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    } else {
                        Text(
                            text = UiFormatters.formatLatency(profile.latencyMs),
                            style = VoidRayTheme.mono.monoSm,
                            color = latencyColor(profile.latencyMs),
                            maxLines = 1,
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(
                        onClick = onToggleFavorite,
                        modifier = Modifier.size(30.dp),
                    ) {
                        Icon(
                            imageVector = if (isFavorite) Icons.Rounded.Star else Icons.Outlined.StarOutline,
                            contentDescription = if (isFavorite) "Unpin" else "Pin",
                            tint = if (isFavorite) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.size(18.dp),
                        )
                    }

                    Box {
                        IconButton(
                            onClick = { menuExpanded = true },
                            modifier = Modifier.size(30.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.MoreVert,
                                contentDescription = "More actions",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                        DropdownMenu(
                            expanded = menuExpanded,
                            onDismissRequest = { menuExpanded = false },
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        ) {
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        "Test Ping",
                                        style = MaterialTheme.typography.bodyMedium
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        Icons.Rounded.NetworkCheck,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                },
                                onClick = {
                                    menuExpanded = false
                                    onPing()
                                },
                            )
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        "Copy Config",
                                        style = MaterialTheme.typography.bodyMedium
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        Icons.Rounded.ContentCopy,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                },
                                onClick = {
                                    menuExpanded = false
                                    onCopy()
                                },
                            )
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        "Edit",
                                        style = MaterialTheme.typography.bodyMedium
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        Icons.Rounded.Edit,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                },
                                onClick = {
                                    menuExpanded = false
                                    onEdit()
                                },
                            )
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        "Delete",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.error,
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        Icons.Rounded.Delete,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(18.dp),
                                    )
                                },
                                onClick = {
                                    menuExpanded = false
                                    onDelete()
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ImportUrlDialog(
    onDismiss: () -> Unit,
    onImport: (rawText: String, fallbackName: String?) -> Unit,
) {
    val context = LocalContext.current
    var rawText by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        titleContentColor = MaterialTheme.colorScheme.onSurface,
        textContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        shape = VoidRayTheme.shapes.lg,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Import Configuration", style = MaterialTheme.typography.titleLarge)
                TextButton(
                    onClick = {
                        val clip = readClipboardText(context)
                        if (!clip.isNullOrBlank()) {
                            rawText = clip
                        } else {
                            Toast.makeText(context, "Clipboard is empty", Toast.LENGTH_SHORT).show()
                        }
                    },
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ContentPaste,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Paste", style = MaterialTheme.typography.labelLarge)
                }
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(VoidRayTheme.spacing.gutterMd)) {
                Text(
                    text = "Supports subscription URLs (https://), vless://, vmess://, trojan://, ss://, hy2://, tuic://, wg://, Base64 lists, or raw JSON.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Profile Name (Optional)") },
                    singleLine = true,
                    colors = starRayTextFieldColors(),
                    shape = VoidRayTheme.shapes.default,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = rawText,
                    onValueChange = { rawText = it },
                    label = { Text("Share Link or JSON") },
                    minLines = 3,
                    maxLines = 6,
                    colors = starRayTextFieldColors(),
                    shape = VoidRayTheme.shapes.default,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onImport(rawText, name.takeIf { it.isNotBlank() }) },
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ),
                shape = VoidRayTheme.shapes.default,
            ) {
                Text("Import", style = MaterialTheme.typography.labelLarge)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
    )
}

@Composable
private fun AddSubscriptionDialog(
    onDismiss: () -> Unit,
    onAdd: (name: String, url: String, autoUpdate: Boolean) -> Unit,
) {
    val context = LocalContext.current
    var name by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("") }
    var autoUpdate by remember { mutableStateOf(true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        titleContentColor = MaterialTheme.colorScheme.onSurface,
        shape = VoidRayTheme.shapes.lg,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Add Subscription", style = MaterialTheme.typography.titleLarge)
                TextButton(
                    onClick = {
                        val clip = readClipboardText(context)
                        if (!clip.isNullOrBlank()) {
                            url = clip.trim()
                        } else {
                            Toast.makeText(context, "Clipboard is empty", Toast.LENGTH_SHORT).show()
                        }
                    },
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ContentPaste,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Paste", style = MaterialTheme.typography.labelLarge)
                }
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(VoidRayTheme.spacing.gutterMd)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Subscription Name") },
                    placeholder = { Text("e.g. VoidRay Cloud Sync") },
                    singleLine = true,
                    colors = starRayTextFieldColors(),
                    shape = VoidRayTheme.shapes.default,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it },
                    label = { Text("Subscription URL") },
                    placeholder = { Text("https://...") },
                    singleLine = true,
                    colors = starRayTextFieldColors(),
                    shape = VoidRayTheme.shapes.default,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Auto Update",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = "Sync servers automatically every 24h",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    StarRaySwitch(
                        checked = autoUpdate,
                        onCheckedChange = { autoUpdate = it },
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onAdd(name, url, autoUpdate) },
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ),
                shape = VoidRayTheme.shapes.default,
            ) {
                Text("Add & Sync", style = MaterialTheme.typography.labelLarge)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
    )
}

@Composable
private fun EditProfileDialog(
    profile: ServerProfile,
    onDismiss: () -> Unit,
    onSave: (ServerProfile) -> Unit,
) {
    var name by remember(profile.id) { mutableStateOf(profile.name) }
    var address by remember(profile.id) { mutableStateOf(profile.serverAddress) }
    var portText by remember(profile.id) { mutableStateOf(profile.serverPort.toString()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        titleContentColor = MaterialTheme.colorScheme.onSurface,
        shape = VoidRayTheme.shapes.lg,
        title = { Text("Edit Profile", style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(VoidRayTheme.spacing.gutterMd)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Display Name") },
                    singleLine = true,
                    colors = starRayTextFieldColors(),
                    shape = VoidRayTheme.shapes.default,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = address,
                    onValueChange = { address = it },
                    label = { Text("Server Host") },
                    singleLine = true,
                    colors = starRayTextFieldColors(),
                    shape = VoidRayTheme.shapes.default,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = portText,
                    onValueChange = { input -> portText = input.filter { it.isDigit() } },
                    label = { Text("Port") },
                    singleLine = true,
                    colors = starRayTextFieldColors(),
                    shape = VoidRayTheme.shapes.default,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val parsedPort =
                        portText.toIntOrNull()?.coerceIn(1, 65535) ?: profile.serverPort
                    onSave(
                        profile.copy(
                            name = name.trim().ifBlank { profile.name },
                            serverAddress = address.trim().ifBlank { profile.serverAddress },
                            serverPort = parsedPort,
                            updatedAt = System.currentTimeMillis(),
                        ),
                    )
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ),
                shape = VoidRayTheme.shapes.default,
            ) {
                Text("Save", style = MaterialTheme.typography.labelLarge)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
    )
}

@Composable
private fun ConfirmDeleteDialog(
    title: String,
    body: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        titleContentColor = MaterialTheme.colorScheme.onSurface,
        textContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        shape = VoidRayTheme.shapes.lg,
        title = { Text(title, style = MaterialTheme.typography.titleLarge) },
        text = { Text(body, style = MaterialTheme.typography.bodyMedium) },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError,
                ),
                shape = VoidRayTheme.shapes.default,
            ) {
                Text("Delete", style = MaterialTheme.typography.labelLarge)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
    )
}

@Composable
internal fun starRayTextFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = MaterialTheme.colorScheme.primary,
    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
    focusedTextColor = MaterialTheme.colorScheme.onSurface,
    unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
    focusedLabelColor = MaterialTheme.colorScheme.primary,
    unfocusedLabelColor = MaterialTheme.colorScheme.onSurfaceVariant,
    cursorColor = MaterialTheme.colorScheme.primary,
)

private fun readClipboardText(context: Context): String? {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        ?: return null
    val clip = clipboard.primaryClip ?: return null
    if (clip.itemCount <= 0) return null
    return clip.getItemAt(0)?.coerceToText(context)?.toString()
}
