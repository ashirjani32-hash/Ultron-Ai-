package com.example.ui.screens

import android.annotation.SuppressLint
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.theme.DeepObsidian
import com.example.ui.theme.HoloBorder
import com.example.ui.theme.HoloPanelDark
import com.example.ui.theme.LocalHologramPalette
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.VoidBlack
import com.example.ui.viewmodel.UltronViewModel

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun WebConsoleScreen(
    viewModel: UltronViewModel,
    modifier: Modifier = Modifier
) {
    val palette = LocalHologramPalette.current
    val webPageResult by viewModel.webPageResult.collectAsStateWithLifecycle()
    var queryOrUrl by remember { mutableStateOf("https://en.m.wikipedia.org/wiki/Artificial_intelligence") }
    var loadedBrowserUrl by remember { mutableStateOf("https://en.m.wikipedia.org/wiki/Artificial_intelligence") }
    var selectedTab by remember { mutableIntStateOf(0) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(VoidBlack, DeepObsidian, VoidBlack)))
            .padding(16.dp)
    ) {
        Text(
            text = "WEB SEARCH & READER",
            style = MaterialTheme.typography.headlineMedium,
            color = palette.glow
        )
        Text(
            text = "Open any URL, search the web, extract readable content, and have Ultron summarize & speak it.",
            style = MaterialTheme.typography.bodyMedium,
            color = TextSecondary
        )
        Spacer(Modifier.height(10.dp))

        OutlinedTextField(
            value = queryOrUrl,
            onValueChange = { queryOrUrl = it },
            label = { Text("Website URL or Search Topic") },
            singleLine = true,
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = palette.secondary,
                unfocusedBorderColor = HoloBorder
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("web_url_input")
        )
        Spacer(Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = {
                    val trimmed = queryOrUrl.trim()
                    if (trimmed.isNotBlank()) {
                        loadedBrowserUrl = if (trimmed.startsWith("http")) trimmed
                        else if (trimmed.contains(".") && !trimmed.contains(" ")) "https://$trimmed"
                        else "https://duckduckgo.com/?q=${java.net.URLEncoder.encode(trimmed, "UTF-8")}"
                        viewModel.searchOrReadWebsite(trimmed)
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = palette.primary, contentColor = VoidBlack),
                modifier = Modifier
                    .weight(1f)
                    .testTag("web_read_button")
            ) {
                Icon(Icons.Default.RecordVoiceOver, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("AI Read & Summarize")
            }

            OutlinedButton(
                onClick = {
                    val target = if (queryOrUrl.contains(".")) queryOrUrl else "https://duckduckgo.com/?q=${queryOrUrl}"
                    loadedBrowserUrl = if (target.startsWith("http")) target else "https://$target"
                    selectedTab = 1
                },
                border = BorderStroke(1.dp, palette.secondary)
            ) {
                Icon(Icons.Default.Search, contentDescription = "Browse", tint = palette.secondary)
                Spacer(Modifier.width(4.dp))
                Text("Browse", color = palette.secondary)
            }

            OutlinedButton(
                onClick = { viewModel.deviceController.openExternalUrl(loadedBrowserUrl) },
                border = BorderStroke(1.dp, HoloBorder)
            ) {
                Icon(Icons.Default.OpenInBrowser, contentDescription = "Open external browser")
            }
        }

        Spacer(Modifier.height(10.dp))

        TabRow(
            selectedTabIndex = selectedTab,
            containerColor = HoloPanelDark,
            contentColor = palette.primary
        ) {
            Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text("Extracted Reader") })
            Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = { Text("Live WebView") })
        }

        Spacer(Modifier.height(10.dp))

        if (selectedTab == 0) {
            Card(
                colors = CardDefaults.cardColors(containerColor = HoloPanelDark),
                border = BorderStroke(1.dp, HoloBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                Column(
                    modifier = Modifier
                        .padding(14.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    val page = webPageResult
                    if (page == null) {
                        Text(
                            text = "Tap 'AI Read & Summarize' above (or say 'Ultron read website wikipedia.org') to extract & read any webpage aloud.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary
                        )
                    } else {
                        Text(
                            text = page.title,
                            style = MaterialTheme.typography.titleMedium,
                            color = palette.glow
                        )
                        Text(
                            text = page.url,
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.secondary
                        )
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = if (page.success) page.cleanText else "Error: ${page.error}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        } else {
            AndroidView(
                factory = { ctx ->
                    WebView(ctx).apply {
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        webViewClient = WebViewClient()
                        loadUrl(loadedBrowserUrl)
                    }
                },
                update = { webView ->
                    if (webView.url != loadedBrowserUrl) {
                        webView.loadUrl(loadedBrowserUrl)
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            )
        }
    }
}
