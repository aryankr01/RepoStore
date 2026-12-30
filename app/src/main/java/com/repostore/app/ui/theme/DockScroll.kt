package com.repostore.app.ui.theme

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

val HeaderFadeExtension = 12.dp
// Include the dock's bottom margin and fade 12 dp above its raised circle.
val BottomFadeHeight = DockHeight + Small + HeaderFadeExtension

@Composable
fun dockClearance() = BottomFadeHeight + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
