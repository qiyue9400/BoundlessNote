package com.boundlessnote.app.ui.bookshelf

import android.graphics.BitmapFactory
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Article
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.material.icons.rounded.AccessTime
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AllInclusive
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.RestoreFromTrash
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.boundlessnote.app.model.AppPreferences
import com.boundlessnote.app.model.FolderItem
import com.boundlessnote.app.model.GridPattern
import com.boundlessnote.app.model.NoteMode
import com.boundlessnote.app.model.NoteSortMode
import com.boundlessnote.app.model.NoteSummary
import com.boundlessnote.app.model.PagePreset
import com.boundlessnote.app.model.PaperBackground
import com.boundlessnote.app.ui.editor.PaperTemplateGalleryGrid
import com.boundlessnote.app.ui.theme.BoundlessColors
import com.boundlessnote.app.ui.theme.GlassPillSurface
import com.boundlessnote.app.ui.theme.liquidBounceClickable
import com.boundlessnote.app.ui.theme.liquidGlassAmbientBackdrop
import com.boundlessnote.app.viewmodel.AppUiState
import com.boundlessnote.app.viewmodel.AppViewModel
import com.boundlessnote.app.viewmodel.BookshelfFilter
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun BookshelfScreen(
    viewModel: AppViewModel,
    state: AppUiState,
    onImportPdfAsNewNote: () -> Unit,
    onImportBnote: () -> Unit
) {
    var compactDrawerOpen by remember { mutableStateOf(false) }
    var showCreateFolderDialog by remember { mutableStateOf(false) }
    var showNewPagedDialog by remember { mutableStateOf(false) }
    var renamingNote by remember { mutableStateOf<NoteSummary?>(null) }
    var movingNote by remember { mutableStateOf<NoteSummary?>(null) }
    var showSortMenu by remember { mutableStateOf(false) }
    var showImportMenu by remember { mutableStateOf(false) }

    val notes = remember(state) { state.filteredNotes() }
    val allTags = remember(state.library.notes) { state.allTags() }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .liquidGlassAmbientBackdrop()
            .statusBarsPadding()
    ) {
        val isPhone = maxWidth < 520.dp
        val wideLayout = maxWidth >= 840.dp
        val wideSidebarOpen = state.bookshelfSidebarOpen

        Row(modifier = Modifier.fillMaxSize()) {
            if (wideLayout && wideSidebarOpen) {
                BookshelfSidebar(
                    state = state,
                    allTags = allTags,
                    onSelectFilter = { f, id -> viewModel.selectFilter(f, id) },
                    onSelectTag = { viewModel.selectTag(it) },
                    onCreateFolder = { showCreateFolderDialog = true },
                    onDeleteFolder = { viewModel.deleteFolder(it) },
                    modifier = Modifier
                        .padding(start = 14.dp, top = 12.dp, bottom = 12.dp)
                        .width(246.dp)
                        .fillMaxHeight()
                )
            }

            // Right Main Content Area
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .padding(horizontal = if (isPhone) 14.dp else 20.dp, vertical = if (isPhone) 10.dp else 14.dp)
            ) {
                val searchCapsule: @Composable (Modifier) -> Unit = { mod ->
                    GlassPillSurface(
                        darkSurface = false,
                        shape = RoundedCornerShape(22.dp),
                        shadowElevation = 8.dp,
                        modifier = mod.height(42.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Rounded.Search,
                                contentDescription = null,
                                tint = BoundlessColors.InkSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                                if (state.searchQuery.isEmpty()) {
                                    Text(
                                        if (isPhone) "搜索笔记、正文或画板..." else "搜索标题、正文、便利贴或画板...",
                                        fontSize = 13.sp,
                                        color = BoundlessColors.InkSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                BasicTextField(
                                    value = state.searchQuery,
                                    onValueChange = { viewModel.updateSearchQuery(it) },
                                    singleLine = true,
                                    textStyle = MaterialTheme.typography.bodyMedium.copy(color = BoundlessColors.InkPrimary),
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }
                }

                val sortViewCapsule: @Composable () -> Unit = {
                    GlassPillSurface(
                        darkSurface = false,
                        shape = RoundedCornerShape(22.dp),
                        shadowElevation = 6.dp
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 3.dp)) {
                            Box {
                                IconButton(onClick = { showSortMenu = true }, modifier = Modifier.size(36.dp)) {
                                    Icon(Icons.AutoMirrored.Rounded.Sort, contentDescription = "排序", tint = BoundlessColors.InkPrimary, modifier = Modifier.size(19.dp))
                                }
                                DropdownMenu(expanded = showSortMenu, onDismissRequest = { showSortMenu = false }) {
                                    NoteSortMode.entries.forEach { m ->
                                        DropdownMenuItem(
                                            text = { Text(m.displayName, fontWeight = if (state.sortMode == m) FontWeight.Bold else FontWeight.Normal) },
                                            onClick = {
                                                viewModel.setSortMode(m)
                                                showSortMenu = false
                                            }
                                        )
                                    }
                                }
                            }
                            IconButton(onClick = { viewModel.toggleGridView() }, modifier = Modifier.size(36.dp)) {
                                Icon(
                                    imageVector = if (state.isGridView) Icons.AutoMirrored.Rounded.ViewList else Icons.Rounded.GridView,
                                    contentDescription = "切换视图",
                                    tint = BoundlessColors.InkPrimary,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                        }
                    }
                }

                val importCapsule: @Composable () -> Unit = {
                    Box {
                        GlassPillSurface(
                            darkSurface = false,
                            shape = RoundedCornerShape(22.dp),
                            shadowElevation = 6.dp,
                            modifier = Modifier.liquidBounceClickable { showImportMenu = true }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = if (wideLayout) 13.dp else 10.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Rounded.FileUpload, contentDescription = "导入", tint = BoundlessColors.InkPrimary, modifier = Modifier.size(17.dp))
                                if (wideLayout) {
                                    Spacer(Modifier.width(5.dp))
                                    Text("导入", fontSize = 13.sp, fontWeight = FontWeight.Medium, color = BoundlessColors.InkPrimary)
                                }
                            }
                        }
                        DropdownMenu(expanded = showImportMenu, onDismissRequest = { showImportMenu = false }) {
                            DropdownMenuItem(
                                leadingIcon = { Icon(Icons.Rounded.PictureAsPdf, contentDescription = null) },
                                text = { Text("导入 PDF 到无界笔记") },
                                onClick = { showImportMenu = false; onImportPdfAsNewNote() }
                            )
                            DropdownMenuItem(
                                leadingIcon = { Icon(Icons.Rounded.FileUpload, contentDescription = null) },
                                text = { Text("导入 .bnote 备份包") },
                                onClick = { showImportMenu = false; onImportBnote() }
                            )
                        }
                    }
                }

                if (isPhone) {
                    // Phone 2-row crisp header (zero crowding)
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            GlassPillSurface(
                                darkSurface = false,
                                shape = CircleShape,
                                shadowElevation = 6.dp,
                                modifier = Modifier.size(40.dp)
                            ) {
                                IconButton(onClick = { compactDrawerOpen = !compactDrawerOpen }, modifier = Modifier.fillMaxSize()) {
                                    Icon(Icons.Rounded.Menu, contentDescription = "打开侧边栏", tint = BoundlessColors.InkPrimary, modifier = Modifier.size(20.dp))
                                }
                            }
                            Text(
                                text = "界笔",
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Bold,
                                color = BoundlessColors.InkPrimary,
                                modifier = Modifier.weight(1f)
                            )
                            sortViewCapsule()
                            importCapsule()
                        }
                        searchCapsule(Modifier.fillMaxWidth())
                    }
                } else {
                    // Half-screen & Tablet wide single-row header
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(if (wideLayout) 10.dp else 8.dp)
                    ) {
                        GlassPillSurface(
                            darkSurface = false,
                            shape = CircleShape,
                            shadowElevation = 6.dp,
                            modifier = Modifier.size(42.dp)
                        ) {
                            IconButton(
                                onClick = {
                                    if (wideLayout) viewModel.setBookshelfSidebarOpen(!wideSidebarOpen)
                                    else compactDrawerOpen = !compactDrawerOpen
                                },
                                modifier = Modifier.fillMaxSize()
                            ) {
                                Icon(Icons.Rounded.Menu, contentDescription = "切换侧边栏", tint = BoundlessColors.InkPrimary, modifier = Modifier.size(20.dp))
                            }
                        }

                        searchCapsule(Modifier.weight(1f))
                        sortViewCapsule()
                        importCapsule()

                        GlassPillSurface(
                            darkSurface = false,
                            shape = RoundedCornerShape(22.dp),
                            shadowElevation = 8.dp,
                            modifier = Modifier.liquidBounceClickable { showNewPagedDialog = true }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = if (wideLayout) 14.dp else 11.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.Article, contentDescription = "新建笔记", tint = BoundlessColors.StarSeaBlue, modifier = Modifier.size(17.dp))
                                Spacer(Modifier.width(5.dp))
                                Text(if (wideLayout) "新建笔记" else "新建", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = BoundlessColors.InkPrimary)
                            }
                        }

                        Button(
                            onClick = { viewModel.createAndOpenNote(NoteMode.INFINITE) },
                            shape = RoundedCornerShape(22.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = BoundlessColors.StarSeaBlue),
                            contentPadding = PaddingValues(horizontal = if (wideLayout) 16.dp else 12.dp, vertical = 10.dp)
                        ) {
                            Icon(Icons.Rounded.AllInclusive, contentDescription = "新建无界笔记", modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(5.dp))
                            Text(if (wideLayout) "新建无界笔记" else "无界", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }

                Spacer(Modifier.height(14.dp))

                // Current Section Header + Active Tabs Resume Pill
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val sectionTitle = when (state.bookshelfFilter) {
                        BookshelfFilter.ALL -> "全部笔记"
                        BookshelfFilter.RECENT -> "最近打开"
                        BookshelfFilter.FAVORITES -> "收藏夹"
                        BookshelfFilter.TRASH -> "回收站"
                        BookshelfFilter.FOLDER -> state.library.folders.firstOrNull { it.id == state.selectedFolderId }?.name ?: "文件夹"
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(sectionTitle, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, color = BoundlessColors.InkPrimary)
                        Text("${notes.size} 份", fontSize = 13.sp, color = BoundlessColors.InkSecondary)
                        state.selectedTag?.let { tag ->
                            FilterChip(
                                selected = true,
                                onClick = { viewModel.selectTag(null) },
                                label = { Text("#$tag ×", fontSize = 11.sp) }
                            )
                        }
                    }

                    if (state.openTabs.isNotEmpty()) {
                        TextButton(onClick = { viewModel.openNoteById(state.openTabs[state.activeTabIndex.coerceAtLeast(0)].document.id) }) {
                            Text("回到正在编辑的 ${state.openTabs.size} 个标签页 →", color = BoundlessColors.StarSeaBlue, fontSize = 13.sp)
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))

                // Global Full-Text Spatial Search Results (click any hit to open & fly camera directly to card/frame!)
                if (state.searchQuery.isNotBlank() && state.globalSearchHits.isNotEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = BoundlessColors.CardWhite,
                        border = BorderStroke(1.dp, Color(0x1C2563EB)),
                        modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp)
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "全文内容定位（点击直达画布位置 · 共 ${state.globalSearchHits.size} 处）",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = BoundlessColors.StarSeaBlue
                            )
                            state.globalSearchHits.take(6).forEach { hit ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(Color(0xFFF4F6FA))
                                        .clickable { viewModel.openSearchHit(hit) }
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Surface(shape = RoundedCornerShape(6.dp), color = BoundlessColors.StarSeaBlue.copy(alpha = 0.14f)) {
                                        Text(
                                            hit.kind.label,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = BoundlessColors.StarSeaBlue,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                    Spacer(Modifier.width(8.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(hit.noteTitle, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = BoundlessColors.InkPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(hit.snippet, fontSize = 12.sp, color = BoundlessColors.InkSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                            }
                        }
                    }
                }

                // Notes Grid / List
                if (notes.isEmpty()) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Icon(Icons.Rounded.AllInclusive, contentDescription = null, tint = BoundlessColors.StarSeaBlue.copy(alpha = 0.4f), modifier = Modifier.size(56.dp))
                            Text(
                                text = if (state.bookshelfFilter == BookshelfFilter.TRASH) "回收站为空" else "这里还没有笔记",
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Medium,
                                color = BoundlessColors.InkSecondary
                            )
                            if (state.bookshelfFilter != BookshelfFilter.TRASH) {
                                Button(
                                    onClick = { viewModel.createAndOpenNote(NoteMode.INFINITE) },
                                    colors = ButtonDefaults.buttonColors(containerColor = BoundlessColors.StarSeaBlue)
                                ) {
                                    Text("创建第一份无界笔记")
                                }
                            }
                        }
                    }
                } else if (state.isGridView) {
                    LazyVerticalGrid(
                        columns = if (isPhone) GridCells.Fixed(2) else GridCells.Adaptive(minSize = 220.dp),
                        horizontalArrangement = Arrangement.spacedBy(if (isPhone) 12.dp else 16.dp),
                        verticalArrangement = Arrangement.spacedBy(if (isPhone) 12.dp else 16.dp),
                        contentPadding = PaddingValues(bottom = if (isPhone) 96.dp else 24.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(notes, key = { it.id }) { summary ->
                            NoteGridCard(
                                summary = summary,
                                thumbFile = viewModel.repository.noteThumbnailFile(summary.id),
                                inTrash = state.bookshelfFilter == BookshelfFilter.TRASH,
                                onOpen = { if (!summary.isTrashed) viewModel.openNoteById(summary.id) },
                                onToggleFavorite = { viewModel.toggleFavorite(summary.id) },
                                onRename = { renamingNote = summary },
                                onMoveFolder = { movingNote = summary },
                                onTrash = { viewModel.moveNoteToTrash(summary.id) },
                                onRestore = { viewModel.restoreNoteFromTrash(summary.id) },
                                onDeleteForever = { viewModel.deleteNotePermanently(summary.id) }
                            )
                        }
                    }
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(bottom = if (isPhone) 96.dp else 24.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(notes, key = { it.id }) { summary ->
                            NoteListRow(
                                summary = summary,
                                inTrash = state.bookshelfFilter == BookshelfFilter.TRASH,
                                onOpen = { if (!summary.isTrashed) viewModel.openNoteById(summary.id) },
                                onToggleFavorite = { viewModel.toggleFavorite(summary.id) },
                                onRename = { renamingNote = summary },
                                onTrash = { viewModel.moveNoteToTrash(summary.id) },
                                onRestore = { viewModel.restoreNoteFromTrash(summary.id) },
                                onDeleteForever = { viewModel.deleteNotePermanently(summary.id) }
                            )
                        }
                    }
                }
            }
        }

        // Phone bottom thumb-zone quick create capsule (one-handed ergonomics)
        if (isPhone && !compactDrawerOpen) {
            Row(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .navigationBarsPadding()
                    .padding(end = 14.dp, bottom = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                GlassPillSurface(
                    darkSurface = false,
                    shape = RoundedCornerShape(24.dp),
                    shadowElevation = 12.dp,
                    modifier = Modifier.liquidBounceClickable { showNewPagedDialog = true }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 15.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.Article, contentDescription = "新建笔记", tint = BoundlessColors.StarSeaBlue, modifier = Modifier.size(18.dp))
                        Text("新建笔记", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = BoundlessColors.InkPrimary)
                    }
                }
                Button(
                    onClick = { viewModel.createAndOpenNote(NoteMode.INFINITE) },
                    shape = RoundedCornerShape(24.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = BoundlessColors.StarSeaBlue),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp)
                ) {
                    Icon(Icons.Rounded.AllInclusive, contentDescription = "新建无界笔记", modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(5.dp))
                    Text("无界", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }

        // Compact / Split-screen overlay drawer for sidebar (starts closed; tap backdrop to dismiss)
        if (!wideLayout && compactDrawerOpen) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0x52000000))
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                        compactDrawerOpen = false
                    }
            ) {
                BookshelfSidebar(
                    state = state,
                    allTags = allTags,
                    onSelectFilter = { f, id ->
                        viewModel.selectFilter(f, id)
                        compactDrawerOpen = false
                    },
                    onSelectTag = {
                        viewModel.selectTag(it)
                        compactDrawerOpen = false
                    },
                    onCreateFolder = { showCreateFolderDialog = true },
                    onDeleteFolder = { viewModel.deleteFolder(it) },
                    modifier = Modifier
                        .padding(start = 10.dp, top = 10.dp, bottom = 10.dp)
                        .width(268.dp)
                        .fillMaxHeight()
                        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
                )
            }
        }
    }

    if (showCreateFolderDialog) {
        var name by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showCreateFolderDialog = false },
            title = { Text("新建文件夹", fontWeight = FontWeight.SemiBold) },
            text = {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    singleLine = true,
                    placeholder = { Text("例如：高等数学、产品草图") }
                )
            },
            dismissButton = { TextButton(onClick = { showCreateFolderDialog = false }) { Text("取消") } },
            confirmButton = {
                Button(onClick = {
                    viewModel.createFolder(name)
                    showCreateFolderDialog = false
                }) { Text("创建") }
            }
        )
    }

    if (showNewPagedDialog) {
        CreateNoteTemplateDialog(
            defaults = state.preferences,
            onCreate = { title, mode, paper, grid, preset, spacing, opacity, pageCount, showFooter, tags ->
                viewModel.saveNewNoteDefaults(
                    paper = paper,
                    grid = grid,
                    preset = preset,
                    gridSpacing = spacing,
                    gridOpacity = opacity,
                    pageCount = pageCount,
                    showFooter = showFooter
                )
                viewModel.createAndOpenNote(
                    mode = mode,
                    title = title,
                    paper = paper,
                    grid = grid,
                    pagePreset = preset,
                    gridSpacing = spacing,
                    gridOpacity = opacity,
                    initialPageCount = pageCount,
                    showPageFooter = showFooter,
                    tags = tags
                )
                showNewPagedDialog = false
            },
            onDismiss = { showNewPagedDialog = false }
        )
    }

    renamingNote?.let { target ->
        var title by remember(target.id) { mutableStateOf(target.title) }
        AlertDialog(
            onDismissRequest = { renamingNote = null },
            title = { Text("重命名笔记", fontWeight = FontWeight.SemiBold) },
            text = {
                OutlinedTextField(value = title, onValueChange = { title = it }, singleLine = true)
            },
            dismissButton = { TextButton(onClick = { renamingNote = null }) { Text("取消") } },
            confirmButton = {
                Button(onClick = {
                    viewModel.renameNote(target.id, title)
                    renamingNote = null
                }) { Text("保存") }
            }
        )
    }

    movingNote?.let { target ->
        AlertDialog(
            onDismissRequest = { movingNote = null },
            title = { Text("移动到文件夹", fontWeight = FontWeight.SemiBold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable {
                                viewModel.moveNoteToFolder(target.id, null)
                                movingNote = null
                            }
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.Folder, contentDescription = null, tint = BoundlessColors.InkSecondary)
                        Spacer(Modifier.width(10.dp))
                        Text("未分类（根目录）")
                    }
                    state.library.folders.forEach { folder ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    viewModel.moveNoteToFolder(target.id, folder.id)
                                    movingNote = null
                                }
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Rounded.Folder, contentDescription = null, tint = BoundlessColors.StarSeaBlue)
                            Spacer(Modifier.width(10.dp))
                            Text(folder.name)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { movingNote = null }) { Text("取消") } }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BookshelfSidebar(
    state: AppUiState,
    allTags: List<String>,
    onSelectFilter: (BookshelfFilter, String?) -> Unit,
    onSelectTag: (String) -> Unit,
    onCreateFolder: () -> Unit,
    onDeleteFolder: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val activeNotes = state.library.notes.filterNot { it.isTrashed }
    val trashCount = state.library.notes.count { it.isTrashed }
    val favCount = activeNotes.count { it.isFavorite }

    GlassPillSurface(
        darkSurface = false,
        shape = RoundedCornerShape(26.dp),
        shadowElevation = 14.dp,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            // App Identity Header
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(BoundlessColors.StarSeaBlue),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.AllInclusive, contentDescription = null, tint = Color.White, modifier = Modifier.size(22.dp))
                }
                Spacer(Modifier.width(10.dp))
                Column {
                    Text("界笔", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = BoundlessColors.InkPrimary)
                    Text("无界空间笔记", fontSize = 11.sp, color = BoundlessColors.InkSecondary)
                }
            }

            Spacer(Modifier.height(6.dp))

            SidebarNavItem(
                icon = Icons.Rounded.AllInclusive,
                label = "全部笔记",
                count = activeNotes.size,
                selected = state.bookshelfFilter == BookshelfFilter.ALL,
                onClick = { onSelectFilter(BookshelfFilter.ALL, null) }
            )
            SidebarNavItem(
                icon = Icons.Rounded.AccessTime,
                label = "最近打开",
                count = activeNotes.take(12).size,
                selected = state.bookshelfFilter == BookshelfFilter.RECENT,
                onClick = { onSelectFilter(BookshelfFilter.RECENT, null) }
            )
            SidebarNavItem(
                icon = Icons.Rounded.StarOutline,
                label = "收藏夹",
                count = favCount,
                selected = state.bookshelfFilter == BookshelfFilter.FAVORITES,
                onClick = { onSelectFilter(BookshelfFilter.FAVORITES, null) }
            )
            SidebarNavItem(
                icon = Icons.Rounded.DeleteOutline,
                label = "回收站",
                count = trashCount,
                selected = state.bookshelfFilter == BookshelfFilter.TRASH,
                onClick = { onSelectFilter(BookshelfFilter.TRASH, null) }
            )

            Spacer(Modifier.height(10.dp))
            HorizontalDivider(color = Color(0x16000000))
            Spacer(Modifier.height(8.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("文件夹", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = BoundlessColors.InkSecondary)
                IconButton(onClick = onCreateFolder, modifier = Modifier.size(28.dp)) {
                    Icon(Icons.Rounded.CreateNewFolder, contentDescription = "新建文件夹", tint = BoundlessColors.StarSeaBlue, modifier = Modifier.size(18.dp))
                }
            }

            state.library.folders.forEach { folder ->
                FolderRow(
                    folder = folder,
                    count = activeNotes.count { it.folderId == folder.id },
                    selected = state.bookshelfFilter == BookshelfFilter.FOLDER && state.selectedFolderId == folder.id,
                    onClick = { onSelectFilter(BookshelfFilter.FOLDER, folder.id) },
                    onDelete = { onDeleteFolder(folder.id) }
                )
            }

            if (allTags.isNotEmpty()) {
                Spacer(Modifier.height(12.dp))
                Text("标签筛选", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = BoundlessColors.InkSecondary, modifier = Modifier.padding(horizontal = 8.dp))
                Spacer(Modifier.height(6.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.padding(horizontal = 4.dp)
                ) {
                    allTags.forEach { tag ->
                        FilterChip(
                            selected = state.selectedTag == tag,
                            onClick = { onSelectTag(tag) },
                            label = { Text("#$tag", fontSize = 11.sp) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SidebarNavItem(
    icon: ImageVector,
    label: String,
    count: Int,
    selected: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) BoundlessColors.StarSeaBlue.copy(alpha = 0.13f) else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (selected) BoundlessColors.StarSeaBlue else BoundlessColors.InkSecondary,
            modifier = Modifier.size(19.dp)
        )
        Spacer(Modifier.width(10.dp))
        Text(
            text = label,
            fontSize = 14.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = if (selected) BoundlessColors.StarSeaBlue else BoundlessColors.InkPrimary,
            modifier = Modifier.weight(1f)
        )
        if (count > 0) {
            Text(text = "$count", fontSize = 12.sp, color = BoundlessColors.InkSecondary)
        }
    }
}

@Composable
private fun FolderRow(
    folder: FolderItem,
    count: Int,
    selected: Boolean,
    onClick: () -> Unit,
    onDelete: () -> Unit
) {
    var menuOpen by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) BoundlessColors.StarSeaBlue.copy(alpha = 0.13f) else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            Icons.Rounded.Folder,
            contentDescription = null,
            tint = if (selected) BoundlessColors.StarSeaBlue else Color(0xFF64748B),
            modifier = Modifier.size(18.dp)
        )
        Spacer(Modifier.width(10.dp))
        Text(
            text = folder.name,
            fontSize = 14.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = if (selected) BoundlessColors.StarSeaBlue else BoundlessColors.InkPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Text("$count", fontSize = 12.sp, color = BoundlessColors.InkSecondary)
        Box {
            IconButton(onClick = { menuOpen = true }, modifier = Modifier.size(26.dp)) {
                Icon(Icons.Rounded.MoreVert, contentDescription = null, tint = BoundlessColors.InkSecondary, modifier = Modifier.size(16.dp))
            }
            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                DropdownMenuItem(
                    text = { Text("删除文件夹", color = BoundlessColors.DangerRed) },
                    onClick = { menuOpen = false; onDelete() }
                )
            }
        }
    }
}

@Composable
private fun NoteGridCard(
    summary: NoteSummary,
    thumbFile: File,
    inTrash: Boolean,
    onOpen: () -> Unit,
    onToggleFavorite: () -> Unit,
    onRename: () -> Unit,
    onMoveFolder: () -> Unit,
    onTrash: () -> Unit,
    onRestore: () -> Unit,
    onDeleteForever: () -> Unit
) {
    var menuOpen by remember { mutableStateOf(false) }
    val thumbBitmap = remember(summary.id, summary.thumbnailVersion, summary.updatedAt) {
        if (thumbFile.exists()) runCatching { BitmapFactory.decodeFile(thumbFile.absolutePath)?.asImageBitmap() }.getOrNull()
        else null
    }

    GlassPillSurface(
        darkSurface = false,
        shape = RoundedCornerShape(22.dp),
        shadowElevation = 8.dp,
        tintBoost = 1.08f,
        modifier = Modifier
            .fillMaxWidth()
            .liquidBounceClickable(pressedScale = 0.97f, onClick = onOpen)
    ) {
        Column {
            // Thumbnail Preview Area
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1.52f)
                    .background(Color(summary.paperBackground.colorArgb))
            ) {
                if (thumbBitmap != null) {
                    Image(
                        bitmap = thumbBitmap,
                        contentDescription = summary.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }

                // Mode Badge (Top-Left)
                val isInfinite = summary.mode == NoteMode.INFINITE
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (isInfinite) BoundlessColors.StarSeaBlue.copy(alpha = 0.88f) else Color(0xCC334155),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(10.dp)
                ) {
                    Text(
                        text = summary.mode.displayName,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                    )
                }

                // Favorite Star (Top-Right)
                if (!inTrash) {
                    IconButton(
                        onClick = onToggleFavorite,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(4.dp)
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(Color(0xAAFFFFFF))
                    ) {
                        Icon(
                            imageVector = if (summary.isFavorite) Icons.Rounded.Star else Icons.Rounded.StarOutline,
                            contentDescription = "收藏",
                            tint = if (summary.isFavorite) Color(0xFFF59E0B) else BoundlessColors.InkSecondary,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                }
            }

            // Metadata Footer
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 14.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = summary.title,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = BoundlessColors.InkPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(3.dp))
                    val meta = buildString {
                        append(formatTimestamp(summary.updatedAt))
                        if (summary.frameCount > 0) append(" · ${summary.frameCount}画板")
                        if (summary.strokeCount > 0) append(" · ${summary.strokeCount}笔")
                    }
                    Text(meta, fontSize = 11.sp, color = BoundlessColors.InkSecondary, maxLines = 1)
                }

                Box {
                    IconButton(onClick = { menuOpen = true }, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Rounded.MoreVert, contentDescription = "更多操作", tint = BoundlessColors.InkSecondary, modifier = Modifier.size(18.dp))
                    }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        if (inTrash) {
                            DropdownMenuItem(
                                leadingIcon = { Icon(Icons.Rounded.RestoreFromTrash, contentDescription = null) },
                                text = { Text("恢复笔记") },
                                onClick = { menuOpen = false; onRestore() }
                            )
                            DropdownMenuItem(
                                leadingIcon = { Icon(Icons.Rounded.Delete, contentDescription = null, tint = BoundlessColors.DangerRed) },
                                text = { Text("彻底删除", color = BoundlessColors.DangerRed) },
                                onClick = { menuOpen = false; onDeleteForever() }
                            )
                        } else {
                            DropdownMenuItem(text = { Text("重命名") }, onClick = { menuOpen = false; onRename() })
                            DropdownMenuItem(text = { Text("移动到文件夹") }, onClick = { menuOpen = false; onMoveFolder() })
                            DropdownMenuItem(
                                text = { Text("移入回收站", color = BoundlessColors.DangerRed) },
                                onClick = { menuOpen = false; onTrash() }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NoteListRow(
    summary: NoteSummary,
    inTrash: Boolean,
    onOpen: () -> Unit,
    onToggleFavorite: () -> Unit,
    onRename: () -> Unit,
    onTrash: () -> Unit,
    onRestore: () -> Unit,
    onDeleteForever: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = BoundlessColors.CardWhite,
        border = BorderStroke(1.dp, Color(0x14000000)),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpen)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(summary.paperBackground.colorArgb))
                    .border(1.dp, Color(0x22000000), RoundedCornerShape(10.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (summary.mode == NoteMode.INFINITE) Icons.Rounded.AllInclusive else Icons.AutoMirrored.Rounded.Article,
                    contentDescription = null,
                    tint = if (summary.paperBackground.isDark) Color.White else BoundlessColors.StarSeaBlue,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(summary.title, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, color = BoundlessColors.InkPrimary)
                Text(
                    "${summary.mode.displayName} · ${formatTimestamp(summary.updatedAt)} · ${summary.strokeCount} 笔",
                    fontSize = 12.sp,
                    color = BoundlessColors.InkSecondary
                )
            }
            if (inTrash) {
                TextButton(onClick = onRestore) { Text("恢复") }
                TextButton(onClick = onDeleteForever) { Text("彻底删除", color = BoundlessColors.DangerRed) }
            } else {
                IconButton(onClick = onToggleFavorite) {
                    Icon(
                        if (summary.isFavorite) Icons.Rounded.Star else Icons.Rounded.StarOutline,
                        contentDescription = null,
                        tint = if (summary.isFavorite) Color(0xFFF59E0B) else BoundlessColors.InkSecondary
                    )
                }
                TextButton(onClick = onRename) { Text("重命名") }
                IconButton(onClick = onTrash) {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "移入回收站", tint = BoundlessColors.DangerRed)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CreateNoteTemplateDialog(
    defaults: AppPreferences,
    onCreate: (
        title: String,
        mode: NoteMode,
        paper: PaperBackground,
        grid: GridPattern,
        preset: PagePreset,
        gridSpacing: Float,
        gridOpacity: Float,
        initialPageCount: Int,
        showPageFooter: Boolean,
        tags: List<String>
    ) -> Unit,
    onDismiss: () -> Unit
) {
    var title by remember { mutableStateOf("") }
    var mode by remember { mutableStateOf(NoteMode.PAGED) }
    var paper by remember { mutableStateOf(defaults.newNotePaper) }
    var grid by remember { mutableStateOf(defaults.newNoteGrid) }
    var preset by remember { mutableStateOf(defaults.newNotePreset) }
    var gridSpacing by remember { mutableFloatStateOf(defaults.newNoteGridSpacing) }
    var gridOpacity by remember { mutableFloatStateOf(defaults.newNoteGridOpacity) }
    var initialPageCount by remember { mutableIntStateOf(defaults.newNotePageCount) }
    var showPageFooter by remember { mutableStateOf(defaults.newNoteShowFooter) }
    var selectedTags by remember { mutableStateOf(setOf<String>()) }
    val presetTags = remember { listOf("课堂", "工作", "复习", "灵感", "草稿") }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = true
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onDismiss),
            contentAlignment = Alignment.Center
        ) {
            GlassPillSurface(
                darkSurface = false,
                shape = RoundedCornerShape(28.dp),
                shadowElevation = 22.dp,
                tintBoost = 1.14f,
                modifier = Modifier
                    .padding(horizontal = 16.dp, vertical = 18.dp)
                    .widthIn(max = 900.dp)
                    .fillMaxWidth()
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
            ) {
            BoxWithConstraints(modifier = Modifier.padding(22.dp)) {
                val wideTwoCol = maxWidth >= 660.dp

                val leftPane: @Composable () -> Unit = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = title,
                                onValueChange = { title = it },
                                singleLine = true,
                                placeholder = { Text("输入笔记标题（可选）") },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(16.dp)
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                NoteMode.entries.forEach { m ->
                                    FilterChip(
                                        selected = mode == m,
                                        onClick = { mode = m },
                                        label = { Text(if (m == NoteMode.INFINITE) "无界笔记" else "笔记", fontSize = 12.sp) }
                                    )
                                }
                            }
                        }

                        Text("纸张模板（12 款，随行高与深浅实时预览）", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = BoundlessColors.InkSecondary)
                        PaperTemplateGalleryGrid(
                            selectedPattern = grid,
                            paper = paper,
                            onSelect = { grid = it },
                            columns = if (wideTwoCol) 4 else 3,
                            gridSpacing = gridSpacing,
                            gridOpacity = gridOpacity
                        )
                    }
                }

                val rightPane: @Composable () -> Unit = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("纸张底色", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = BoundlessColors.InkSecondary)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            PaperBackground.entries.forEach { bg ->
                                val isSel = paper == bg
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier.liquidBounceClickable { paper = bg }
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(34.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(Color(bg.colorArgb))
                                            .border(
                                                width = if (isSel) 2.5.dp else 1.dp,
                                                color = if (isSel) BoundlessColors.StarSeaBlue else Color(0x33000000),
                                                shape = RoundedCornerShape(10.dp)
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (isSel) {
                                            Icon(
                                                Icons.Rounded.Check,
                                                contentDescription = null,
                                                tint = if (bg.isDark) Color.White else BoundlessColors.StarSeaBlue,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
                                    Text(bg.displayName, fontSize = 10.sp, color = BoundlessColors.InkSecondary)
                                }
                            }
                        }

                        HorizontalDivider(color = Color(0x16000000))

                        // Line Height / Grid Spacing
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("行高 / 网格间距", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = BoundlessColors.InkSecondary)
                                Text("${gridSpacing.roundToInt()} px", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = BoundlessColors.StarSeaBlue)
                            }
                            Slider(value = gridSpacing, onValueChange = { gridSpacing = it }, valueRange = 18f..72f)
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                listOf(24f to "紧凑", 36f to "标准", 48f to "宽松", 60f to "大行距").forEach { (spVal, label) ->
                                    FilterChip(
                                        selected = kotlin.math.abs(gridSpacing - spVal) < 2.5f,
                                        onClick = { gridSpacing = spVal },
                                        label = { Text(label, fontSize = 10.sp) }
                                    )
                                }
                            }
                        }

                        // Line Opacity
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("底纹线条深浅", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = BoundlessColors.InkSecondary)
                                Text("${(gridOpacity * 100).roundToInt()}%", fontSize = 12.sp, fontWeight = FontWeight.Medium, color = BoundlessColors.InkPrimary)
                            }
                            Slider(value = gridOpacity, onValueChange = { gridOpacity = it }, valueRange = 0.35f..1.45f)
                        }

                        if (mode == NoteMode.PAGED) {
                            HorizontalDivider(color = Color(0x16000000))
                            Text("页面比例与初始页数", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = BoundlessColors.InkSecondary)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                PagePreset.entries.forEach { p ->
                                    FilterChip(selected = preset == p, onClick = { preset = p }, label = { Text(p.displayName, fontSize = 11.sp) })
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("页数", fontSize = 11.sp, color = BoundlessColors.InkSecondary)
                                listOf(1, 2, 4, 8).forEach { cnt ->
                                    FilterChip(
                                        selected = initialPageCount == cnt,
                                        onClick = { initialPageCount = cnt },
                                        label = { Text("${cnt}页", fontSize = 11.sp) }
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("显示左下角页码水印", fontSize = 12.sp, color = BoundlessColors.InkPrimary)
                                Switch(checked = showPageFooter, onCheckedChange = { showPageFooter = it })
                            }
                        }

                        // Quick Tags
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("标签", fontSize = 11.sp, color = BoundlessColors.InkSecondary)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                presetTags.forEach { tag ->
                                    val chosen = tag in selectedTags
                                    FilterChip(
                                        selected = chosen,
                                        onClick = {
                                            selectedTags = if (chosen) selectedTags - tag else selectedTags + tag
                                        },
                                        label = { Text("#$tag", fontSize = 10.sp) }
                                    )
                                }
                            }
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("新建笔记", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = BoundlessColors.InkPrimary)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            TextButton(onClick = onDismiss) { Text("取消") }
                            Button(
                                onClick = {
                                    onCreate(
                                        title,
                                        mode,
                                        paper,
                                        grid,
                                        preset,
                                        gridSpacing,
                                        gridOpacity,
                                        initialPageCount,
                                        showPageFooter,
                                        selectedTags.toList()
                                    )
                                },
                                shape = RoundedCornerShape(16.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = BoundlessColors.StarSeaBlue)
                            ) {
                                Text("创建并打开")
                            }
                        }
                    }

                    if (wideTwoCol) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 540.dp),
                            horizontalArrangement = Arrangement.spacedBy(20.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Box(modifier = Modifier.weight(1.45f).verticalScroll(rememberScrollState())) { leftPane() }
                            Box(modifier = Modifier.weight(1f).verticalScroll(rememberScrollState())) { rightPane() }
                        }
                    } else {
                        Column(
                            modifier = Modifier
                                .heightIn(max = 520.dp)
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            leftPane()
                            rightPane()
                        }
                    }
                }
            }
        }
        }
    }
}

private fun formatTimestamp(ms: Long): String {
    val sdf = SimpleDateFormat("MM-dd HH:mm", Locale.getDefault())
    return sdf.format(Date(ms))
}
