package com.projetoicc.presencanfc

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AulasScreen(
    onVoltar: () -> Unit,
    onAbrirAula: (turmaId: String, aulaId: String) -> Unit,
    vm: AulasViewModel = viewModel()
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(if (vm.nomeTurma.isBlank()) "Aulas" else "${vm.nomeTurma} · Aulas")
                },
                navigationIcon = { TextButton(onClick = onVoltar) { Text("Voltar") } }
            )
        }
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            val mensagemErro = vm.erro
            when {
                vm.carregando -> CircularProgressIndicator(Modifier.align(Alignment.Center))

                mensagemErro != null -> Text(
                    mensagemErro,
                    color = MaterialTheme.colorScheme.error,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.align(Alignment.Center).padding(24.dp)
                )

                vm.aulas.isEmpty() -> Text(
                    "Nenhuma aula ainda.\nToque em Chamada na tela de turmas para começar.",
                    textAlign = TextAlign.Center,
                    modifier = Modifier.align(Alignment.Center).padding(24.dp)
                )

                else -> LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(vm.aulas, key = { it.id }) { aula ->
                        // Só as aulas que aparecem na tela têm a contagem buscada
                        LaunchedEffect(aula.id) { vm.carregarContagem(aula.id) }
                        AulaCard(aula, vm.contagens[aula.id]) { onAbrirAula(vm.turmaId, aula.id) }
                    }
                }
            }
        }
    }
}

@Composable
private fun AulaCard(aula: AulaUi, contagem: Int?, onClick: () -> Unit) {
    val formato = remember {
        SimpleDateFormat("EEE, dd/MM · HH:mm", Locale.forLanguageTag("pt-BR"))
    }
    val dataTexto = formato.format(Date(aula.data)).replaceFirstChar { it.uppercase() }
    val presentesTexto = when {
        contagem == null -> "…"
        contagem < 0 -> "—"
        contagem == 1 -> "1 presente"
        else -> "$contagem presentes"
    }

    Card(Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Row(
            Modifier.fillMaxWidth().padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(dataTexto, style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(4.dp))
                Text(presentesTexto, style = MaterialTheme.typography.bodyMedium)
            }
            if (aula.aberta) {
                Surface(
                    color = MaterialTheme.colorScheme.tertiaryContainer,
                    shape = MaterialTheme.shapes.small
                ) {
                    Text(
                        "Aberta",
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
        }
    }
}