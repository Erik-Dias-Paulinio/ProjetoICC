package com.projetoicc.presencanfc

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import com.google.firebase.Timestamp
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration

data class LinhaPresenca(
    val alunoId: String,
    val nome: String,
    val matricula: String,
    val horario: Long,
    val origem: String
)

class PresencaViewModel(savedStateHandle: SavedStateHandle) : ViewModel() {

    val turmaId: String = checkNotNull(savedStateHandle.get<String>("turmaId"))
    val aulaId: String = checkNotNull(savedStateHandle.get<String>("aulaId"))

    private val db = FirebaseFirestore.getInstance()
    private val aulaRef = db.collection("turmas").document(turmaId)
        .collection("aulas").document(aulaId)

    var nomeTurma by mutableStateOf("")
        private set
    var dataAula by mutableStateOf<Long?>(null)
        private set
    var aberta by mutableStateOf(false)
        private set
    var alunos by mutableStateOf<List<AlunoUi>>(emptyList())
        private set
    var presencas by mutableStateOf<List<PresencaUi>>(emptyList())
        private set
    var erro by mutableStateOf<String?>(null)
        private set
    var mensagem by mutableStateOf<String?>(null)
        private set

    private var aulaOk by mutableStateOf(false)
    private var alunosOk by mutableStateOf(false)
    private var presencasOk by mutableStateOf(false)
    val carregando: Boolean get() = !(aulaOk && alunosOk && presencasOk)

    private val listeners = mutableListOf<ListenerRegistration>()

    // Quem está presente (com o nome vindo da lista de alunos da turma)
    val presentes: List<LinhaPresenca>
        get() {
            val porId = alunos.associateBy { it.id }
            return presencas.map { p ->
                val a = porId[p.alunoId]
                LinhaPresenca(
                    alunoId = p.alunoId,
                    nome = a?.nome ?: "Aluno removido da turma",
                    matricula = a?.matricula ?: "",
                    horario = p.horario,
                    origem = p.origem
                )
            }.sortedBy { it.nome.lowercase() }
        }

    // Alunos da turma sem presença nesta aula
    val ausentes: List<AlunoUi>
        get() {
            val ids = presencas.map { it.alunoId }.toSet()
            return alunos.filter { it.id !in ids }
        }

    init {
        db.collection("turmas").document(turmaId).get()
            .addOnSuccessListener { nomeTurma = it.getString("nome") ?: "" }

        listeners += aulaRef.addSnapshotListener { snap, e ->
            if (e != null) {
                erro = textoDeErro(e)
                return@addSnapshotListener
            }
            if (snap != null && !snap.exists()) {
                erro = "Aula não encontrada"
                return@addSnapshotListener
            }
            dataAula = snap?.getTimestamp("data")?.toDate()?.time
            aberta = snap?.getString("status") == "aberta"
            aulaOk = true
        }

        listeners += db.collection("alunos").whereArrayContains("turmaIds", turmaId)
            .addSnapshotListener { snap, e ->
                if (e != null) {
                    erro = textoDeErro(e)
                    return@addSnapshotListener
                }
                alunos = snap?.documents.orEmpty().map { d ->
                    AlunoUi(
                        id = d.id,
                        nome = d.getString("nome") ?: "",
                        matricula = d.getString("matricula") ?: "",
                        uidCracha = d.getString("uidCracha") ?: ""
                    )
                }.sortedBy { it.nome.lowercase() }
                alunosOk = true
            }

        listeners += aulaRef.collection("presencas")
            .addSnapshotListener { snap, e ->
                if (e != null) {
                    erro = textoDeErro(e)
                    return@addSnapshotListener
                }
                presencas = snap?.documents.orEmpty().map { d ->
                    PresencaUi(
                        alunoId = d.id,
                        horario = d.getTimestamp("horario")?.toDate()?.time ?: 0L,
                        origem = d.getString("origem") ?: ""
                    )
                }
                presencasOk = true
            }
    }

    fun marcarPresente(aluno: AlunoUi) {
        aulaRef.collection("presencas").document(aluno.id)
            .set(mapOf("horario" to Timestamp.now(), "origem" to "manual"))
            .addOnFailureListener { mensagem = "Falha ao marcar ${aluno.nome}: ${textoDeErro(it)}" }
        mensagem = "${aluno.nome} marcado(a) como presente"
    }

    fun removerPresenca(linha: LinhaPresenca) {
        aulaRef.collection("presencas").document(linha.alunoId).delete()
            .addOnFailureListener { mensagem = "Falha ao remover ${linha.nome}: ${textoDeErro(it)}" }
        mensagem = "Presença de ${linha.nome} removida"
    }

    fun encerrarAula() {
        aulaRef.update("status", "encerrada")
            .addOnFailureListener { mensagem = "Falha ao encerrar: ${textoDeErro(it)}" }
        mensagem = "Aula encerrada"
    }

    fun limparMensagem() {
        mensagem = null
    }

    override fun onCleared() {
        listeners.forEach { it.remove() }
    }
}