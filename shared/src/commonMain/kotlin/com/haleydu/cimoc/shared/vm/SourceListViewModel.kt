package com.haleydu.cimoc.shared.vm

import com.haleydu.cimoc.shared.model.ImportPreview
import com.haleydu.cimoc.shared.model.LoadResult
import com.haleydu.cimoc.shared.model.SliderSample
import com.haleydu.cimoc.shared.model.SourceItem
import com.haleydu.cimoc.shared.model.SourceLoginStep
import com.haleydu.cimoc.shared.repo.SourceRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class SourceListViewModel(
    private val sources: SourceRepository
) {
    data class UiState(
        val items: List<SourceItem> = emptyList(),
        val loading: Boolean = false,
        val importing: Boolean = false,
        val message: String? = null,
        val preview: ImportPreview? = null,
        val staged: String? = null,
        val login: LoginUi? = null
    )

    data class LoginUi(
        val busy: Boolean = false,
        val captchaId: String = "",
        val background: String = "",
        val piece: String = "",
        val message: String? = null
    )

    private val job = SupervisorJob()
    private val scope = CoroutineScope(job + Dispatchers.Main.immediate)
    private val _ui = MutableStateFlow(UiState())
    val ui: StateFlow<UiState> = _ui

    fun load() {
        sources.warm()
        _ui.update { it.copy(loading = true) }
        scope.launch {
            val list = runCatching { sources.listAll() }.getOrDefault(emptyList())
            _ui.update { it.copy(items = list, loading = false) }
        }
    }

    fun toggle(item: SourceItem) {
        scope.launch {
            runCatching { sources.setEnabled(item.type, !item.enable) }
            load()
        }
    }

    fun stage(input: String) {
        val text = input.trim()
        if (text.isEmpty()) {
            _ui.update { it.copy(message = "请输入脚本或地址") }
            return
        }
        _ui.update { it.copy(importing = true, message = null, preview = null, staged = null) }
        scope.launch {
            val result = runCatching { sources.previewImport(text) }
            if (result.isSuccess) {
                _ui.update { it.copy(importing = false, preview = result.getOrThrow(), staged = text) }
            } else {
                _ui.update { it.copy(importing = false, message = "这不像图源脚本，没有保存") }
            }
        }
    }

    fun confirmImport() {
        val text = _ui.value.staged ?: return
        _ui.update { it.copy(importing = true, preview = null) }
        scope.launch {
            val result = runCatching { sources.import(text) }
            if (result.isSuccess) {
                _ui.update { it.copy(importing = false, message = "已引入", staged = null) }
                load()
            } else {
                _ui.update { it.copy(importing = false, message = "引入失败", staged = null) }
            }
        }
    }

    fun dismissPreview() {
        _ui.update { it.copy(preview = null, staged = null) }
    }

    fun remove(item: SourceItem) {
        if (!item.custom) return
        scope.launch {
            val result = runCatching { sources.removeCustom(item.type) }
            if (result.isSuccess) {
                _ui.update { it.copy(message = "已删除") }
                load()
            } else {
                _ui.update { it.copy(message = "删除失败") }
            }
        }
    }

    fun beginLogin(type: Int) {
        _ui.update { it.copy(login = LoginUi(busy = true)) }
        scope.launch {
            when (val result = runCatching { sources.loadLoginPuzzle(type) }.getOrElse {
                LoadResult.Err(it.message ?: "拼图加载失败")
            }) {
                is LoadResult.Ok -> _ui.update {
                    val puzzle = result.value
                    it.copy(
                        login = LoginUi(
                            captchaId = puzzle.captchaId,
                            background = puzzle.background,
                            piece = puzzle.piece
                        )
                    )
                }
                is LoadResult.Err -> _ui.update {
                    it.copy(login = LoginUi(message = result.message))
                }
            }
        }
    }

    fun submitLogin(
        type: Int,
        email: String,
        password: String,
        slideX: Int,
        trajectory: List<SliderSample>
    ) {
        val current = _ui.value.login ?: return
        if (current.captchaId.isEmpty() || current.busy) return
        _ui.update { it.copy(login = current.copy(busy = true, message = null)) }
        scope.launch {
            val step = runCatching {
                sources.submitLogin(type, email, password, current.captchaId, slideX, trajectory)
            }.getOrElse { SourceLoginStep.Rejected(it.message ?: "登录失败", true) }
            when (step) {
                SourceLoginStep.SignedIn -> _ui.update {
                    it.copy(login = null, message = "已登录")
                }
                is SourceLoginStep.Rejected -> {
                    val loaded = if (step.refreshPuzzle) {
                        runCatching { sources.loadLoginPuzzle(type) }.getOrNull()
                    } else {
                        null
                    }
                    val puzzle = if (loaded is LoadResult.Ok) loaded.value else null
                    _ui.update {
                        it.copy(
                            login = LoginUi(
                                captchaId = puzzle?.captchaId ?: if (step.refreshPuzzle) "" else current.captchaId,
                                background = puzzle?.background ?: if (step.refreshPuzzle) "" else current.background,
                                piece = puzzle?.piece ?: if (step.refreshPuzzle) "" else current.piece,
                                message = step.message
                            )
                        )
                    }
                }
            }
        }
    }

    fun dismissLogin() {
        _ui.update { it.copy(login = null) }
    }

    fun clear() {
        scope.cancel()
    }
}
