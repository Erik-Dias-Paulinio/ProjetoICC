package com.projetoicc.presencanfc

import android.util.Log
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException

data class Turma(val id: String, val nome: String)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TurmasScreen(
    onVerAulas: (String) -> Unit,
    onChamada: (String) -> Unit,
    onLogout: () -> Unit
) {
    val uid = remember { FirebaseAuth.getInstance().currentUser?.uid }

    var turmas by remember { mutableStateOf<List<Turma>>(emptyList()) }
    var carregando by remember { mutableStateOf(true) }
    var erro by remember { mutableStateOf<String?>(null) }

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
                    .map { doc -> Turma(doc.id, doc.getString("nome") ?: "Sem nome") }
                    .sortedBy { it.nome.lowercase() }
            }

        onDispose { registro.remove() }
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
                    "Nenhuma turma encontrada para você.",
                    textAlign = TextAlign.Center,
                    modifier = Modifier.align(Alignment.Center).padding(24.dp)
                )

                else -> LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(turmas, key = { it.id }) { turma ->
                        TurmaCard(
                            turma = turma,
                            onVerAulas = { onVerAulas(turma.id) },
                            onChamada = { onChamada(turma.id) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TurmaCard(turma: Turma, onVerAulas: () -> Unit, onChamada: () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Text(turma.nome, style = MaterialTheme.typography.titleLarge)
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