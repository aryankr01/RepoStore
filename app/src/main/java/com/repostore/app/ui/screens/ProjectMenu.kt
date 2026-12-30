package com.repostore.app.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.repostore.app.ui.theme.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ProjectMenu(id:String,onEvent:(Action)->Unit,dismiss:()->Unit) {
    val context=LocalContext.current
    val url="https://github.com/$id"
    val owner=id.substringBefore('/')
    ModalBottomSheet(onDismissRequest=dismiss,containerColor=MaterialTheme.colorScheme.surface) {
        Column(Modifier.fillMaxWidth().padding(horizontal=Edge).padding(bottom=Large),
            verticalArrangement=Arrangement.spacedBy(Small)) {
            Text(displayName(id),style=MaterialTheme.typography.headlineLarge)
            Text(id,color=MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(Small))
            PressableButton({ dismiss(); onEvent(Action.Text("@$owner")) },Modifier.fillMaxWidth()) {
                Text("Browse @$owner")
            }
            OutlinedButton({
                context.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText(id,url))
                if(android.os.Build.VERSION.SDK_INT<33)
                    android.widget.Toast.makeText(context,"Link copied",android.widget.Toast.LENGTH_SHORT).show()
                dismiss()
            },Modifier.fillMaxWidth().heightIn(min=48.dp)) { Text("Copy GitHub link") }
            TextButton({
                dismiss()
                context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply {
                    type="text/plain"
                    putExtra(Intent.EXTRA_TEXT,url)
                },null))
            },Modifier.fillMaxWidth()) { Text("Share repository") }
        }
    }
}
