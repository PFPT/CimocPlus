package com.haleydu.cimoc.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.haleydu.cimoc.app.LocalCimocRepos
import com.haleydu.cimoc.app.LocalCimocSession
import com.haleydu.cimoc.app.image.ComicCover
import com.haleydu.cimoc.app.nav.Screen
import com.haleydu.cimoc.app.theme.LocalAppIcons
import com.haleydu.cimoc.shared.model.SliderSample
import com.haleydu.cimoc.shared.vm.SourceListViewModel
import kotlin.math.roundToInt

@Composable
fun SourceScreen(onOpen: (Screen) -> Unit) {
    val vm = LocalCimocSession.current.sources
    val repos = LocalCimocRepos.current
    val state by vm.ui.collectAsState()
    var homes by remember { mutableStateOf<Map<Int, String>>(emptyMap()) }
    var showImport by remember { mutableStateOf(false) }
    var draft by remember { mutableStateOf("") }
    LaunchedEffect(Unit) { if (state.items.isEmpty()) vm.load() }
    LaunchedEffect(state.items) {
        val map = HashMap<Int, String>()
        for (source in state.items) {
            val url = repos.sources.homepage(source.type)
            if (url.isNotEmpty()) map[source.type] = url
        }
        homes = map
    }

    if (showImport) {
        AlertDialog(
            onDismissRequest = { if (!state.importing) showImport = false },
            title = { Text("引入图源") },
            text = {
                OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("脚本内容或 http(s) 地址") },
                    minLines = 4
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        vm.stage(draft)
                        draft = ""
                        showImport = false
                    },
                    enabled = !state.importing
                ) { Text("下一步") }
            },
            dismissButton = {
                TextButton(onClick = { showImport = false }, enabled = !state.importing) { Text("取消") }
            }
        )
    }
    val preview = state.preview
    if (preview != null) {
        AlertDialog(
            onDismissRequest = { if (!state.importing) vm.dismissPreview() },
            title = { Text("确认引入") },
            text = { Text("${preview.title}\n${preview.host}") },
            confirmButton = {
                TextButton(onClick = { vm.confirmImport() }, enabled = !state.importing) { Text("保存") }
            },
            dismissButton = {
                TextButton(onClick = { vm.dismissPreview() }, enabled = !state.importing) { Text("取消") }
            }
        )
    }
    state.login?.let { login ->
        BaiNiaoLoginDialog(
            login = login,
            onDismiss = { vm.dismissLogin() },
            onRefresh = { vm.beginLogin(BAI_NIAO_SHE) },
            onSubmit = { email, password, slideX, trajectory ->
                vm.submitLogin(BAI_NIAO_SHE, email, password, slideX, trajectory)
            }
        )
    }
    Column(Modifier.fillMaxSize()) {
        val icons = LocalAppIcons.current
        PageHeader("图源", actions = {
            TextButton(onClick = { showImport = true }) { Text("添加") }
        })
        state.message?.let {
            Text(
                it,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 13.sp
            )
        }
        if (state.loading && state.items.isEmpty()) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            return@Column
        }
        if (state.items.isEmpty()) {
            Box(Modifier.weight(1f).fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                Text(
                    "还没有图源。添加脚本后再搜索。保存的普通网站会标成仅浏览，不能搜索。",
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            return@Column
        }
        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
        items(state.items, key = { it.type }) { source ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.surface)
                    .clickable {
                        val home = homes[source.type]
                        if (source.web && !home.isNullOrEmpty()) {
                            onOpen(Screen.WebBrowser(home))
                        } else {
                            onOpen(Screen.Explore(source.type))
                        }
                    }
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(text = source.title, fontSize = 16.sp)
                    if (source.web) {
                        Text("仅浏览，不能搜索", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
                    } else if (source.invalid) {
                        Text("失效", color = MaterialTheme.colorScheme.error, fontSize = 12.sp)
                    }
                }
                if (source.type == BAI_NIAO_SHE) {
                    TextButton(onClick = { vm.beginLogin(source.type) }) { Text("登录") }
                }
                homes[source.type]?.let { home ->
                    IconButton(onClick = { onOpen(Screen.WebBrowser(home)) }) {
                        Icon(icons.browser, contentDescription = "打开首页")
                    }
                }
                if (source.custom) {
                    IconButton(onClick = { vm.remove(source) }) {
                        Icon(icons.delete, contentDescription = "删除")
                    }
                }
                Switch(checked = source.enable, onCheckedChange = { vm.toggle(source) })
            }
        }
    }
    }
}

private const val BAI_NIAO_SHE = 234
private const val PUZZLE_WIDTH = 280f
private const val SLIDE_MAX = 235f

@Composable
private fun BaiNiaoLoginDialog(
    login: SourceListViewModel.LoginUi,
    onDismiss: () -> Unit,
    onRefresh: () -> Unit,
    onSubmit: (String, String, Int, List<SliderSample>) -> Unit
) {
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    Dialog(onDismissRequest = { if (!login.busy) onDismiss() }) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp)
        ) {
            Column(
                Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("登录白鸟社", fontSize = 18.sp)
                OutlinedTextField(
                    value = email,
                    onValueChange = { email = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    placeholder = { Text("邮箱") },
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = KeyboardType.Email)
                )
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    placeholder = { Text("密码") },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = KeyboardType.Password)
                )
                if (login.background.isNotEmpty() && login.piece.isNotEmpty()) {
                    PuzzleSlider(
                        key = login.captchaId,
                        background = login.background,
                        piece = login.piece,
                        enabled = !login.busy,
                        onSubmit = { slideX, trajectory -> onSubmit(email, password, slideX, trajectory) }
                    )
                } else if (login.busy) {
                    Box(Modifier.fillMaxWidth().height(120.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
                login.message?.let {
                    Text(it, color = MaterialTheme.colorScheme.error, fontSize = 13.sp)
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onRefresh, enabled = !login.busy) { Text("换一张") }
                    TextButton(onClick = onDismiss, enabled = !login.busy) { Text("关闭") }
                }
            }
        }
    }
}

@Composable
private fun PuzzleSlider(
    key: String,
    background: String,
    piece: String,
    enabled: Boolean,
    onSubmit: (Int, List<SliderSample>) -> Unit
) {
    var width by remember(key) { mutableFloatStateOf(1f) }
    var knob by remember(key) { mutableFloatStateOf(0f) }
    var started by remember(key) { mutableLongStateOf(0L) }
    val samples = remember(key) { ArrayList<SliderSample>() }
    val maxKnob = (width - 48f).coerceAtLeast(1f)
    val slide = (knob / maxKnob * SLIDE_MAX).coerceIn(0f, SLIDE_MAX)
    val pieceX = slide * width / PUZZLE_WIDTH
    Box(
        Modifier
            .fillMaxWidth()
            .height(150.dp)
            .clip(RoundedCornerShape(12.dp))
            .onSizeChanged { width = it.width.toFloat().coerceAtLeast(1f) }
    ) {
        ComicCover(background, Modifier.fillMaxSize(), contentScale = ContentScale.FillWidth)
        ComicCover(
            piece,
            Modifier.fillMaxSize().offset { IntOffset(pieceX.roundToInt(), 0) },
            contentScale = ContentScale.FillWidth
        )
    }
    Box(
        Modifier
            .fillMaxWidth()
            .height(44.dp)
            .clip(RoundedCornerShape(22.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Box(
            Modifier
                .padding(4.dp)
                .size(36.dp)
                .offset { IntOffset(knob.roundToInt(), 0) }
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primary)
                .pointerInput(key, enabled, maxKnob) {
                    if (!enabled) return@pointerInput
                    detectDragGestures(
                        onDragStart = {
                            started = System.currentTimeMillis()
                            samples.clear()
                            samples.add(SliderSample(0, 0, 0))
                        },
                        onDragEnd = {
                            val value = (knob / maxKnob * SLIDE_MAX).roundToInt().coerceIn(0, SLIDE_MAX.toInt())
                            if (value < 2) {
                                knob = 0f
                            } else {
                                onSubmit(value, samples.toList())
                            }
                        },
                        onDragCancel = { knob = 0f }
                    ) { change, amount ->
                        change.consume()
                        knob = (knob + amount.x).coerceIn(0f, maxKnob)
                        val value = (knob / maxKnob * SLIDE_MAX).roundToInt()
                        samples.add(SliderSample(value, 0, System.currentTimeMillis() - started))
                    }
                }
        )
    }
    Text("拖动滑块，把拼图对齐", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
}
