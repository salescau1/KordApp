package com.chordapp.ui.screens.setlists

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chordapp.localization.LocalAppStrings
import com.chordapp.ui.components.AppBackButton
import com.chordapp.ui.components.SourceBadge
import com.chordapp.ui.theme.*
import com.chordapp.viewmodels.SetlistTrackUi
import com.chordapp.viewmodels.SetlistTracklistViewModel
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SetlistTracklistScreen(
    setlistId: Long,
    viewModel: SetlistTracklistViewModel,
    onBackClick: () -> Unit,
    onSongClick: (sourceUrl: String, transpose: Int, capo: Int) -> Unit
) {
    val strings = LocalAppStrings.current
    val items by viewModel.items.collectAsState()
    val setlist by viewModel.setlist.collectAsState()
    val isLoading by viewModel.isLoading.collectAsState()
    val listState = rememberSaveable(setlistId, saver = LazyListState.Saver) { LazyListState() }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var menuExpanded by remember { mutableStateOf(false) }
    var showRename by remember { mutableStateOf(false) }
    var showDelete by remember { mutableStateOf(false) }

    LaunchedEffect(setlistId) { viewModel.loadSetlist(setlistId) }

    Scaffold(
        containerColor = Background,
        snackbarHost = {
            SnackbarHost(
                hostState = snackbar,
                modifier = Modifier.padding(bottom = 90.dp)
            )
        },
        topBar = {
            TracklistTopBar(
                title = setlist?.name ?: strings.navSetlists,
                songCount = items.size,
                menuExpanded = menuExpanded,
                onMenuChange = { menuExpanded = it },
                onBackClick = onBackClick,
                onRename = { showRename = true },
                onDelete = { showDelete = true }
            )
        }
    ) { padding ->
        TracklistBody(
            modifier = Modifier.padding(padding),
            items = items,
            isLoading = isLoading,
            listState = listState,
            onSongClick = onSongClick,
            onMove = viewModel::move,
            onDelete = { item ->
                viewModel.deleteItem(item.stored)
                scope.launch {
                    val result = snackbar.showSnackbar(strings.songRemoved, strings.undo)
                    if (result == SnackbarResult.ActionPerformed) viewModel.restoreItem(item.stored)
                }
            }
        )
    }

    if (showRename) {
        NameDialog(
            title = strings.renameSetlist,
            initial = setlist?.name.orEmpty(),
            onDismiss = { showRename = false },
            onConfirm = {
                viewModel.renameSetlist(it)
                showRename = false
            }
        )
    }

    if (showDelete) {
        AlertDialog(
            onDismissRequest = { showDelete = false },
            containerColor = CardSurface,
            shape = RoundedCornerShape(18.dp),
            title = {
                Text(
                    text = strings.deleteSetlistConfirmTitle,
                    color = PrimaryText,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    text = strings.deleteSetlistConfirmMessage,
                    color = MutedText,
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDelete = false
                        viewModel.deleteSetlist(onBackClick)
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ActiveHeart,
                        contentColor = Color.White
                    ),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text(strings.delete, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDelete = false }) {
                    Text(strings.cancel, color = MutedText)
                }
            }
        )
    }
}

@Composable
private fun NameDialog(
    title: String,
    initial: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    val strings = LocalAppStrings.current
    var value by remember(initial) { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CardSurface,
        shape = RoundedCornerShape(18.dp),
        title = {
            Text(
                text = title,
                color = PrimaryText,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            OutlinedTextField(
                value = value,
                onValueChange = { value = it },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = AccentGold,
                    unfocusedBorderColor = Border,
                    focusedTextColor = PrimaryText,
                    unfocusedTextColor = PrimaryText,
                    cursorColor = AccentGold
                ),
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            Button(
                enabled = value.isNotBlank(),
                onClick = { onConfirm(value) },
                colors = ButtonDefaults.buttonColors(
                    containerColor = AccentGold,
                    contentColor = OnAccent
                ),
                shape = RoundedCornerShape(10.dp)
            ) {
                Text(strings.save, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(strings.cancel, color = MutedText)
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TracklistTopBar(
    title: String,
    songCount: Int,
    menuExpanded: Boolean,
    onMenuChange: (Boolean) -> Unit,
    onBackClick: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit
) {
    val strings = LocalAppStrings.current
    TopAppBar(
        title = {
            Column {
                Text(
                    text = title,
                    color = PrimaryText,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = strings.savedSongsCount(songCount),
                    color = MutedText,
                    style = MaterialTheme.typography.bodySmall
                )
            }
        },
        navigationIcon = { AppBackButton(onBackClick) },
        actions = {
            IconButton(onClick = { onMenuChange(true) }) {
                Icon(Icons.Filled.MoreVert, strings.setlistOptions, tint = PrimaryText)
            }
            DropdownMenu(
                expanded = menuExpanded,
                onDismissRequest = { onMenuChange(false) },
                modifier = Modifier
                    .background(CardSurface)
                    .border(1.dp, Border, RoundedCornerShape(8.dp))
            ) {
                DropdownMenuItem(
                    text = { Text(strings.renameSetlist, color = PrimaryText) },
                    onClick = {
                        onMenuChange(false)
                        onRename()
                    }
                )
                DropdownMenuItem(
                    text = { Text(strings.delete, color = ActiveHeart, fontWeight = FontWeight.SemiBold) },
                    onClick = {
                        onMenuChange(false)
                        onDelete()
                    }
                )
            }
        },
        colors = TopAppBarDefaults.topAppBarColors(containerColor = Background)
    )
}

@Composable
private fun TracklistBody(
    modifier: Modifier,
    items: List<SetlistTrackUi>,
    isLoading: Boolean,
    listState: LazyListState,
    onSongClick: (String, Int, Int) -> Unit,
    onMove: (Int, Int) -> Unit,
    onDelete: (SetlistTrackUi) -> Unit
) {
    val strings = LocalAppStrings.current
    when {
        isLoading -> Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = AccentGold)
        }
        items.isEmpty() -> Box(
            modifier = modifier
                .fillMaxSize()
                .padding(horizontal = 32.dp, vertical = 48.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .background(MutedGold, CircleShape)
                        .border(1.dp, AccentGold.copy(alpha = 0.4f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.QueueMusic,
                        contentDescription = null,
                        tint = AccentGold,
                        modifier = Modifier.size(30.dp)
                    )
                }
                Text(
                    text = strings.noSongsInSetlist,
                    color = PrimaryText,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center
                )
            }
        }
        else -> LazyColumn(
            modifier = modifier.fillMaxSize(),
            state = listState,
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 104.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            itemsIndexed(items, key = { _, item -> item.stored.id }) { index, item ->
                TracklistRow(index, item, items.size, onSongClick, onMove, onDelete)
            }
        }
    }
}

@Composable
private fun TracklistRow(
    index: Int,
    item: SetlistTrackUi,
    itemCount: Int,
    onSongClick: (String, Int, Int) -> Unit,
    onMove: (Int, Int) -> Unit,
    onDelete: (SetlistTrackUi) -> Unit
) {
    val strings = LocalAppStrings.current
    var dragTotal by remember { mutableStateOf(0f) }
    val cardShape = RoundedCornerShape(14.dp)

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clip(cardShape)
            .clickable(enabled = item.available) {
                item.resolvedSourceUrl?.let { url ->
                    onSongClick(url, item.stored.transpose, item.stored.capo)
                }
            },
        shape = cardShape,
        colors = CardDefaults.cardColors(containerColor = CardSurface),
        border = BorderStroke(1.dp, Border)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, top = 11.dp, bottom = 11.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Track Index Badge
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .background(Border.copy(alpha = 0.28f), RoundedCornerShape(9.dp))
                    .border(1.dp, Border.copy(alpha = 0.6f), RoundedCornerShape(9.dp)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "${index + 1}",
                    color = MutedText,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.title,
                    color = if (item.available) PrimaryText else MutedText,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = item.artist,
                        color = MutedText,
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (item.available) {
                        SourceBadge(source = item.source, compact = true)
                    } else {
                        Text(
                            text = "• ${strings.unavailable}",
                            color = MutedText,
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                    if (item.stored.transpose != 0) {
                        val sign = if (item.stored.transpose > 0) "+" else ""
                        Box(
                            modifier = Modifier
                                .background(MutedGold, RoundedCornerShape(4.dp))
                                .padding(horizontal = 5.dp, vertical = 1.dp)
                        ) {
                            Text(
                                text = "${sign}${item.stored.transpose}",
                                color = AccentGold,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    if (item.stored.capo != 0) {
                        Box(
                            modifier = Modifier
                                .background(MutedGold, RoundedCornerShape(4.dp))
                                .padding(horizontal = 5.dp, vertical = 1.dp)
                        ) {
                            Text(
                                text = "Capo ${item.stored.capo}",
                                color = AccentGold,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            IconButton(
                onClick = { onDelete(item) },
                modifier = Modifier.size(36.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Delete,
                    contentDescription = strings.deleteSong,
                    tint = ActiveHeart,
                    modifier = Modifier.size(19.dp)
                )
            }

            Icon(
                imageVector = Icons.Filled.DragHandle,
                contentDescription = strings.dragToReorder,
                tint = MutedText,
                modifier = Modifier
                    .size(40.dp)
                    .padding(8.dp)
                    .pointerInput(index, itemCount) {
                        detectDragGesturesAfterLongPress(
                            onDragStart = { dragTotal = 0f },
                            onDragEnd = {
                                val target = when {
                                    dragTotal < -48f -> index - 1
                                    dragTotal > 48f -> index + 1
                                    else -> index
                                }.coerceIn(0, itemCount - 1)
                                onMove(index, target)
                                dragTotal = 0f
                            },
                            onDragCancel = { dragTotal = 0f },
                            onDrag = { change, amount ->
                                change.consume()
                                dragTotal += amount.y
                            }
                        )
                    }
            )
        }
    }
}
