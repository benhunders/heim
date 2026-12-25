package com.navadeep.kanso.tv.launcher.data

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import com.navadeep.kanso.tv.ui.theme.KansoTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Large-button grid of Thai channels. Center plays the channel; Back returns to the dock. */
class ThaiChannelPickerActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val repo = ThaiChannelRepository.create(this)
        setContent {
            KansoTheme {
                var channels by remember { mutableStateOf(repo.load()) }
                LaunchedEffect(Unit) {
                    val fresh = withContext(Dispatchers.IO) { repo.refreshIfStale() }
                    if (fresh != null) channels = fresh
                }
                ChannelGrid(channels = channels, onPick = ::play)
            }
        }
    }

    private fun play(channel: ThaiChannel) {
        startActivity(
            Intent(this, StreamPlayerActivity::class.java)
                .putStringArrayListExtra(StreamPlayerActivity.EXTRA_STREAM_URLS, ArrayList(channel.streams))
                .putExtra(StreamPlayerActivity.EXTRA_STREAM_URL, channel.streams.first())
                .putExtra(StreamPlayerActivity.EXTRA_TITLE, ThaiChannelOrder.displayName(channel.name)),
        )
    }
}

private const val COLUMNS = 4

@Composable
private fun ChannelGrid(channels: List<ThaiChannel>, onPick: (ThaiChannel) -> Unit) {
    val first = remember { FocusRequester() }
    LaunchedEffect(channels.isNotEmpty()) {
        if (channels.isNotEmpty()) runCatching { first.requestFocus() }
    }
    Column(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .padding(horizontal = 64.dp, vertical = 40.dp),
    ) {
        Text("Thai TV", color = Color.White, fontSize = 36.sp, fontWeight = FontWeight.Bold)
        Text(
            "Pick a channel. Back returns home.",
            color = Color(0xFFCCCCCC),
            fontSize = 18.sp,
            modifier = Modifier.padding(top = 4.dp, bottom = 24.dp),
        )
        if (channels.isEmpty()) {
            Text("No channels available", color = Color.White, fontSize = 24.sp)
            return@Column
        }
        LazyVerticalGrid(
            columns = GridCells.Fixed(COLUMNS),
            horizontalArrangement = Arrangement.spacedBy(24.dp),
            verticalArrangement = Arrangement.spacedBy(24.dp),
            contentPadding = PaddingValues(8.dp),
        ) {
            itemsIndexed(channels, key = { _, c -> c.id }) { index, channel ->
                ChannelButton(
                    label = ThaiChannelOrder.displayName(channel.name),
                    onClick = { onPick(channel) },
                    modifier = if (index == 0) Modifier.focusRequester(first) else Modifier,
                )
            }
        }
    }
}

@Composable
private fun ChannelButton(label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(16.dp)
    Surface(
        onClick = onClick,
        modifier = modifier.aspectRatio(16f / 9f),
        shape = ClickableSurfaceDefaults.shape(shape),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = Color(0xFF1A1A1A),
            contentColor = Color.White,
            focusedContainerColor = Color.White,
            focusedContentColor = Color(0xFF0B0C10),
        ),
        border = ClickableSurfaceDefaults.border(
            focusedBorder = Border(BorderStroke(4.dp, Color.White), shape = shape),
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.06f),
    ) {
        Box(Modifier.fillMaxSize().padding(12.dp), contentAlignment = Alignment.Center) {
            Text(label, fontSize = 26.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, maxLines = 2)
        }
    }
}
