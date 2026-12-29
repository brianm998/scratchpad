package scratchpad.desktop.ui.edit

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.runtime.LaunchedEffect
import scratchpad.shared.nav.FocusedField
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import scratchpad.desktop.AppState
import scratchpad.desktop.ui.CompleteButton
import scratchpad.desktop.ui.CopyButton
import scratchpad.desktop.ui.ShareButton
import scratchpad.shared.keys.FieldKind
import scratchpad.shared.keys.KeyEffect

@Composable
fun EditItemScreen(app: AppState, itemId: Long, modifier: Modifier = Modifier) {
    val state = remember(itemId) { app.openEditState(itemId) }
    if (state == null) {
        LaunchedEffectBack(app)
        return
    }
    DisposableEffect(state) { onDispose { app.closeEditState(state) } }
    DisposableEffect(state) {
        app.editSource = state
        onDispose { if (app.editSource === state) app.editSource = null }
    }
    val titleFocus = remember { FocusRequester() }
    val bodyFocus = remember { FocusRequester() }
    LaunchedEffect(state) {
        val e = app.currentEntry()?.takeIf { it.itemId == itemId }
        val field = e?.focusedField
        if (e == null || field == null) {
            titleFocus.requestFocus()
            return@LaunchedEffect
        }
        val f = if (field == FocusedField.TITLE) EditField.TITLE else EditField.BODY
        state.restoreSelection(f, e.cursorStart, e.cursorEnd)
        (if (f == EditField.TITLE) titleFocus else bodyFocus).requestFocus()
    }

    val mode by app.editingMode.collectAsState()
    val handler = remember(mode, app) { app.keyHandlerFactory(mode) }
    val isNew = remember(itemId) { app.isNewItem(itemId) }
    val onFocusEffect: (KeyEffect) -> Unit = { fx ->
        when (fx) {
            KeyEffect.FocusTitle -> titleFocus.requestFocus()
            KeyEffect.FocusBody -> bodyFocus.requestFocus()
            is KeyEffect.WriteClipboard, is KeyEffect.RememberSearch -> {}
        }
    }

    val projects by app.projects.collectAsState()
    val statuses by app.statuses.collectAsState()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var newProject by remember { mutableStateOf(false) }
    var newStatus by remember { mutableStateOf(false) }

    LaunchedEffect(itemId) {
        // collect (not collectLatest): consuming changes the flow and must not cancel a message being shown
        app.attachmentAdding.failures.collect {
            val mine = app.attachmentAdding.consume(itemId)
            if (mine.isNotEmpty()) {
                snackbar.showSnackbar(
                    scratchpad.desktop.AttachmentAdding.message(mine), duration = SnackbarDuration.Long,
                )
            }
        }
    }

    val mac = scratchpad.desktop.platform.LocalMac.current
    Box(
        modifier.fillMaxSize().fileDropTarget { app.addAttachments(itemId, it) }
            .onPreviewKeyEvent { e ->
                if (scratchpad.desktop.platform.isCopyShortcut(e, mac)) {
                    state.flush(); app.copyItem(itemId); true
                } else false
            },
    ) {
        Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ProjectPicker(projects.map { it.project }, state.projectId, state::selectProject) { newProject = true }
                StatusPicker(statuses, state.statusId, state::selectStatus) { newStatus = true }
                PriorityPicker(state.priority, state::selectPriority)
                CopyButton(onCopy = { state.flush(); app.copyItem(itemId) }, tag = "edit-copy")
                ShareButton(
                    onEmail = { state.flush(); app.emailItem(itemId) },
                    onSaveMarkdown = { state.flush(); app.saveItemAsMarkdown(itemId) },
                    tag = "edit-share",
                    onNativeShare = if (app.nativeShare != null) { a -> state.flush(); app.shareItemNatively(itemId, a) } else null,
                )
                CompleteButton(
                    onComplete = {
                        val previous = state.complete()
                        scope.launch {
                            val r = snackbar.showSnackbar("Completed", "Undo", duration = SnackbarDuration.Short)
                            if (r == SnackbarResult.ActionPerformed) state.undoComplete(previous)
                        }
                    },
                    tag = "edit-complete",
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                ModalTextField(
                    value = state.title,
                    onValueChange = state::onTitleChange,
                    field = FieldKind.TITLE,
                    isNewItem = isNew,
                    searchHistory = app.searchHistory,
                    handler = handler,
                    clipboard = app.clipboardPort,
                    onFocusEffect = onFocusEffect,
                    singleLine = true,
                    placeholder = { androidx.compose.material3.Text("Title") },
                    containerModifier = Modifier.weight(1f),
                    modifier = Modifier.focusRequester(titleFocus).testTag("edit-title")
                        .onFocusChanged { if (it.isFocused) state.focusedField = EditField.TITLE },
                )
                AttachmentStrip(app, itemId)
            }
            ModalTextField(
                value = state.body,
                onValueChange = state::onBodyChange,
                field = FieldKind.BODY,
                isNewItem = isNew,
                searchHistory = app.searchHistory,
                handler = handler,
                clipboard = app.clipboardPort,
                onFocusEffect = onFocusEffect,
                placeholder = { androidx.compose.material3.Text("Body") },
                fillHeight = true,
                containerModifier = Modifier.fillMaxWidth().weight(1f),
                modifier = Modifier.focusRequester(bodyFocus).testTag("edit-body")
                    .onFocusChanged { if (it.isFocused) state.focusedField = EditField.BODY },
            )
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter))
    }
    if (newProject) {
        NewNameDialog("New project", state::createProjectAndAssign, { newProject = false }, "new-name")
    }
    if (newStatus) {
        NewNameDialog("New status", state::createStatusAndAssign, { newStatus = false }, "new-name")
    }
}

@Composable
private fun LaunchedEffectBack(app: AppState) {
    androidx.compose.runtime.LaunchedEffect(Unit) { app.closeItem() }
}
