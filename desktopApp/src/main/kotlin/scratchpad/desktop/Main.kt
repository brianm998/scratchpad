package scratchpad.desktop

import androidx.compose.runtime.remember
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import scratchpad.shared.AppInfo
import scratchpad.shared.data.DataDirectory
import scratchpad.shared.data.DatabaseFactory
import scratchpad.desktop.platform.AwtClipboardService
import scratchpad.shared.nav.NavStateRepository
import scratchpad.shared.repo.ItemRepository
import scratchpad.shared.repo.ProjectRepository
import scratchpad.shared.repo.StatusRepository

fun main() = application {
    val state = remember {
        val db = DatabaseFactory.open(DataDirectory().ensureCreated())
        AppState(
            ProjectRepository(db), StatusRepository(db), ItemRepository(db), AwtClipboardService(),
            CoroutineScope(SupervisorJob() + Dispatchers.Default), navRepo = NavStateRepository(db),
        )
    }
    Window(onCloseRequest = { state.flushEdits(); exitApplication() }, title = AppInfo.name) {
        App(state)
    }
}
