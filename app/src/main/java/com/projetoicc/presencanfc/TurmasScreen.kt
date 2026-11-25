package com.projetoicc.presencanfc

import android.util.Log
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.launch

data class Turma(val id: String, val nome: String, val qtdProfessores: Int = 1)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TurmasScreen(
    onVerAulas: (String) -> Unit,
    onChamada: (String) -> Unit,
    onLogout: () -> Unit
) {
    val uid = remember { FirebaseAuth.getInstance().currentUser?.uid }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    var turmas by remember { mutableStateOf<List<Turma>>(emptyList()) }
    var carregando by remember { mutableStateOf(true) }
    var erro by remember { mutableStateOf<String?>(null) }

    // Nova turma
    var mostrarDialogo by remember { mutableStateOf(false) }
    var nomeNovo by remember { mutableStateOf("") }
    var erroNome by remember { mutableStateOf<String?>(null) }

    // Exclusão
    var turmaParaExcluir by remember { mutableStateOf<Turma?>(null) }
    var confirmacao by remember { mutableStateOf("") }
    var excluindo by remember { mutableStateOf(false) }

    // Escuta as turmas em tempo real e para de escutar ao sair da tela
    DisposableEffect(uid) {
        if (uid == null) {
            carregando = false
            erro = "Sessão expirada. Entre novamente."
            return@DisposableEffect onDispose { }
        }

        val registro = FirebaseFirestore.getInstance()
            .collection("turmas")
            .whereArrayContains("professorIds", uid)
            .addSnapshotListener { snapshot, e ->
                carregando = false
                if (e != null) {
                    Log.e("Turmas", "Erro ao carregar turmas", e)
                    erro = when ((e as? FirebaseFirestoreException)?.code) {
                        FirebaseFirestoreException.Code.PERMISSION_DENIED ->
                            "Sem permissão para ver as turmas. Verifique as regras de segurança."
                        FirebaseFirestoreException.Code.UNAVAILABLE ->
                            "Sem conexão com a internet"
                        else -> "Não foi possível carregar as turmas"
                    }
                    return@addSnapshotListener
                }
                erro = null
                turmas = snapshot?.documents.orEmpty()
                    .map { doc ->
                        Turma(
                            id = doc.id,
                            nome = doc.getString("nome") ?: "Sem nome",
                            qtdProfessores = (doc.get("professorIds") as? List<*>)?.size ?: 1
                        )
                    }
                    .sortedBy { it.nome.lowercase() }
            }

        onDispose { registro.remove() }
    }

    fun fecharDialogo() {
        mostrarDialogo = false
        nomeNovo = ""
        erroNome = null
    }

    fun criarTurma() {
        val nome = nomeNovo.trim()
        when {
            uid == null -> erroNome = "Sessão expirada. Entre novamente."
            nome.isEmpty() -> erroNome = "Digite o nome da turma"
            turmas.any { it.nome.equals(nome, ignoreCase = true) } ->
                erroNome = "Você já tem uma turma com esse nome"
            else -> {
                FirebaseFirestore.getInstance().collection("turmas")
                    .add(mapOf("nome" to nome, "professorIds" to listOf(uid)))
                    .addOnFailureListener { e ->
                        Log.e("Turmas", "Erro ao criar turma", e)
                        val motivo = when ((e as? FirebaseFirestoreException)?.code) {
                            FirebaseFirestoreException.Code.PERMISSION_DENIED -> "sem permissão"
                            FirebaseFirestoreException.Code.UNAVAILABLE -> "sem conexão"
                            else -> "erro inesperado"
                        }
                        scope.launch { snackbar.showSnackbar("Não foi possível criar a turma ($motivo)") }
                    }
                fecharDialogo()
                scope.launch { snackbar.showSnackbar("Turma criada: $nome") }
            }
        }
    }

    fun cancelarExclusao() {
        turmaParaExcluir = null
        confirmacao = ""
    }

    fun excluirTurma(turma: Turma) {
        val meuUid = uid ?: return
        scope.launch {
            excluindo = true
            val resultado = runCatching { ExclusaoTurma.excluirOuSair(turma.id, meuUid) }
            excluindo = false
            cancelarExclusao()
            resultado
                .onSuccess {
                    snackbar.showSnackbar(
                        when (it) {
                            ResultadoExclusao.SAIU -> "Turma removida da sua lista: ${turma.nome}"
                            ResultadoExclusao.TURMA_APAGADA -> "Turma excluída: ${turma.nome}"
                        }
                    )
                }
                .onFailure {
                    Log.e("Turmas", "Erro ao excluir turma", it)
                    snackbar.showSnackbar(ExclusaoTurma.textoDoErro(it))
                }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Minhas turmas") },
                actions = {
                    TextButton(onClick = {
                        FirebaseAuth.getInstance().signOut()
                        onLogout()
                    }) { Text("Sair") }
                }
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
        floatingActionButton = {
            if (!carregando && erro == null) {
                ExtendedFloatingActionButton(onClick = { mostrarDialogo = true }) {
                    Text("Nova turma")
                }
            }
        }
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            val mensagemErro = erro
            when {
                carregando -> CircularProgressIndicator(Modifier.align(Alignment.Center))

                mensagemErro != null -> Text(
                    mensagemErro,
                    color = MaterialTheme.colorScheme.error,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.align(Alignment.Center).padding(24.dp)
                )

                turmas.isEmpty() -> Text(
                    "Nenhuma turma ainda.\nToque em Nova turma para criar a primeira.",
                    textAlign = TextAlign.Center,
                    modifier = Modifier.align(Alignment.Center).padding(24.dp)
                )

                else -> LazyColumn(
                    contentPadding = PaddingValues(16.dp, 16.dp, 16.dp, 96.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(turmas, key = { it.id }) { turma ->
                        TurmaCard(
                            turma = turma,
                            onVerAulas = { onVerAulas(turma.id) },
                            onChamada = { onChamada(turma.id) },
                            onExcluir = { turmaParaExcluir = turma }
                        )
                    }
                }
            }
        }
    }

    if (mostrarDialogo) {
        AlertDialog(
            onDismissRequest = { fecharDialogo() },
            title = { Text("Nova turma") },
            text = {
                OutlinedTextField(
                    value = nomeNovo,
                    onValueChange = {
                        if (it.length <= 60) nomeNovo = it
                        erroNome = null
                    },
                    label = { Text("Nome da turma") },
                    singleLine = true,
                    isError = erroNome != null,
                    supportingText = { erroNome?.let { Text(it) } },
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Sentences,
                        imeAction = ImeAction.Done
                    ),
                    keyboardActions = KeyboardActions(onDone = { criarTurma() }),
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = { TextButton(onClick = { criarTurma() }) { Text("Criar") } },
            dismissButton = { TextButton(onClick = { fecharDialogo() }) { Text("Cancelar") } }
        )
    }

    turmaParaExcluir?.let { turma ->
        val soVoce = turma.qtdProfessores <= 1
        val nomeConfere = confirmacao.trim().equals(turma.nome.trim(), ignoreCase = true)
        val podeConfirmar = !excluindo && (!soVoce || nomeConfere)
        val outros = turma.qtdProfessores - 1

        AlertDialog(
            onDismissRequest = { if (!excluindo) cancelarExclusao() },
            title = { Text(if (soVoce) "Excluir turma?" else "Excluir da sua lista?") },
            text = {
                Column {
                    if (soVoce) {
                        Text(
                            "Você é o único professor da turma ${turma.nome}. Serão apagadas " +
                                    "a turma, todas as aulas e todas as presenças, e também os " +
                                    "alunos que não estiverem em nenhuma outra turma. " +
                                    "Esta ação não pode ser desfeita."
                        )
                        Spacer(Modifier.height(12.dp))
                        OutlinedTextField(
                            value = confirmacao,
                            onValueChange = { confirmacao = it },
                            label = { Text("Digite o nome da turma para confirmar") },
                            singleLine = true,
                            enabled = !excluindo,
                            modifier = Modifier.fillMaxWidth()
                        )
                    } else {
                        Text(
                            "A turma ${turma.nome} deixará de aparecer para você, mas continua " +
                                    "existindo para " +
                                    (if (outros == 1) "o outro professor" else "os outros $outros professores") +
                                    ", com todas as aulas e presenças. Para voltar a vê-la, será " +
                                    "preciso que alguém te adicione de novo."
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(enabled = podeConfirmar, onClick = { excluirTurma(turma) }) {
                    if (excluindo) {
                        CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                    } else {
                        Text(
                            if (soVoce) "Excluir" else "Remover",
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            },
            dismissButton = {
                TextButton(enabled = !excluindo, onClick = { cancelarExclusao() }) {
                    Text("Cancelar")
                }
            }
        )
    }
}

@Composable
private fun TurmaCard(
    turma: Turma,
    onVerAulas: () -> Unit,
    onChamada: () -> Unit,
    onExcluir: () -> Unit
) {
    var menuAberto by remember { mutableStateOf(false) }

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    turma.nome,
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.weight(1f)
                )
                Box {
                    IconButton(onClick = { menuAberto = true }) {
                        Text("⋮", style = MaterialTheme.typography.titleLarge)
                    }
                    DropdownMenu(expanded = menuAberto, onDismissRequest = { menuAberto = false }) {
                        DropdownMenuItem(
                            text = {
                                Text("Excluir turma", color = MaterialTheme.colorScheme.error)
                            },
                            onClick = {
                                menuAberto = false
                                onExcluir()
                            }
                        )
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onVerAulas, modifier = Modifier.weight(1f)) {
                    Text("Ver aulas")
                }
                Button(onClick = onChamada, modifier = Modifier.weight(1f)) {
                    Text("Chamada")
                }
            }
        }
    }
}