package com.projetoicc.presencanfc

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChamadaScreen(onVoltar: () -> Unit, vm: ChamadaViewModel = viewModel()) {
    val haptic = LocalHapticFeedback.current
    val foco = LocalFocusManager.current
    var confirmarEncerrar by remember { mutableStateOf(false) }

    // O leitor só fica ligado quando o app está realmente esperando um crachá
    val lendo = !confirmarEncerrar && (
            (vm.modo == Modo.CONTABILIZAR && vm.aulaId != null) ||
                    (vm.modo == Modo.CADASTRAR &&
                            vm.fase == FaseCadastro.AGUARDANDO_CRACHA &&
                            vm.alunoDoCracha == null)
            )
    val estadoNfc = rememberLeitorNfc(lendo) { uid -> vm.aoLerCracha(uid) }

    // Vibra no sucesso e faz o aviso sumir sozinho
    val aviso = vm.aviso
    LaunchedEffect(aviso?.id) {
        if (aviso != null) {
            if (aviso.tipo == TipoAviso.SUCESSO) {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            }
            delay(2500)
            vm.limparAviso(aviso.id)
        }
    }

    val corCabecalho =
        if (vm.modo == Modo.CONTABILIZAR) MaterialTheme.colorScheme.primaryContainer
        else MaterialTheme.colorScheme.tertiaryContainer

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(if (vm.nomeTurma.isBlank()) "Chamada" else "${vm.nomeTurma} · Chamada")
                },
                navigationIcon = { TextButton(onClick = onVoltar) { Text("Voltar") } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = corCabecalho)
            )
        }
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).padding(16.dp)) {
            val mensagemErro = vm.erro
            when {
                vm.carregando -> Box(
                    Modifier.fillMaxWidth().weight(1f),
                    contentAlignment = Alignment.Center
                ) { CircularProgressIndicator() }

                mensagemErro != null -> Box(
                    Modifier.fillMaxWidth().weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        mensagemErro,
                        color = MaterialTheme.colorScheme.error,
                        textAlign = TextAlign.Center
                    )
                }

                else -> {
                    SeletorModo(vm.modo) { vm.trocarModo(it) }
                    Spacer(Modifier.height(12.dp))
                    AvisoNfc(estadoNfc)

                    if (vm.modo == Modo.CONTABILIZAR) {
                        ConteudoContabilizar(vm, estadoNfc) { confirmarEncerrar = true }
                    } else {
                        ConteudoCadastrar(vm) {
                            foco.clearFocus()
                            vm.confirmarFormulario()
                        }
                    }
                }
            }
        }
    }

    // Crachá que já pertence a um aluno de outra turma
    vm.alunoDoCracha?.let { aluno ->
        AlertDialog(
            onDismissRequest = { vm.cancelarConflito() },
            title = { Text("Crachá já cadastrado") },
            text = {
                Text("Este crachá é de ${aluno.nome} (matrícula ${aluno.matricula}). Adicionar à turma ${vm.nomeTurma}?")
            },
            confirmButton = {
                TextButton(onClick = { vm.adicionarAlunoExistenteATurma() }) { Text("Adicionar") }
            },
            dismissButton = {
                TextButton(onClick = { vm.cancelarConflito() }) { Text("Cancelar") }
            }
        )
    }

    if (confirmarEncerrar) {
        AlertDialog(
            onDismissRequest = { confirmarEncerrar = false },
            title = { Text("Encerrar chamada?") },
            text = { Text("${vm.presencas.size} presentes de ${vm.alunos.size} alunos.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmarEncerrar = false
                    vm.encerrarChamada { onVoltar() }
                }) { Text("Encerrar") }
            },
            dismissButton = {
                TextButton(onClick = { confirmarEncerrar = false }) { Text("Continuar") }
            }
        )
    }
}

@Composable
private fun SeletorModo(modo: Modo, aoTrocar: (Modo) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(Modo.CONTABILIZAR to "Contabilizar", Modo.CADASTRAR to "Cadastrar")
            .forEach { (m, rotulo) ->
                if (modo == m) {
                    Button(onClick = { aoTrocar(m) }, modifier = Modifier.weight(1f)) { Text(rotulo) }
                } else {
                    OutlinedButton(onClick = { aoTrocar(m) }, modifier = Modifier.weight(1f)) {
                        Text(rotulo)
                    }
                }
            }
    }
}

@Composable
private fun AvisoNfc(estado: EstadoNfc) {
    if (estado == EstadoNfc.OK) return
    val context = LocalContext.current
    Card(Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
        Column(Modifier.padding(12.dp)) {
            Text(
                if (estado == EstadoNfc.AUSENTE) "Este celular não tem NFC."
                else "O NFC está desligado."
            )
            if (estado == EstadoNfc.DESLIGADO) {
                TextButton(onClick = {
                    context.startActivity(Intent(Settings.ACTION_NFC_SETTINGS))
                }) { Text("Abrir configurações de NFC") }
            }
        }
    }
}

@Composable
private fun AreaAviso(aviso: Aviso?) {
    Box(
        Modifier.fillMaxWidth().height(96.dp).padding(vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        if (aviso != null) {
            val (fundo, texto) = when (aviso.tipo) {
                TipoAviso.SUCESSO -> Color(0xFF2E7D32) to Color.White
                TipoAviso.ATENCAO -> Color(0xFFF9A825) to Color.Black
                TipoAviso.ERRO -> Color(0xFFC62828) to Color.White
            }
            Card(
                modifier = Modifier.fillMaxSize(),
                colors = CardDefaults.cardColors(containerColor = fundo, contentColor = texto)
            ) {
                Column(
                    Modifier.fillMaxSize().padding(horizontal = 12.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        aviso.titulo,
                        style = MaterialTheme.typography.titleLarge,
                        textAlign = TextAlign.Center
                    )
                    if (aviso.detalhe.isNotBlank()) {
                        Text(aviso.detalhe, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
    }
}

@Composable
private fun ColumnScope.ConteudoContabilizar(
    vm: ChamadaViewModel,
    estadoNfc: EstadoNfc,
    onEncerrar: () -> Unit
) {
    val nomes = vm.alunos.associateBy { it.id }
    val formato = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }

    Text(
        "Presentes: ${vm.presencas.size} / ${vm.alunos.size}",
        style = MaterialTheme.typography.headlineSmall
    )
    Spacer(Modifier.height(12.dp))

    Card(Modifier.fillMaxWidth().height(110.dp)) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(
                if (estadoNfc == EstadoNfc.OK) "Aproxime o crachá" else "NFC indisponível",
                style = MaterialTheme.typography.titleMedium
            )
        }
    }

    AreaAviso(vm.aviso)

    Text("Últimos registros", style = MaterialTheme.typography.titleMedium)
    LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
        items(vm.presencas.take(6), key = { it.alunoId }) { p ->
            Row(
                Modifier.fillMaxWidth().padding(vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(nomes[p.alunoId]?.nome ?: "Aluno")
                Text(
                    "${formato.format(Date(p.horario))} · ${if (p.origem == "manual") "manual" else "crachá"}",
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
    }

    OutlinedButton(onClick = onEncerrar, modifier = Modifier.fillMaxWidth()) {
        Text("Encerrar chamada")
    }
}

@Composable
private fun ColumnScope.ConteudoCadastrar(vm: ChamadaViewModel, onConfirmar: () -> Unit) {
    if (vm.fase == FaseCadastro.FORMULARIO) {
        Text("Novo aluno", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = vm.nomeForm,
            onValueChange = { vm.nomeForm = it },
            label = { Text("Nome") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Words,
                imeAction = ImeAction.Next
            ),
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = vm.matriculaForm,
            onValueChange = { vm.matriculaForm = it },
            label = { Text("Matrícula") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { onConfirmar() }),
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(12.dp))
        Button(
            onClick = onConfirmar,
            modifier = Modifier.fillMaxWidth().height(52.dp)
        ) { Text("Confirmar e aguardar crachá") }
    } else {
        Card(Modifier.fillMaxWidth()) {
            Column(
                Modifier.fillMaxWidth().padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text("Aproxime o crachá de", style = MaterialTheme.typography.bodyMedium)
                Text(
                    vm.nomeForm,
                    style = MaterialTheme.typography.headlineSmall,
                    textAlign = TextAlign.Center
                )
                Text("Matrícula ${vm.matriculaForm}", style = MaterialTheme.typography.bodyMedium)
            }
        }
        Spacer(Modifier.height(12.dp))
        OutlinedButton(onClick = { vm.cancelarEspera() }, modifier = Modifier.fillMaxWidth()) {
            Text("Cancelar")
        }
    }

    AreaAviso(vm.aviso)
}