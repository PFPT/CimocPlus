package com.haleydu.cimoc.app.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import com.haleydu.cimoc.app.theme.LocalAppIcons
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.haleydu.cimoc.app.LocalCimocActions
import com.haleydu.cimoc.app.nav.Screen
import kotlinx.coroutines.launch

private data class WebChapterSnap(
    val title: String,
    val pageUrl: String,
    val imageUrls: List<String>,
    val nextUrl: String?
)

@Composable
fun WebReaderScreen(args: Screen.WebReader, onBack: () -> Unit) {
    val session = rememberWebExtractSession()
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    val history = remember { ArrayDeque<WebChapterSnap>() }
    var title by remember { mutableStateOf(args.title) }
    var pageUrl by remember { mutableStateOf(args.pageUrl) }
    var pages by remember { mutableStateOf(args.imageUrls) }
    var nextUrl by remember { mutableStateOf(args.nextUrl) }
    var loading by remember { mutableStateOf(false) }
    var hint by remember { mutableStateOf<String?>(null) }
    var request by remember { mutableIntStateOf(0) }
    fun showPrevious(): Boolean {
        val previous = history.removeLastOrNull() ?: return false
        request += 1
        loading = false
        hint = null
        title = previous.title
        pageUrl = previous.pageUrl
        pages = previous.imageUrls
        nextUrl = previous.nextUrl
        scope.launch { listState.scrollToItem(0) }
        return true
    }
    val headers = remember(pageUrl) {
        mapOf(
            "Referer" to pageUrl,
            "User-Agent" to BrowserUserAgent
        )
    }
    val prefetchFrom = listState.firstVisibleItemIndex.coerceAtLeast(0)
    PrefetchReaderImages(pages.drop(prefetchFrom).take(4), headers)
    val actions = LocalCimocActions.current
    LaunchedEffect(Unit) {
        actions.bindBack {
            if (!showPrevious()) onBack()
            true
        }
    }
    var overlay by remember { mutableStateOf(false) }
    DisposableEffect(Unit) {
        actions.setImmersive(true)
        actions.setKeepScreenOn(true)
        onDispose {
            actions.setImmersive(false)
            actions.setKeepScreenOn(false)
        }
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        LazyColumn(state = listState, modifier = Modifier.fillMaxSize()) {
            itemsIndexed(pages, key = { index, url -> "$index$url" }) { _, url ->
                ReaderPageCanvas(
                    url = url,
                    headers = headers,
                    fillWidth = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { overlay = !overlay }
                )
            }
            item(key = "next") {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    when {
                        loading -> CircularProgressIndicator(color = Color.White)
                        nextUrl != null -> Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(16.dp))
                                .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.94f))
                                .clickable {
                                    val target = nextUrl ?: return@clickable
                                    val ticket = request + 1
                                    request = ticket
                                    scope.launch {
                                        loading = true
                                        hint = null
                                        val extracted = runCatching { session.extract(target) }.getOrNull()
                                        if (request != ticket) return@launch
                                        loading = false
                                        if (extracted == null || extracted.imageUrls.isEmpty()) {
                                            hint = "下一章没有找到漫画图片"
                                        } else {
                                            history.addLast(WebChapterSnap(title, pageUrl, pages, nextUrl))
                                            title = extracted.title.ifEmpty { title }
                                            pageUrl = extracted.pageUrl.ifEmpty { target }
                                            pages = extracted.imageUrls
                                            nextUrl = extracted.nextUrl
                                            overlay = false
                                            listState.scrollToItem(0)
                                        }
                                    }
                                }
                                .padding(horizontal = 18.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("下一章", color = MaterialTheme.colorScheme.onSurface)
                            Icon(
                                LocalAppIcons.current.right,
                                contentDescription = "下一章",
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        else -> Text("已是最后一章", color = Color.White.copy(alpha = 0.7f))
                    }
                    hint?.let {
                        Text(
                            it,
                            modifier = Modifier.padding(top = 12.dp),
                            color = Color.White,
                            fontSize = 13.sp
                        )
                    }
                }
            }
        }
        AnimatedVisibility(
            visible = overlay,
            enter = slideInVertically { -it } + fadeIn(),
            exit = slideOutVertically { -it } + fadeOut(),
            modifier = Modifier.align(Alignment.TopCenter).fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.94f))
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .padding(end = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = { if (!showPrevious()) onBack() }) {
                    Icon(LocalAppIcons.current.back, contentDescription = "返回", tint = MaterialTheme.colorScheme.onSurface)
                }
                Text(
                    title,
                    modifier = Modifier.weight(1f),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    fontSize = 16.sp
                )
                val canPrev = history.isNotEmpty() && !loading
                Text(
                    "上一话",
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            if (canPrev) MaterialTheme.colorScheme.primaryContainer else Color.Transparent
                        )
                        .clickable(enabled = canPrev) { showPrevious() }
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    color = if (canPrev) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
                    },
                    fontSize = 13.sp
                )
            }
        }
    }
}
