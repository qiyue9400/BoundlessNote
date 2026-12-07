package com.boundlessnote.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import com.boundlessnote.app.data.RecentPhotosLoader
import com.boundlessnote.app.ui.bookshelf.BookshelfScreen
import com.boundlessnote.app.ui.editor.EditorScreen
import com.boundlessnote.app.ui.theme.BoundlessNoteTheme
import com.boundlessnote.app.viewmodel.AppViewModel
import java.io.File

class MainActivity : ComponentActivity() {

    private var appViewModelRef: AppViewModel? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            val vm: AppViewModel = viewModel()
            appViewModelRef = vm
            val state by vm.uiState.collectAsState()
            val snackbarHostState = remember { SnackbarHostState() }

            var pendingInsertX by remember { mutableStateOf(240f) }
            var pendingInsertY by remember { mutableStateOf(240f) }

            val pickImageLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.OpenDocument()
            ) { uri ->
                if (uri != null) {
                    vm.importImageToActiveNote(uri, pendingInsertX, pendingInsertY)
                }
            }

            val pickPdfIntoNoteLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.OpenDocument()
            ) { uri ->
                if (uri != null) {
                    vm.importPdfIntoActiveNote(uri, pendingInsertX, pendingInsertY)
                }
            }

            val pickPdfAsNewNoteLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.OpenDocument()
            ) { uri ->
                if (uri != null) {
                    vm.createNoteFromPdf(uri)
                }
            }

            val pickBnoteLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.OpenDocument()
            ) { uri ->
                if (uri != null) {
                    vm.importBnoteFile(uri)
                }
            }

            val audioPermissionLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.RequestPermission()
            ) { granted ->
                if (granted) {
                    vm.toggleAudioRecording()
                } else {
                    vm.postMessage("未授予麦克风权限，无法开始语音同步录制")
                }
            }

            val photoPermissionLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.RequestMultiplePermissions()
            ) {
                vm.refreshRecentPhotos(limit = 8)
                if (!RecentPhotosLoader.hasImageReadPermission(this@MainActivity)) {
                    vm.postMessage("未授予相册权限，仍可使用系统选图插入图片")
                }
            }

            LaunchedEffect(state.statusMessage) {
                val msg = state.statusMessage ?: return@LaunchedEffect
                snackbarHostState.showSnackbar(msg)
                vm.consumeStatusMessage()
            }

            val isDarkEditor = state.inEditor && (state.activeDocument?.paperBackground?.isDark == true)

            BoundlessNoteTheme(darkTheme = isDarkEditor) {
                Box(modifier = Modifier.fillMaxSize()) {
                    if (state.inEditor && state.activeTab != null) {
                        EditorScreen(
                            viewModel = vm,
                            state = state,
                            onPickImage = { wx, wy ->
                                pendingInsertX = wx
                                pendingInsertY = wy
                                pickImageLauncher.launch(arrayOf("image/*"))
                            },
                            onPickPdf = { wx, wy ->
                                pendingInsertX = wx
                                pendingInsertY = wy
                                pickPdfIntoNoteLauncher.launch(arrayOf("application/pdf"))
                            },
                            onRequestAudioRecord = {
                                if (vm.audioSyncManager.isRecording ||
                                    ContextCompat.checkSelfPermission(this@MainActivity, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                                ) {
                                    vm.toggleAudioRecording()
                                } else {
                                    audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                }
                            },
                            onRequestPhotoPermission = {
                                photoPermissionLauncher.launch(RecentPhotosLoader.requiredPermissions())
                            },
                            onShareExportedFile = { file, mime ->
                                shareFileViaSystemSheet(file, mime)
                            }
                        )
                    } else {
                        BookshelfScreen(
                            viewModel = vm,
                            state = state,
                            onImportPdfAsNewNote = {
                                pickPdfAsNewNoteLauncher.launch(arrayOf("application/pdf"))
                            },
                            onImportBnote = {
                                pickBnoteLauncher.launch(arrayOf("*/*"))
                            }
                        )
                    }

                    if (state.isBusy) {
                        CircularProgressIndicator(
                            modifier = Modifier.align(Alignment.Center)
                        )
                    }

                    SnackbarHost(
                        hostState = snackbarHostState,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 28.dp)
                    )
                }
            }
        }
    }

    override fun onPause() {
        super.onPause()
        appViewModelRef?.flushActiveDocumentSave(regenerateThumbnail = true)
    }

    private fun shareFileViaSystemSheet(file: File, mimeType: String) {
        val uri = FileProvider.getUriForFile(this, "${packageName}.fileprovider", file)
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        startActivity(Intent.createChooser(shareIntent, "导出或分享笔记"))
    }
}
