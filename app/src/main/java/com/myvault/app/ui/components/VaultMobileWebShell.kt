package com.myvault.app.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextButton
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.myvault.app.ui.theme.VaultShapes
import com.myvault.app.ui.theme.VaultThemeTokens
import com.myvault.app.ui.theme.contentTitleFontWeight
import kotlinx.coroutines.launch

data class VaultMobileWebNavigationItem(
    val label: String,
    val icon: ImageVector,
)

enum class VaultMobileWebApplicationDestination {
    Dashboard,
    Search,
    Settings,
}

enum class VaultMobileWebExplorerNodeType {
    Folder,
    Note,
    Document,
}

data class VaultMobileWebExplorerNode(
    val id: String,
    val label: String,
    val type: VaultMobileWebExplorerNodeType,
    val count: Int? = null,
    val children: List<VaultMobileWebExplorerNode> = emptyList(),
    val canAdd: Boolean = false,
    val canManage: Boolean = true,
    val pinned: Boolean = false,
    val description: String? = null,
    val colorKey: String? = null,
)

data class VaultMobileWebExplorerSection(
    val navigationIndex: Int,
    val nodes: List<VaultMobileWebExplorerNode> = emptyList(),
    val canAdd: Boolean = false,
)

/**
 * Native Android shell matching MyVault Web's phone layout: compact header,
 * hamburger navigation, left drawer, and no persistent bottom navigation.
 */
@Composable
fun VaultMobileWebShell(
    workspaceLabel: String,
    workspaceKey: String,
    accountEmail: String,
    onWorkspaceSelected: (String) -> Unit,
    items: List<VaultMobileWebNavigationItem>,
    selectedIndex: Int,
    onItemSelected: (Int) -> Unit,
    onDashboardSelected: () -> Unit,
    onSearchSelected: () -> Unit,
    onAttachmentsSelected: () -> Unit,
    onFavouritesSelected: () -> Unit,
    onSettingsSelected: () -> Unit,
    onBackupSelected: () -> Unit,
    onThemeSelected: () -> Unit,
    profile: DrawerIdentity = resolveDrawerIdentity(accountEmail, emptyMap(), null),
    onDrawerOpened: () -> Unit = {},
    onSaveDisplayName: (String, String, (Boolean) -> Unit) -> Unit = { _, _, complete -> complete(false) },
    backupRunning: Boolean = false,
    selectedApplicationDestination: VaultMobileWebApplicationDestination? = null,
    attachmentsSelected: Boolean = false,
    favouritesSelected: Boolean = false,
    reflectionsSelected: Boolean = false,
    onReflectionsSelected: () -> Unit = {},
    explorerSections: List<VaultMobileWebExplorerSection> = emptyList(),
    persistedExpandedExplorerKeys: Set<String> = emptySet(),
    onPersistExpandedExplorerKeys: (Set<String>) -> Unit = {},
    selectedExplorerNodeId: String? = null,
    highContrastTitles: Boolean = false,
    onExplorerNodeSelected: (Int, VaultMobileWebExplorerNode) -> Unit = { _, _ -> },
    onExplorerAddSelected: (Int, VaultMobileWebExplorerNode?) -> Unit = { _, _ -> },
    onExplorerMoreSelected: (Int, VaultMobileWebExplorerNode) -> Unit = { _, _ -> },
    contentStartsInMenuBar: Boolean = false,
    menuVisible: Boolean = true,
    drawerGesturesEnabled: Boolean = true,
    floatingOverlay: @Composable BoxScope.(drawerActive: Boolean) -> Unit = {},
    content: @Composable (onOpenNavigation: () -> Unit) -> Unit,
) {
    val colors = VaultThemeTokens.colors
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val drawerGestureEdgeWidth = with(density) { 24.dp.toPx() }
    val drawerGestureZoneHeight = with(density) { 200.dp.toPx() }
    val workspaceExpansionPrefix = "$workspaceKey::"
    var expandedExplorerKeys by rememberSaveable(workspaceKey) {
        mutableStateOf(
            persistedExpandedExplorerKeys
                .mapNotNull { it.removePrefix(workspaceExpansionPrefix).takeIf { key -> key != it } },
        )
    }
    var workspaceChooserOpen by rememberSaveable { mutableStateOf(false) }
    var profileOpen by rememberSaveable(profile.accountKey) { mutableStateOf(false) }
    var profileName by rememberSaveable(profile.accountKey) { mutableStateOf("") }
    var profileSaving by remember(profile.accountKey) { mutableStateOf(false) }
    var profileError by remember(profile.accountKey) { mutableStateOf(false) }

    LaunchedEffect(drawerState.currentValue) {
        if (drawerState.currentValue == DrawerValue.Open) onDrawerOpened()
    }

    fun persistExpandedKeys(updatedKeys: List<String>) {
        expandedExplorerKeys = updatedKeys.distinct()
        onPersistExpandedExplorerKeys(
            persistedExpandedExplorerKeys
                .filterNot { it.startsWith(workspaceExpansionPrefix) }
                .toSet() + expandedExplorerKeys.map { "$workspaceExpansionPrefix$it" },
        )
    }

    LaunchedEffect(workspaceKey, persistedExpandedExplorerKeys) {
        val restored = persistedExpandedExplorerKeys
            .mapNotNull { it.removePrefix(workspaceExpansionPrefix).takeIf { key -> key != it } }
        if (restored.toSet() != expandedExplorerKeys.toSet()) {
            expandedExplorerKeys = restored
        }
    }

    LaunchedEffect(selectedExplorerNodeId, explorerSections) {
        val selectedId = selectedExplorerNodeId ?: return@LaunchedEffect
        explorerSections.forEach { section ->
            val path = section.nodes.findExplorerPath(selectedId) ?: return@forEach
            val keys = buildList {
                add("section:${section.navigationIndex}")
                path.dropLast(1).forEach { node ->
                    add("node:${section.navigationIndex}:${node.type}:${node.id}")
                }
            }
            persistExpandedKeys(expandedExplorerKeys + keys)
        }
    }

    fun closeDrawerThen(action: () -> Unit) {
        scope.launch {
            drawerState.close()
            action()
        }
    }

    val drawerModifier = if (drawerGesturesEnabled) {
        Modifier.systemGestureExclusion { coordinates ->
            val height = coordinates.size.height.toFloat()
            val zoneTop = ((height - drawerGestureZoneHeight) / 2f).coerceAtLeast(0f)
            Rect(
                left = 0f,
                top = zoneTop,
                right = drawerGestureEdgeWidth.coerceAtMost(coordinates.size.width.toFloat()),
                bottom = (zoneTop + drawerGestureZoneHeight).coerceAtMost(height),
            )
        }
    } else {
        Modifier
    }

    ModalNavigationDrawer(
        modifier = drawerModifier,
        drawerState = drawerState,
        gesturesEnabled = drawerGesturesEnabled,
        scrimColor = colors.scrim,
        drawerContent = {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val drawerWidth = (maxWidth - 46.dp).coerceAtMost(366.dp).coerceAtLeast(0.dp)
                ModalDrawerSheet(
                    modifier = Modifier
                        .width(drawerWidth)
                        .fillMaxHeight(),
                    drawerContainerColor = colors.inset,
                    drawerContentColor = colors.text,
                    drawerShape = RectangleShape,
                    drawerTonalElevation = 0.dp,
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .statusBarsPadding(),
                    ) {
                        DrawerProfileHeader(
                            profile = profile,
                            workspaceLabel = workspaceLabel,
                            onWorkspaceSelected = { closeDrawerThen { workspaceChooserOpen = true } },
                            onEditName = { profileName = profile.displayName; profileError = false; profileOpen = true },
                            onSearch = { closeDrawerThen(onSearchSelected) },
                        )
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .verticalScroll(rememberScrollState())
                                .padding(end = 12.dp),
                        ) {
                            DrawerNavigationRow(
                                label = "Dashboard",
                                icon = Icons.Outlined.Home,
                                selected = selectedApplicationDestination == VaultMobileWebApplicationDestination.Dashboard,
                                onClick = { closeDrawerThen(onDashboardSelected) },
                            )
                            DrawerNavigationRow(
                                label = "Quick Library",
                                icon = Icons.AutoMirrored.Outlined.MenuBook,
                                selected = favouritesSelected,
                                onClick = { closeDrawerThen(onFavouritesSelected) },
                            )
                            val orderedItems = if (workspaceLabel == "Personal") {
                                items.withIndex().toList()
                            } else {
                                val explorerOrder = listOf("Qur'an", "Muslim Notebook", "Study", "Library", "Courses")
                                items.withIndex().sortedBy { indexed ->
                                    explorerOrder.indexOf(indexed.value.label).takeIf { it >= 0 } ?: Int.MAX_VALUE
                                }
                            }
                            orderedItems.forEach { indexedItem ->
                                val index = indexedItem.index
                                val item = indexedItem.value
                                val explorerSection = explorerSections.firstOrNull { it.navigationIndex == index }
                                if (explorerSection == null) {
                                    DrawerNavigationRow(
                                        label = item.label,
                                        icon = item.icon,
                                        selected = selectedIndex == index,
                                        onClick = { closeDrawerThen { onItemSelected(index) } },
                                    )
                                } else {
                                    val sectionKey = "section:$index"
                                    val expanded = sectionKey in expandedExplorerKeys
                                    DrawerExplorerSectionRow(
                                        label = item.label,
                                        icon = item.icon,
                                        selected = selectedIndex == index,
                                        expanded = expanded,
                                        canAdd = explorerSection.canAdd,
                                        onToggle = {
                                            persistExpandedKeys(expandedExplorerKeys.toggleKey(sectionKey))
                                        },
                                        onOpen = { closeDrawerThen { onItemSelected(index) } },
                                        onAdd = {
                                            closeDrawerThen { onExplorerAddSelected(index, null) }
                                        },
                                    )
                                    AnimatedVisibility(
                                        visible = expanded,
                                        enter = expandVertically(animationSpec = tween(160)) + fadeIn(animationSpec = tween(120)),
                                        exit = shrinkVertically(animationSpec = tween(145)) + fadeOut(animationSpec = tween(100)),
                                    ) {
                                        Column {
                                            explorerSection.nodes.forEach { node ->
                                                DrawerExplorerNode(
                                                    node = node,
                                                    sectionIndex = index,
                                                    depth = 0,
                                                    expandedKeys = expandedExplorerKeys,
                                                    selectedNodeId = selectedExplorerNodeId,
                                                    highContrastTitles = highContrastTitles,
                                                    onToggle = { key ->
                                                        persistExpandedKeys(expandedExplorerKeys.toggleKey(key))
                                                    },
                                                    onOpen = { selectedNode ->
                                                        closeDrawerThen { onExplorerNodeSelected(index, selectedNode) }
                                                    },
                                                    onAdd = { selectedNode ->
                                                        closeDrawerThen { onExplorerAddSelected(index, selectedNode) }
                                                    },
                                                    onMore = { selectedNode ->
                                                        closeDrawerThen { onExplorerMoreSelected(index, selectedNode) }
                                                    },
                                                )
                                            }
                                        }
                                    }
                                }
                                if (workspaceLabel != "Personal" && item.label == "Qur'an") {
                                    DrawerNavigationRow(
                                        label = "Reflections",
                                        icon = Icons.Outlined.ChatBubbleOutline,
                                        selected = reflectionsSelected,
                                        onClick = { closeDrawerThen(onReflectionsSelected) },
                                    )
                                }
                            }
                        }
                        DrawerUtilityRow(
                            accountEmail = accountEmail,
                            backupRunning = backupRunning,
                            onBackupSelected = { closeDrawerThen(onBackupSelected) },
                            onThemeSelected = { closeDrawerThen(onThemeSelected) },
                            onSettingsSelected = { closeDrawerThen(onSettingsSelected) },
                        )
                    }
                }
            }
        },
    ) {
        val menuButton: @Composable BoxScope.() -> Unit = {
            Surface(
                onClick = { scope.launch { drawerState.open() } },
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .size(40.dp),
                shape = VaultShapes.sm,
                color = Color.Transparent,
                contentColor = colors.textSecondary,
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.Menu,
                        contentDescription = "Open navigation",
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
        val drawerActive = drawerState.isOpen || drawerState.targetValue == DrawerValue.Open
        Box(modifier = Modifier.fillMaxSize()) {
            if (contentStartsInMenuBar) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(colors.bg)
                        .statusBarsPadding(),
                ) {
                    content { scope.launch { drawerState.open() } }
                    if (menuVisible) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(56.dp)
                                .padding(horizontal = 12.dp),
                            content = menuButton,
                        )
                    }
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(colors.bg),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .statusBarsPadding()
                            .height(56.dp)
                            .padding(horizontal = 12.dp),
                        content = menuButton,
                    )
                    Box(modifier = Modifier.weight(1f)) {
                        content { scope.launch { drawerState.open() } }
                    }
                }
            }

            floatingOverlay(drawerActive)
        }
    }

    BackHandler(enabled = drawerState.isOpen) {
        scope.launch { drawerState.close() }
    }

    if (profileOpen) {
        val validName = validDrawerName(profileName)
        AlertDialog(
            onDismissRequest = { if (!profileSaving) profileOpen = false },
            title = { Text("Display name") },
            containerColor = colors.surface,
            text = {
                OutlinedTextField(
                    value = profileName,
                    onValueChange = { profileName = it; profileError = false },
                    label = { Text("Display name") },
                    singleLine = true,
                    enabled = !profileSaving,
                    isError = !validName || profileError,
                    supportingText = if (!validName || profileError) ({ Text(if (!validName) "Use $DRAWER_NAME_MAX_LENGTH characters or fewer" else "Could not save. Please try again.") }) else null,
                )
            },
            confirmButton = {
                TextButton(enabled = validName && !profileSaving, onClick = {
                    profileSaving = true
                    onSaveDisplayName(profile.accountKey, profileName) { success ->
                        profileSaving = false
                        if (success) profileOpen = false else profileError = true
                    }
                }) { Text(if (profileSaving) "Saving..." else "Save") }
            },
            dismissButton = { TextButton(enabled = !profileSaving, onClick = { profileOpen = false }) { Text("Cancel") } },
        )
    }
    if (workspaceChooserOpen) {
        VaultActionModal(
            title = "Switch workspace",
            actions = listOf(
                VaultModalAction(
                    label = "Islamic Corpus",
                    icon = Icons.Outlined.AutoStories,
                    selected = workspaceLabel == "Islamic Corpus",
                    onClick = {
                        workspaceChooserOpen = false
                        if (workspaceLabel != "Islamic Corpus") onWorkspaceSelected("Islamic Corpus")
                    },
                ),
                VaultModalAction(
                    label = "Personal",
                    icon = Icons.Outlined.PersonOutline,
                    selected = workspaceLabel == "Personal",
                    onClick = {
                        workspaceChooserOpen = false
                        if (workspaceLabel != "Personal") onWorkspaceSelected("Personal")
                    },
                ),
            ),
            onDismiss = { workspaceChooserOpen = false },
        )
    }
}

private fun List<String>.toggleKey(key: String): List<String> =
    if (key in this) this - key else this + key

private fun List<VaultMobileWebExplorerNode>.findExplorerPath(
    selectedId: String,
): List<VaultMobileWebExplorerNode>? {
    for (node in this) {
        if (node.id == selectedId) return listOf(node)
        node.children.findExplorerPath(selectedId)?.let { childPath ->
            return listOf(node) + childPath
        }
    }
    return null
}

@Composable
private fun DrawerExplorerSectionRow(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    expanded: Boolean,
    canAdd: Boolean,
    onToggle: () -> Unit,
    onOpen: () -> Unit,
    onAdd: () -> Unit,
) {
    val colors = VaultThemeTokens.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 37.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Surface(
            onClick = onToggle,
            modifier = Modifier.size(27.dp),
            color = Color.Transparent,
            contentColor = colors.textSecondary,
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    if (expanded) Icons.Rounded.ExpandMore else Icons.Rounded.ChevronRight,
                    contentDescription = if (expanded) "Collapse $label" else "Expand $label",
                    modifier = Modifier.size(16.dp),
                )
            }
        }
        Row(
            modifier = Modifier
                .weight(1f)
                .clickable(onClick = onOpen),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(icon, null, modifier = Modifier.size(18.dp), tint = if (selected) colors.accent else colors.textSecondary)
            Text(
                text = label,
                modifier = Modifier.weight(1f),
                color = if (selected) colors.text else colors.textSecondary,
                fontSize = 15.sp,
                fontWeight = FontWeight.W700,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (canAdd) {
            Surface(
                onClick = onAdd,
                modifier = Modifier.size(31.dp),
                color = Color.Transparent,
                contentColor = colors.accent,
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.Add, contentDescription = "Add to $label", modifier = Modifier.size(18.dp))
                }
            }
        } else {
            Spacer(modifier = Modifier.width(4.dp))
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DrawerExplorerNode(
    node: VaultMobileWebExplorerNode,
    sectionIndex: Int,
    depth: Int,
    expandedKeys: List<String>,
    selectedNodeId: String?,
    highContrastTitles: Boolean,
    onToggle: (String) -> Unit,
    onOpen: (VaultMobileWebExplorerNode) -> Unit,
    onAdd: (VaultMobileWebExplorerNode) -> Unit,
    onMore: (VaultMobileWebExplorerNode) -> Unit,
) {
    val colors = VaultThemeTokens.colors
    val nodeKey = "node:$sectionIndex:${node.type}:${node.id}"
    val isFolder = node.type == VaultMobileWebExplorerNodeType.Folder
    val expanded = nodeKey in expandedKeys
    val selected = node.id == selectedNodeId
    val folderColor = folderSemanticColor(node.colorKey, colors.textSecondary)
    val ordinaryFileTitleColor = if (highContrastTitles) colors.text else colors.textSecondary
    val indent = (16 + depth.coerceAtMost(3) * 8).dp
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = if (node.type == VaultMobileWebExplorerNodeType.Folder) 36.dp else 31.dp)
            .padding(start = indent),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (isFolder) {
            Surface(
                onClick = { onToggle(nodeKey) },
                modifier = Modifier.size(24.dp),
                color = Color.Transparent,
                contentColor = colors.textMuted,
            ) {
                Box(contentAlignment = Alignment.Center) {
                    if (node.children.isNotEmpty()) {
                        Icon(
                            if (expanded) Icons.Rounded.ExpandMore else Icons.Rounded.ChevronRight,
                            contentDescription = if (expanded) "Collapse ${node.label}" else "Expand ${node.label}",
                            modifier = Modifier.size(14.dp),
                        )
                    }
                }
            }
        } else {
            Spacer(modifier = Modifier.width(24.dp))
        }
        Row(
            modifier = Modifier
                .weight(1f)
                .combinedClickable(
                    onClick = { if (isFolder) onToggle(nodeKey) else onOpen(node) },
                    onLongClick = if (node.canManage) ({ onMore(node) }) else null,
                ),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = when (node.type) {
                    VaultMobileWebExplorerNodeType.Folder -> Icons.Outlined.Folder
                    VaultMobileWebExplorerNodeType.Note -> Icons.Outlined.Description
                    VaultMobileWebExplorerNodeType.Document -> Icons.Outlined.PictureAsPdf
                },
                contentDescription = null,
                modifier = Modifier.size(if (node.type == VaultMobileWebExplorerNodeType.Folder) 18.dp else 16.dp),
                tint = if (node.type == VaultMobileWebExplorerNodeType.Folder && node.colorKey != null) {
                    folderColor
                } else if (selected) {
                    colors.accent
                } else {
                    colors.textSecondary
                },
            )
            Text(
                text = node.label,
                modifier = Modifier.weight(1f),
                color = if (node.type == VaultMobileWebExplorerNodeType.Folder && node.colorKey != null) {
                    folderColor
                } else if (selected) {
                    colors.text
                } else if (node.type == VaultMobileWebExplorerNodeType.Note || node.type == VaultMobileWebExplorerNodeType.Document) {
                    ordinaryFileTitleColor
                } else {
                    colors.textSecondary
                },
                fontSize = 14.sp,
                fontWeight = if (node.type == VaultMobileWebExplorerNodeType.Folder || selected) FontWeight.W700
                    else contentTitleFontWeight(
                        highContrastTitles && node.type in setOf(VaultMobileWebExplorerNodeType.Note, VaultMobileWebExplorerNodeType.Document),
                        FontWeight.W500,
                    ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            node.count?.let {
                Text(text = it.toString(), color = colors.textMuted, fontSize = 10.sp, fontWeight = FontWeight.W500)
            }
            if (selected && node.type != VaultMobileWebExplorerNodeType.Folder) {
                Box(modifier = Modifier.size(5.dp).background(colors.accent, CircleShape))
            }
        }
        if (node.canAdd) {
            Surface(onClick = { onAdd(node) }, modifier = Modifier.size(31.dp), color = Color.Transparent, contentColor = colors.accent) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.Add, contentDescription = "Add to ${node.label}", modifier = Modifier.size(17.dp))
                }
            }
        }
    }
    AnimatedVisibility(
        visible = (if (isFolder) expanded else true) && node.children.isNotEmpty(),
        enter = expandVertically(animationSpec = tween(160)) + fadeIn(animationSpec = tween(120)),
        exit = shrinkVertically(animationSpec = tween(145)) + fadeOut(animationSpec = tween(100)),
    ) {
        Column {
            node.children.forEach { child ->
                DrawerExplorerNode(
                    node = child,
                    sectionIndex = sectionIndex,
                    depth = depth + 1,
                    expandedKeys = expandedKeys,
                    selectedNodeId = selectedNodeId,
                    highContrastTitles = highContrastTitles,
                    onToggle = onToggle,
                    onOpen = onOpen,
                    onAdd = onAdd,
                    onMore = onMore,
                )
            }
        }
    }
}

@Composable
private fun DrawerProfileHeader(
    profile: DrawerIdentity,
    workspaceLabel: String,
    onWorkspaceSelected: () -> Unit,
    onEditName: () -> Unit,
    onSearch: () -> Unit,
) {
    val colors = VaultThemeTokens.colors

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 62.dp)
            .padding(start = 14.dp, top = 10.dp, end = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .clickable(onClick = onEditName)
                .semantics { contentDescription = "Edit MyVault display name" },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            DrawerProfilePhoto(profile)
            Column(modifier = Modifier.weight(1f).padding(start = 10.dp)) {
                Text(
                    text = profile.displayName,
                    color = colors.text,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.W700,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = workspaceLabel.uppercase(),
                    modifier = Modifier.clickable(onClick = onWorkspaceSelected)
                        .semantics { contentDescription = "Change workspace" },
                    color = colors.textMuted,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.W700,
                    maxLines = 1,
                )
            }
        }
        Surface(
            onClick = onSearch,
            modifier = Modifier.size(40.dp),
            shape = VaultShapes.sm,
            color = Color.Transparent,
            contentColor = colors.textSecondary,
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(Icons.Outlined.Search, contentDescription = "Global Search", modifier = Modifier.size(20.dp))
            }
        }
    }
}

@Composable
private fun DrawerNavigationRow(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val colors = VaultThemeTokens.colors
    val contentColor = if (selected) colors.text else colors.textSecondary
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 37.dp)
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Reserve the same leading column as expandable top-level destinations.
        Spacer(modifier = Modifier.width(27.dp))
        Icon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
            tint = if (selected) colors.accent else colors.textSecondary,
        )
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = label,
            modifier = Modifier.weight(1f),
            color = contentColor,
            fontSize = 14.sp,
            fontWeight = if (selected) FontWeight.W700 else FontWeight.W500,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun DrawerUtilityRow(
    accountEmail: String,
    backupRunning: Boolean,
    onBackupSelected: () -> Unit,
    onThemeSelected: () -> Unit,
    onSettingsSelected: () -> Unit,
) {
    val colors = VaultThemeTokens.colors
    val connected = accountEmail.isNotBlank()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .heightIn(min = 56.dp)
            .background(colors.elevated.copy(alpha = 0.48f))
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .height(40.dp)
                .clickable(onClick = onSettingsSelected)
                .padding(horizontal = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Outlined.Settings, null, modifier = Modifier.size(17.dp), tint = colors.textSecondary)
            Text(
                text = "Settings",
                modifier = Modifier.padding(start = 9.dp, end = 7.dp),
                color = colors.textSecondary,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.W500,
            )
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .background(if (connected) colors.success else colors.textMuted, CircleShape),
            )
        }
        Surface(
            onClick = onBackupSelected,
            modifier = Modifier.size(40.dp),
            shape = VaultShapes.sm,
            color = Color.Transparent,
            contentColor = colors.textSecondary,
        ) {
            Box(contentAlignment = Alignment.Center) {
                if (backupRunning) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        color = colors.accent,
                        strokeWidth = 2.dp,
                    )
                } else {
                    Icon(Icons.Rounded.Backup, contentDescription = "Back up to Google Drive", modifier = Modifier.size(19.dp))
                }
            }
        }
        Surface(
            onClick = onThemeSelected,
            modifier = Modifier.size(40.dp),
            shape = VaultShapes.sm,
            color = Color.Transparent,
            contentColor = colors.textSecondary,
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(Icons.Outlined.LightMode, contentDescription = "Change theme", modifier = Modifier.size(19.dp))
            }
        }
    }
}
