package com.google.android.apps.markers.compose

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.KeyEvent
import android.widget.FrameLayout
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.google.android.apps.markers.DrawingStorageManager
import com.google.android.apps.markers.Slate
import com.google.android.apps.markers.StudioThemeMode
import com.google.android.apps.markers.ZoomTouchView
import com.google.android.apps.markers.compose.theme.MarkersTheme
import kotlinx.coroutines.flow.collectLatest

class MarkersBoard : ComponentActivity() {
    private val studioViewModel: MarkersStudioViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        WindowCompat.setDecorFitsSystemWindows(window, false)
        val insetsController = WindowCompat.getInsetsController(window, window.decorView)
        insetsController.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE

        handleIncomingIntent(intent)

        setContent {
            val state by studioViewModel.uiState.collectAsState()
            val context = LocalContext.current
            val systemDark = isSystemInDarkTheme()
            val isDarkTheme = when (state.themeMode) {
                StudioThemeMode.SYSTEM -> systemDark
                StudioThemeMode.LIGHT -> false
                StudioThemeMode.DARK -> true
            }

            LaunchedEffect(isDarkTheme, state.paperStyle) {
                val lightPaper = !state.paperStyle.isDark
                insetsController.isAppearanceLightStatusBars = lightPaper
                insetsController.isAppearanceLightNavigationBars = lightPaper
            }

            LaunchedEffect(Unit) {
                studioViewModel.events.collectLatest { event ->
                    when (event) {
                        is StudioEvent.ToastMessage -> {
                            Toast.makeText(context, event.text, Toast.LENGTH_SHORT).show()
                        }
                        is StudioEvent.LaunchShare -> {
                            startActivity(event.intent)
                        }
                    }
                }
            }

            val photoPickerLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.PickVisualMedia()
            ) { uri: Uri? ->
                uri?.let { studioViewModel.importImageFromUri(it, asNewLayer = true) }
            }

            val exportDocumentLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.CreateDocument("image/png")
            ) { uri: Uri? ->
                uri?.let { studioViewModel.exportToUri(it) }
            }

            BackHandler(enabled = state.activeSheet != null || !state.hudVisible) {
                if (state.activeSheet != null) {
                    studioViewModel.closeSheet()
                } else if (!state.hudVisible) {
                    studioViewModel.toggleHud()
                }
            }

            MarkersTheme(darkTheme = isDarkTheme) {
                MarkersStudioScreen(
                    state = state,
                    viewModel = studioViewModel,
                    onPickPhoto = {
                        photoPickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    onExportPng = {
                        exportDocumentLauncher.launch(DrawingStorageManager.createTimestampFilename())
                    }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIncomingIntent(intent)
    }

    @Suppress("DEPRECATION")
    private fun handleIncomingIntent(intent: Intent?) {
        val action = intent?.action ?: return
        val uri: Uri? = when (action) {
            Intent.ACTION_EDIT -> intent.data
            Intent.ACTION_SEND -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
                } else {
                    intent.getParcelableExtra(Intent.EXTRA_STREAM)
                }
            }
            else -> null
        }
        if (uri != null) {
            studioViewModel.importImageFromUri(uri, asNewLayer = true)
        }
    }

    override fun onPause() {
        super.onPause()
        studioViewModel.saveWipState()
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (event != null && event.isCtrlPressed) {
            if (keyCode == KeyEvent.KEYCODE_Z) {
                if (event.isShiftPressed) studioViewModel.redo() else studioViewModel.undo()
                return true
            } else if (keyCode == KeyEvent.KEYCODE_Y) {
                studioViewModel.redo()
                return true
            }
        }
        return super.onKeyDown(keyCode, event)
    }
}

@Composable
fun MarkersStudioScreen(
    state: StudioUiState,
    viewModel: MarkersStudioViewModel,
    onPickPhoto: () -> Unit,
    onExportPng: () -> Unit
) {
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isWideLayout = maxWidth >= 600.dp

        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { context ->
                FrameLayout(context).apply {
                    val slate = Slate(context)
                    val zoomView = ZoomTouchView(context).apply {
                        setSlate(slate)
                    }
                    addView(
                        slate,
                        FrameLayout.LayoutParams(
                            FrameLayout.LayoutParams.MATCH_PARENT,
                            FrameLayout.LayoutParams.MATCH_PARENT
                        )
                    )
                    addView(
                        zoomView,
                        FrameLayout.LayoutParams(
                            FrameLayout.LayoutParams.MATCH_PARENT,
                            FrameLayout.LayoutParams.MATCH_PARENT
                        )
                    )
                    viewModel.attachSlate(slate)
                }
            }
        )

        StudioHudOverlay(
            state = state,
            isWideLayout = isWideLayout,
            viewModel = viewModel,
            onPickPhoto = onPickPhoto,
            onExportPng = onExportPng
        )
    }
}
