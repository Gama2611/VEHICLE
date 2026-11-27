@file:OptIn(ExperimentalMaterial3Api::class)

package com.fleetguard.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fleetguard.app.ai.AiProvider
import com.fleetguard.app.ai.ChatMsg
import com.fleetguard.app.ui.ChoiceChips
import com.fleetguard.app.ui.FgCard
import com.fleetguard.app.ui.FgField
import com.fleetguard.app.ui.GhostButton
import com.fleetguard.app.ui.Screen
import com.fleetguard.app.ui.theme.CardBg
import com.fleetguard.app.ui.theme.StatusCritical
import com.fleetguard.app.ui.theme.StatusWarn
import com.fleetguard.app.ui.theme.TextSecondary
import com.fleetguard.app.vm.AiViewModel
import com.fleetguard.app.vm.AppViewModel

@Composable
fun AiScreen(ai: AiViewModel, appVm: AppViewModel, initialAssetId: Long?, onOpenSettings: () -> Unit) {
    val provider by ai.provider.collectAsStateWithLifecycle()
    val messages by ai.messages.collectAsStateWithLifecycle()
    val loading by ai.loading.collectAsStateWithLifecycle()
    val error by ai.error.collectAsStateWithLifecycle()
    val version by ai.configVersion.collectAsStateWithLifecycle()
    val assets by appVm.assets.collectAsStateWithLifecycle()

    var assetId by remember(initialAssetId) { mutableStateOf(initialAssetId) }
    var input by remember { mutableStateOf("") }
    val hasKey = remember(provider, version) { ai.hasKey(provider) }
    val listState = rememberLazyListState()

    LaunchedEffect(messages.size, loading) {
        val n = messages.size + if (loading) 1 else 0
        if (n > 0) listState.animateScrollToItem(n - 1)
    }

    Screen(
        title = "Mecánico virtual",
        actions = {
            IconButton(onClick = { ai.clearChat() }) {
                Icon(Icons.Filled.Delete, contentDescription = "Limpiar conversación")
            }
        }
    ) { pad ->
        Column(Modifier.padding(pad).consumeWindowInsets(pad).fillMaxSize().imePadding()) {
            ChoiceChips(
                options = AiProvider.values().map { it.id to it.shortName },
                selected = provider.id,
                onSelect = { ai.setProvider(AiProvider.fromId(it)) },
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp)
            )
            ChoiceChips(
                options = listOf("0" to "Consulta general") + assets.map { it.id.toString() to "${it.brand} ${it.model}" },
                selected = (assetId ?: 0L).toString(),
                onSelect = { v -> assetId = v.toLongOrNull()?.takeIf { it > 0 } },
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp)
            )

            if (!hasKey) {
                FgCard(Modifier.fillMaxWidth().padding(20.dp)) {
                    Text("Falta la clave de ${provider.label}", fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold, color = StatusWarn)
                    Text("Pega tu clave de API en Ajustes para usar este proveedor.", color = TextSecondary, fontSize = 14.sp)
                    GhostButton("Ir a Ajustes") { onOpenSettings() }
                }
            }

            LazyColumn(
                Modifier.weight(1f).fillMaxWidth(),
                state = listState,
                contentPadding = androidx.compose.foundation.layout.PaddingValues(20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (messages.isEmpty()) {
                    item {
                        Text("Pregúntame sobre fallas, códigos OBD, mantenimiento o lecturas de tus máquinas.", color = TextSecondary)
                    }
                    items(
                        listOf(
                            "Analiza el último diagnóstico y dime qué tan grave es",
                            "¿Qué mantenimiento me toca ahora?",
                            "El motor vibra en ralentí, ¿qué reviso primero?"
                        )
                    ) { q ->
                        FgCard(Modifier.fillMaxWidth(), onClick = { ai.send(q, assetId) }) {
                            Text(q, fontSize = 14.sp)
                        }
                    }
                }
                items(messages) { m -> Bubble(m) }
                if (loading) item { LinearProgressIndicator(Modifier.fillMaxWidth(), color = Color.White) }
            }

            error?.let {
                Text(it, color = StatusCritical, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp))
            }

            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                FgField(
                    value = input,
                    onChange = { input = it },
                    label = "Escribe tu consulta",
                    modifier = Modifier.weight(1f),
                    singleLine = false
                )
                IconButton(
                    onClick = {
                        ai.send(input, assetId)
                        input = ""
                    },
                    enabled = input.isNotBlank() && !loading && hasKey
                ) {
                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Enviar")
                }
            }
        }
    }
}

@Composable
private fun Bubble(m: ChatMsg) {
    val mine = m.role == "user"
    Box(Modifier.fillMaxWidth(), contentAlignment = if (mine) Alignment.CenterEnd else Alignment.CenterStart) {
        Box(
            Modifier
                .fillMaxWidth(0.88f)
                .background(if (mine) Color.White else CardBg, RoundedCornerShape(18.dp))
                .padding(14.dp)
        ) {
            SelectionContainer {
                Text(m.text, color = if (mine) Color.Black else Color.White, fontSize = 15.sp)
            }
        }
    }
}
