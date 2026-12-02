package com.eldermedia.editor.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Audiotrack
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eldermedia.editor.BuildConfig
import com.eldermedia.editor.ui.theme.BackgroundWarm
import com.eldermedia.editor.ui.theme.BluePrimary
import com.eldermedia.editor.ui.theme.GreenAction
import com.eldermedia.editor.ui.theme.OrangeWarm
import com.eldermedia.editor.ui.theme.PurpleRich
import com.eldermedia.editor.ui.theme.TealDeep
import com.eldermedia.editor.ui.theme.TextSecondary

@Composable
fun HomeScreen(
    onAudioTrim: () -> Unit,
    onAudioMerge: () -> Unit,
    onVideoTrim: () -> Unit,
    onVideoMerge: () -> Unit,
    onVideoToAudio: () -> Unit,
    onCheckUpdate: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BackgroundWarm)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = 20.dp)
    ) {
        Text(
            text = "简剪助手",
            style = MaterialTheme.typography.headlineLarge
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = "大字极简版 · 无广告 · 选一个功能开始",
            style = MaterialTheme.typography.bodyLarge,
            color = TextSecondary
        )
        Spacer(modifier = Modifier.height(18.dp))

        FeatureCard(
            title = "音频裁剪",
            subtitle = "截取歌曲或录音中的一段",
            icon = Icons.Rounded.ContentCut,
            accentColor = BluePrimary,
            onClick = onAudioTrim
        )
        Spacer(modifier = Modifier.height(14.dp))

        FeatureCard(
            title = "音频合并",
            subtitle = "把多段录音或歌曲连在一起",
            icon = Icons.Rounded.LibraryMusic,
            accentColor = TealDeep,
            onClick = onAudioMerge
        )
        Spacer(modifier = Modifier.height(14.dp))

        FeatureCard(
            title = "视频裁剪",
            subtitle = "剪掉视频多余的开头和结尾",
            icon = Icons.Rounded.Movie,
            accentColor = OrangeWarm,
            onClick = onVideoTrim
        )
        Spacer(modifier = Modifier.height(14.dp))

        FeatureCard(
            title = "视频合并",
            subtitle = "把多个小视频拼成一个完整视频",
            icon = Icons.Rounded.VideoLibrary,
            accentColor = PurpleRich,
            onClick = onVideoMerge
        )
        Spacer(modifier = Modifier.height(14.dp))

        FeatureCard(
            title = "视频转音频",
            subtitle = "从视频里单独提取出 MP3 声音",
            icon = Icons.Rounded.Audiotrack,
            accentColor = GreenAction,
            onClick = onVideoToAudio
        )

        Spacer(modifier = Modifier.height(22.dp))

        OutlinedButton(
            onClick = onCheckUpdate,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(58.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.SystemUpdate,
                contentDescription = null,
                modifier = Modifier.size(26.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = "检查软件更新（当前 v${BuildConfig.VERSION_NAME}）",
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold
            )
        }

        Spacer(modifier = Modifier.height(16.dp))
    }
}

@Composable
private fun FeatureCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    accentColor: Color,
    onClick: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = Color.White),
        shape = RoundedCornerShape(20.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Start
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(62.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(accentColor.copy(alpha = 0.14f))
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(34.dp)
                )
            }
            Spacer(modifier = Modifier.width(16.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    fontSize = 23.sp,
                    fontWeight = FontWeight.Bold,
                    color = accentColor
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyLarge,
                    color = TextSecondary
                )
            }
        }
    }
}
