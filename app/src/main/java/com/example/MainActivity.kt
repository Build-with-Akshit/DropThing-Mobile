package com.example

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.lifecycleScope
import com.example.data.transfer.FileTransferHelper
import com.example.data.transfer.SelectedFile
import com.example.di.DropThingAppContainer
import com.example.ui.DropThingApp
import com.example.ui.viewmodel.PendingSharePayload
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private var incomingShareState by mutableStateOf<PendingSharePayload?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val container = DropThingAppContainer.getInstance(applicationContext)
        handleShareIntent(intent)

        setContent {
            DropThingApp(
                container = container,
                incomingShare = incomingShareState,
                onIncomingShareConsumed = { incomingShareState = null }
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleShareIntent(intent)
    }

    private fun handleShareIntent(intent: Intent?) {
        if (intent == null) return
        val action = intent.action ?: return
        if (action != Intent.ACTION_SEND && action != Intent.ACTION_SEND_MULTIPLE) return

        val sharedText = intent.getStringExtra(Intent.EXTRA_TEXT).orEmpty()
        val sharedSubject = intent.getStringExtra(Intent.EXTRA_SUBJECT).orEmpty()
        val uris = extractSharedUris(intent)

        if (sharedText.isBlank() && uris.isEmpty()) return

        lifecycleScope.launch {
            val stagedFiles = mutableListOf<SelectedFile>()
            for (uri in uris.take(20)) {
                val staged = FileTransferHelper.stageSharedUri(applicationContext, uri)
                    ?: FileTransferHelper.resolveSelectedFile(applicationContext, uri)
                stagedFiles.add(staged)
            }
            val payload = PendingSharePayload(
                text = sharedText,
                subject = sharedSubject,
                files = stagedFiles
            )
            if (!payload.isEmpty) {
                incomingShareState = payload
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun extractSharedUris(intent: Intent): List<Uri> {
        return when (intent.action) {
            Intent.ACTION_SEND -> {
                val single = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
                } else {
                    intent.getParcelableExtra(Intent.EXTRA_STREAM)
                }
                listOfNotNull(single)
            }

            Intent.ACTION_SEND_MULTIPLE -> {
                val multiple = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM, Uri::class.java)
                } else {
                    intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM)
                }
                multiple.orEmpty()
            }

            else -> emptyList()
        }
    }
}
