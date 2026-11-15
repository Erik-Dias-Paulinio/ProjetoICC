package com.projetoicc.presencanfc

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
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
fun PresencaScreen(
    onVoltar: () -> Unit,
    onContinuarChamada: (turmaId: String, aulaId: String) -> Unit,
    vm: PresencaViewModel = viewModel()
) {
    val snackbar = remember { SnackbarHostState() }
    var aba by rememberSaveable { mutableStateOf(0) }
    var alvoRemover by remember { mutableStateOf<LinhaPresenca?>(null) }
    var alvoMarcar by remember { mutableStateOf<AlunoUi?>(null) }
    var confirmarEncerrar by remember { mutableStateOf(false) }

    val formatoTitulo = remember {
        SimpleDateFormat("dd/MM · HH:mm", Locale.forLanguageTag("pt-BR"))
    }
    val formatoHora = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }

    LaunchedEffect(vm.mensagem) {
        vm.mensagem?.let {
            snackbar.showSnackbar(it)
            vm.limparMensagem()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(vm.dataAula?.let { "Aula de ${formatoTitulo.format(Date(it))}" } ?: "Aula")
                },
                navigationIcon = { TextButton(onClick = onVoltar) { Text("Voltar") } }
            )
        },
        snackbarHost = { SnackbarHost(snackbar) }
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            val mensagemErro = vm.erro
            when {
                mensagemErro != null -> Box(
                    Modifier.fillMaxSize().padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        mensagemErro,
                        color = MaterialTheme.colorScheme.error,
                        textAlign = TextAlign.Center
                    )
                }

                vm.carregando -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }

                else -> {
                    val presentes = vm.presentes
                    val ausentes = vm.ausentes

                    if (vm.aberta) {
                        Card(
                            modifier = Modifier.fillMaxWidth().padding(16.dp, 16.dp, 16.dp, 0.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.tertiaryContainer
                            )
                        ) {
                            Column(Modifier.padding(12.dp)) {
                                Text("Chamada em andamento", style = MaterialTheme.typography.titleMedium)
                                Spacer(Modifier.height(8.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(
                                        onClick = { onContinuarChamada(vm.turmaId, vm.aulaId) },
                                        modifier = Modifier.weight(1f)
                                    ) { Text("Continuar chamada") }
                                    OutlinedButton(
                                        onClick = { confirmarEncerrar = true },
                                        modifier = Modifier.weight(1f)
                                    ) { Text("Encerrar aula") }
                                }
                            }
                        }
                    }

                    Text(
                        "Presentes ${presentes.size} · Ausentes ${ausentes.size}",
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.padding(16.dp)
                    )

                    TabRow(selectedTabIndex = aba) {
                        Tab(
                            selected = aba == 0,
                            onClick = { aba = 0 },
                            text = { Text("Presentes (${presentes.size})") }
                        )
                        Tab(
                            selected = aba == 1,
                            onClick = { aba = 1 },
                            text = { Text("Ausentes (${ausentes.size})") }
                        )
                    }

                    if (aba == 0) {
                        if (presentes.isEmpty()) {
                            VazioTexto("Ninguém presente ainda.")
                        } else {
                            Text(
                                "Toque em um nome para remover a presença",
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(16.dp, 12.dp, 16.dp, 0.dp)
                            )
                            LazyColumn(contentPadding = PaddingValues(vertical = 8.dp)) {
                                items(presentes, key = { it.alunoId }) { linha ->
                                    Row(
                                        Modifier.fillMaxWidth()
                                            .clickable { alvoRemover = linha }
                                            .padding(horizontal = 16.dp, vertical = 12.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(Modifier.weight(1f)) {
                                            Text(linha.nome, style = MaterialTheme.typography.bodyLarge)
                                            if (linha.matricula.isNotBlank()) {
                                                Text(linha.matricula, style = MaterialTheme.typography.bodySmall)
                                            }
                                        }
                                        Column(horizontalAlignment = Alignment.End) {
                                            Text(formatoHora.format(Date(linha.horario)))
                                            if (linha.origem == "manual") {
                                                Text("manual", style = MaterialTheme.typography.labelSmall)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        if (ausentes.isEmpty()) {
                            VazioTexto("Todos os alunos estiveram presentes.")
                        } else {
                            Text(
                                "Toque em um nome para marcar como presente",
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(16.dp, 12.dp, 16.dp, 0.dp)
                            )
                            LazyColumn(contentPadding = PaddingValues(vertical = 8.dp)) {
                                items(ausentes, key = { it.id }) { aluno ->
                                    Column(
                                        Modifier.fillMaxWidth()
                                            .clickable { alvoMarcar = aluno }
                                            .padding(horizontal = 16.dp, vertical = 12.dp)
                                    ) {
                                        Text(aluno.nome, style = MaterialTheme.typography.bodyLarge)
                                        if (aluno.matricula.isNotBlank()) {
                                            Text(aluno.matricula, style = MaterialTheme.typography.bodySmall)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    alvoRemover?.let { linha ->
        AlertDialog(
            onDismissRequest = { alvoRemover = null },
            title = { Text("Remover presença?") },
            text = { Text("A presença de ${linha.nome} será removida desta aula.") },
            confirmButton = {
                TextButton(onClick = {
                    vm.removerPresenca(linha)
                    alvoRemover = null
                }) { Text("Remover") }
            },
            dismissButton = { TextButton(onClick = { alvoRemover = null }) { Text("Cancelar") } }
        )
    }

    alvoMarcar?.let { aluno ->
        AlertDialog(
            onDismissRequest = { alvoMarcar = null },
            title = { Text("Marcar como presente?") },
            text = { Text("${aluno.nome} será marcado(a) como presente nesta aula (registro manual).") },
            confirmButton = {
                TextButton(onClick = {
                    vm.marcarPresente(aluno)
                    alvoMarcar = null
                }) { Text("Marcar") }
            },
            dismissButton = { TextButton(onClick = { alvoMarcar = null }) { Text("Cancelar") } }
        )
    }

    if (confirmarEncerrar) {
        AlertDialog(
            onDismissRequest = { confirmarEncerrar = false },
            title = { Text("Encerrar aula?") },
            text = { Text("A chamada será encerrada. Você ainda poderá ajustar presenças manualmente.") },
            confirmButton = {
                TextButton(onClick = {
                    vm.encerrarAula()
                    confirmarEncerrar = false
                }) { Text("Encerrar") }
            },
            dismissButton = { TextButton(onClick = { confirmarEncerrar = false }) { Text("Cancelar") } }
        )
    }
}

@Composable
private fun VazioTexto(texto: String) {
    Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
        Text(texto, textAlign = TextAlign.Center)
    }
}