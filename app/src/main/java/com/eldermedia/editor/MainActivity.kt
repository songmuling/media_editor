package com.eldermedia.editor

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.eldermedia.editor.ui.screens.HomeScreen
import com.eldermedia.editor.ui.screens.MergeScreen
import com.eldermedia.editor.ui.screens.TrimScreen
import com.eldermedia.editor.ui.screens.VideoToAudioScreen
import com.eldermedia.editor.ui.theme.ElderMediaTheme
import com.eldermedia.editor.ui.theme.GreenAction
import com.eldermedia.editor.update.AppUpdater
import com.eldermedia.editor.update.ReleaseInfo
import com.eldermedia.editor.update.UpdateCheckResult
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { _ -> }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requestMediaPermissionsIfNeeded()

        setContent {
            ElderMediaTheme {
                AppRoot()
            }
        }
    }

    private fun requestMediaPermissionsIfNeeded() {
        val permissions = mutableListOf<String>()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            permissions.add(Manifest.permission.READ_MEDIA_VIDEO)
            permissions.add(Manifest.permission.READ_MEDIA_AUDIO)
        } else {
            permissions.add(Manifest.permission.READ_EXTERNAL_STORAGE)
            if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.P) {
                permissions.add(Manifest.permission.WRITE_EXTERNAL_STORAGE)
            }
        }
        permissionLauncher.launch(permissions.toTypedArray())
    }
}

@Composable
private fun AppRoot() {
    val navController = rememberNavController()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var availableRelease by remember { mutableStateOf<ReleaseInfo?>(null) }
    var statusDialogMessage by remember { mutableStateOf<String?>(null) }
    var isDownloadingUpdate by remember { mutableStateOf(false) }
    var downloadProgress by remember { mutableIntStateOf(0) }

    // Silent auto-check on startup
    LaunchedEffect(Unit) {
        if (BuildConfig.GITHUB_REPO.isNotBlank()) {
            when (val result = AppUpdater.checkForUpdate()) {
                is UpdateCheckResult.UpdateAvailable -> {
                    availableRelease = result.info
                }
                else -> Unit
            }
        }
    }

    NavHost(navController = navController, startDestination = "home") {
        composable("home") {
            HomeScreen(
                onAudioTrim = { navController.navigate("audio_trim") },
                onAudioMerge = { navController.navigate("audio_merge") },
                onVideoTrim = { navController.navigate("video_trim") },
                onVideoMerge = { navController.navigate("video_merge") },
                onVideoToAudio = { navController.navigate("video_to_audio") },
                onCheckUpdate = {
                    scope.launch {
                        statusDialogMessage = "正在检查更新，请稍候..."
                        when (val result = AppUpdater.checkForUpdate()) {
                            is UpdateCheckResult.UpdateAvailable -> {
                                statusDialogMessage = null
                                availableRelease = result.info
                            }
                            is UpdateCheckResult.UpToDate -> {
                                statusDialogMessage = "当前已经是最新版本（v${BuildConfig.VERSION_NAME}），无需更新。"
                            }
                            is UpdateCheckResult.Error -> {
                                statusDialogMessage = result.message
                            }
                        }
                    }
                }
            )
        }
        composable("audio_trim") {
            TrimScreen(isVideo = false, onBack = { navController.popBackStack() })
        }
        composable("audio_merge") {
            MergeScreen(isVideo = false, onBack = { navController.popBackStack() })
        }
        composable("video_trim") {
            TrimScreen(isVideo = true, onBack = { navController.popBackStack() })
        }
        composable("video_merge") {
            MergeScreen(isVideo = true, onBack = { navController.popBackStack() })
        }
        composable("video_to_audio") {
            VideoToAudioScreen(onBack = { navController.popBackStack() })
        }
    }

    availableRelease?.let { release ->
        AlertDialog(
            onDismissRequest = {
                if (!isDownloadingUpdate) availableRelease = null
            },
            title = {
                Text(
                    text = "发现新版本 v${release.latestVersion}",
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column {
                    Text(
                        text = release.releaseNotes,
                        style = MaterialTheme.typography.bodyLarge
                    )
                    if (isDownloadingUpdate) {
                        Spacer(modifier = Modifier.height(14.dp))
                        Text(
                            text = "正在下载安装包：$downloadProgress%",
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        LinearProgressIndicator(
                            progress = { (downloadProgress / 100f).coerceIn(0f, 1f) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(10.dp)
                                .clip(RoundedCornerShape(5.dp))
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = !isDownloadingUpdate,
                    colors = ButtonDefaults.buttonColors(containerColor = GreenAction),
                    onClick = {
                        isDownloadingUpdate = true
                        downloadProgress = 0
                        scope.launch {
                            AppUpdater.downloadAndInstall(
                                context = context,
                                info = release,
                                onProgress = { downloadProgress = it },
                                onError = { err ->
                                    isDownloadingUpdate = false
                                    availableRelease = null
                                    statusDialogMessage = err
                                }
                            )
                            isDownloadingUpdate = false
                            availableRelease = null
                        }
                    },
                    modifier = Modifier.height(50.dp)
                ) {
                    Text(
                        text = if (isDownloadingUpdate) "下载中..." else "立即更新",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            dismissButton = {
                if (!isDownloadingUpdate) {
                    OutlinedButton(
                        onClick = { availableRelease = null },
                        modifier = Modifier.height(50.dp)
                    ) {
                        Text("以后再说", fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        )
    }

    statusDialogMessage?.let { msg ->
        AlertDialog(
            onDismissRequest = { statusDialogMessage = null },
            title = {
                Text("提示", fontSize = 22.sp, fontWeight = FontWeight.Bold)
            },
            text = {
                Text(msg, style = MaterialTheme.typography.bodyLarge)
            },
            confirmButton = {
                Button(
                    onClick = { statusDialogMessage = null },
                    modifier = Modifier.height(48.dp)
                ) {
                    Text("确定", fontSize = 18.sp, fontWeight = FontWeight.Bold)
                }
            }
        )
    }
}
