package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.browser.BrowserTabState
import com.example.data.ProfileEntity
import com.example.data.RecentlyClosedTabEntity
import com.example.data.TabGroupEntity
import com.example.data.UrlUtils
import com.example.ui.theme.HydraTheme
import com.example.ui.theme.ProfileColorToken

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TabsScreen(
    tabs: List<BrowserTabState>,
    activeTabId: String?,
    tabGroups: List<TabGroupEntity>,
    recentlyClosed: List<RecentlyClosedTabEntity>,
    onBack: () -> Unit,
    onSelectTab: (String) -> Unit,
    onNewTab: (Boolean) -> Unit,
    onDuplicateTab: (String) -> Unit,
    onCloseTab: (String) -> Unit,
    onCloseAllIncognito: () -> Unit,
    onCreateGroup: (String, String, String?) -> Unit,
    onRenameGroup: (TabGroupEntity, String, String) -> Unit,
    onToggleGroupCollapse: (TabGroupEntity) -> Unit,
    onDeleteGroup: (Long) -> Unit,
    onAssignTabToGroup: (String, Long?) -> Unit,
    onReopenRecentlyClosed: (RecentlyClosedTabEntity) -> Unit,
    onClearRecentlyClosed: () -> Unit
) {
    BackHandler(onBack = onBack)
    val isDark = HydraTheme.extendedColors.isDark
    var selectedSegment by remember { mutableIntStateOf(0) } // 0=Tabs, 1=Private, 2=Recent
    var showCreateGroupDialog by remember { mutableStateOf(false) }
    var editingGroup by remember { mutableStateOf<TabGroupEntity?>(null) }

    val normalTabs = remember(tabs) { tabs.filterNot { it.isIncognito } }
    val privateTabs = remember(tabs) { tabs.filter { it.isIncognito } }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Tabs") },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("tabs_back_button")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    if (selectedSegment == 0) {
                        IconButton(
                            onClick = { showCreateGroupDialog = true },
                            modifier = Modifier.testTag("tabs_new_group_button")
                        ) {
                            Icon(Icons.Default.CreateNewFolder, contentDescription = "Create tab group")
                        }
                    } else if (selectedSegment == 1 && privateTabs.isNotEmpty()) {
                        TextButton(onClick = onCloseAllIncognito) {
                            Text("Close all")
                        }
                    } else if (selectedSegment == 2 && recentlyClosed.isNotEmpty()) {
                        TextButton(onClick = onClearRecentlyClosed) {
                            Text("Clear")
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        },
        floatingActionButton = {
            if (selectedSegment != 2) {
                ExtendedFloatingActionButton(
                    onClick = { onNewTab(selectedSegment == 1) },
                    icon = {
                        Icon(
                            imageVector = if (selectedSegment == 1) Icons.Outlined.VisibilityOff else Icons.Default.Add,
                            contentDescription = null
                        )
                    },
                    text = { Text(if (selectedSegment == 1) "Private tab" else "New tab") },
                    containerColor = if (selectedSegment == 1) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary,
                    contentColor = if (selectedSegment == 1) MaterialTheme.colorScheme.onTertiary else MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.testTag("tabs_new_tab_fab")
                )
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(innerPadding)
        ) {
            SingleChoiceSegmentedButtonRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp)
            ) {
                listOf(
                    "Tabs (${normalTabs.size})",
                    "Private (${privateTabs.size})",
                    "Closed (${recentlyClosed.size})"
                ).forEachIndexed { index, label ->
                    SegmentedButton(
                        selected = selectedSegment == index,
                        onClick = { selectedSegment = index },
                        shape = SegmentedButtonDefaults.itemShape(index, 3)
                    ) {
                        Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }

            when (selectedSegment) {
                0 -> {
                    LazyColumn(
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        // Tab Groups
                        tabGroups.forEach { group ->
                            val groupColor = ProfileColorToken.fromKey(group.colorKey).resolve(isDark)
                            val groupTabs = normalTabs.filter { it.groupId == group.id }
                            item(key = "group_${group.id}") {
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = groupColor.copy(alpha = 0.14f),
                                    border = BorderStroke(1.dp, groupColor.copy(alpha = 0.45f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { onToggleGroupCollapse(group) }
                                            .padding(horizontal = 12.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Folder,
                                            contentDescription = null,
                                            tint = groupColor,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            text = "${group.name} (${groupTabs.size})",
                                            style = MaterialTheme.typography.titleSmall,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.weight(1f)
                                        )
                                        IconButton(onClick = { editingGroup = group }, modifier = Modifier.size(32.dp)) {
                                            Icon(Icons.Default.Edit, contentDescription = "Edit group", modifier = Modifier.size(16.dp))
                                        }
                                        IconButton(onClick = { onDeleteGroup(group.id) }, modifier = Modifier.size(32.dp)) {
                                            Icon(Icons.Default.DeleteOutline, contentDescription = "Delete group", modifier = Modifier.size(16.dp))
                                        }
                                        Icon(
                                            imageVector = if (group.isCollapsed) Icons.Default.ExpandMore else Icons.Default.ExpandLess,
                                            contentDescription = null
                                        )
                                    }
                                }
                            }
                            if (!group.isCollapsed) {
                                items(groupTabs, key = { it.id }) { tab ->
                                    TabRowCard(
                                        tab = tab,
                                        isActive = tab.id == activeTabId,
                                        accentColor = groupColor,
                                        groups = tabGroups,
                                        onSelect = { onSelectTab(tab.id) },
                                        onDuplicate = { onDuplicateTab(tab.id) },
                                        onClose = { onCloseTab(tab.id) },
                                        onAssignGroup = { gid -> onAssignTabToGroup(tab.id, gid) }
                                    )
                                }
                            }
                        }

                        // Ungrouped normal tabs
                        val ungrouped = normalTabs.filter { tab ->
                            tab.groupId == null || tabGroups.none { it.id == tab.groupId }
                        }
                        items(ungrouped, key = { it.id }) { tab ->
                            TabRowCard(
                                tab = tab,
                                isActive = tab.id == activeTabId,
                                accentColor = MaterialTheme.colorScheme.primary,
                                groups = tabGroups,
                                onSelect = { onSelectTab(tab.id) },
                                onDuplicate = { onDuplicateTab(tab.id) },
                                onClose = { onCloseTab(tab.id) },
                                onAssignGroup = { gid -> onAssignTabToGroup(tab.id, gid) }
                            )
                        }
                        item { Spacer(Modifier.height(80.dp)) }
                    }
                }

                1 -> {
                    if (privateTabs.isEmpty()) {
                        Box(
                            modifier = Modifier.fillMaxSize().padding(32.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.VisibilityOff,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.tertiary,
                                    modifier = Modifier.size(48.dp)
                                )
                                Text("No private incognito tabs", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    "Private tabs never save history or restore on restart, and clear cookies when closed.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(privateTabs, key = { it.id }) { tab ->
                                TabRowCard(
                                    tab = tab,
                                    isActive = tab.id == activeTabId,
                                    accentColor = MaterialTheme.colorScheme.tertiary,
                                    groups = emptyList(),
                                    onSelect = { onSelectTab(tab.id) },
                                    onDuplicate = { onDuplicateTab(tab.id) },
                                    onClose = { onCloseTab(tab.id) },
                                    onAssignGroup = {}
                                )
                            }
                            item { Spacer(Modifier.height(80.dp)) }
                        }
                    }
                }

                2 -> {
                    if (recentlyClosed.isEmpty()) {
                        Box(
                            modifier = Modifier.fillMaxSize().padding(32.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.History,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(48.dp)
                                )
                                Text("No recently closed tabs", style = MaterialTheme.typography.titleMedium)
                            }
                        }
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(recentlyClosed, key = { it.id }) { item ->
                                Card(
                                    shape = RoundedCornerShape(14.dp),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { onReopenRecentlyClosed(item) }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(14.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Restore,
                                            contentDescription = "Reopen",
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = item.title,
                                                style = MaterialTheme.typography.titleSmall,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = item.url,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreateGroupDialog) {
        NameAndColorDialog(
            dialogTitle = "New tab group",
            initialName = "",
            initialColorKey = "teal",
            onDismiss = { showCreateGroupDialog = false },
            onSave = { name, colorKey ->
                onCreateGroup(name, colorKey, null)
                showCreateGroupDialog = false
            }
        )
    }

    editingGroup?.let { group ->
        NameAndColorDialog(
            dialogTitle = "Edit tab group",
            initialName = group.name,
            initialColorKey = group.colorKey,
            onDismiss = { editingGroup = null },
            onSave = { name, colorKey ->
                onRenameGroup(group, name, colorKey)
                editingGroup = null
            }
        )
    }
}

@Composable
private fun TabRowCard(
    tab: BrowserTabState,
    isActive: Boolean,
    accentColor: androidx.compose.ui.graphics.Color,
    groups: List<TabGroupEntity>,
    onSelect: () -> Unit,
    onDuplicate: () -> Unit,
    onClose: () -> Unit,
    onAssignGroup: (Long?) -> Unit
) {
    var showGroupMenu by remember { mutableStateOf(false) }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isActive) {
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
            } else {
                MaterialTheme.colorScheme.surface
            }
        ),
        border = BorderStroke(
            width = if (isActive) 1.5.dp else 1.dp,
            color = if (isActive) accentColor else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onSelect)
            .testTag("tab_card_${tab.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(accentColor)
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = tab.title.ifBlank { "New Tab" },
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (UrlUtils.isNewTabUrl(tab.url)) "New Tab Page" else UrlUtils.extractHost(tab.url),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (!tab.isIncognito && groups.isNotEmpty()) {
                Box {
                    IconButton(onClick = { showGroupMenu = true }, modifier = Modifier.size(36.dp)) {
                        Icon(Icons.Default.Folder, contentDescription = "Move to group", modifier = Modifier.size(18.dp))
                    }
                    DropdownMenu(
                        expanded = showGroupMenu,
                        onDismissRequest = { showGroupMenu = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text("No group") },
                            onClick = {
                                showGroupMenu = false
                                onAssignGroup(null)
                            }
                        )
                        groups.forEach { g ->
                            DropdownMenuItem(
                                text = { Text(g.name) },
                                onClick = {
                                    showGroupMenu = false
                                    onAssignGroup(g.id)
                                }
                            )
                        }
                    }
                }
            }
            IconButton(onClick = onDuplicate, modifier = Modifier.size(36.dp)) {
                Icon(Icons.Default.ContentCopy, contentDescription = "Duplicate tab", modifier = Modifier.size(18.dp))
            }
            IconButton(onClick = onClose, modifier = Modifier.size(36.dp)) {
                Icon(Icons.Default.Close, contentDescription = "Close tab", modifier = Modifier.size(18.dp))
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileSwitcherSheet(
    profiles: List<ProfileEntity>,
    activeProfileId: Long,
    onDismiss: () -> Unit,
    onSelectProfile: (Long) -> Unit,
    onCreateProfile: (String, String) -> Unit,
    onUpdateProfile: (ProfileEntity, String, String) -> Unit,
    onDeleteProfile: (ProfileEntity) -> Unit
) {
    val isDark = HydraTheme.extendedColors.isDark
    var showCreateDialog by remember { mutableStateOf(false) }
    var editingProfile by remember { mutableStateOf<ProfileEntity?>(null) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("Browser Profiles", style = MaterialTheme.typography.titleLarge)
                    Text(
                        "Separate cookies, logins, bookmarks & history • Shared home pins",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            profiles.forEach { profile ->
                val isSelected = profile.id == activeProfileId
                val color = ProfileColorToken.fromKey(profile.colorKey).resolve(isDark)

                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = if (isSelected) color.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(
                        if (isSelected) 1.5.dp else 1.dp,
                        if (isSelected) color else MaterialTheme.colorScheme.outlineVariant
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            onSelectProfile(profile.id)
                            onDismiss()
                        }
                        .testTag("profile_option_${profile.id}")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(color),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = profile.name.firstOrNull()?.uppercase() ?: "P",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(profile.name, style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = if (isSelected) "Active profile" else "Tap to switch profile",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (isSelected) {
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = "Active",
                                tint = color
                            )
                        }
                        IconButton(onClick = { editingProfile = profile }) {
                            Icon(Icons.Default.Edit, contentDescription = "Rename or recolor profile")
                        }
                        if (!profile.isDefault) {
                            IconButton(onClick = { onDeleteProfile(profile) }) {
                                Icon(
                                    Icons.Default.DeleteOutline,
                                    contentDescription = "Delete profile",
                                    tint = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                }
            }

            OutlinedButton(
                onClick = { showCreateDialog = true },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("create_profile_button")
            ) {
                Icon(Icons.Default.Add, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Add new profile")
            }
        }
    }

    if (showCreateDialog) {
        NameAndColorDialog(
            dialogTitle = "New profile",
            initialName = "",
            initialColorKey = "violet",
            onDismiss = { showCreateDialog = false },
            onSave = { name, colorKey ->
                onCreateProfile(name, colorKey)
                showCreateDialog = false
                onDismiss()
            }
        )
    }

    editingProfile?.let { prof ->
        NameAndColorDialog(
            dialogTitle = "Rename & recolor profile",
            initialName = prof.name,
            initialColorKey = prof.colorKey,
            onDismiss = { editingProfile = null },
            onSave = { name, colorKey ->
                onUpdateProfile(prof, name, colorKey)
                editingProfile = null
            }
        )
    }
}

@Composable
private fun NameAndColorDialog(
    dialogTitle: String,
    initialName: String,
    initialColorKey: String,
    onDismiss: () -> Unit,
    onSave: (String, String) -> Unit
) {
    val isDark = HydraTheme.extendedColors.isDark
    var name by remember { mutableStateOf(initialName) }
    var colorKey by remember { mutableStateOf(initialColorKey) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(dialogTitle) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Accent color", style = MaterialTheme.typography.labelLarge)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(ProfileColorToken.entries) { token ->
                        val resolved = token.resolve(isDark)
                        val selected = token.key == colorKey
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(resolved)
                                .clickable { colorKey = token.key },
                            contentAlignment = Alignment.Center
                        ) {
                            if (selected) {
                                Icon(
                                    imageVector = Icons.Default.Check,
                                    contentDescription = token.label,
                                    tint = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { if (name.isNotBlank()) onSave(name.trim(), colorKey) },
                enabled = name.isNotBlank()
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
