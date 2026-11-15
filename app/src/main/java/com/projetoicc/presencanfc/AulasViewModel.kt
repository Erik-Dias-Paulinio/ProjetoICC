package com.projetoicc.presencanfc

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import com.google.firebase.firestore.AggregateSource
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.Query

data class AulaUi(val id: String, val data: Long, val aberta: Boolean)

// Usada também pelo PresencaViewModel
internal fun textoDeErro(e: Exception): String =
    when ((e as? FirebaseFirestoreException)?.code) {
        FirebaseFirestoreException.Code.PERMISSION_DENIED ->
            "Sem permissão. Verifique as regras de segurança."
        FirebaseFirestoreException.Code.UNAVAILABLE -> "Sem conexão com a internet"
        else -> "Algo deu errado. Tente novamente"
    }

class AulasViewModel(savedStateHandle: SavedStateHandle) : ViewModel() {

    val turmaId: String = checkNotNull(savedStateHandle.get<String>("turmaId"))
    private val db = FirebaseFirestore.getInstance()

    var nomeTurma by mutableStateOf("")
        private set
    var aulas by mutableStateOf<List<AulaUi>>(emptyList())
        private set
    var carregando by mutableStateOf(true)
        private set
    var erro by mutableStateOf<String?>(null)
        private set

    // Número de presentes por aula. Ausente = ainda carregando; -1 = falhou
    val contagens = mutableStateMapOf<String, Int>()

    private var listener: ListenerRegistration? = null

    init {
        db.collection("turmas").document(turmaId).get()
            .addOnSuccessListener { nomeTurma = it.getString("nome") ?: "" }

        listener = db.collection("turmas").document(turmaId).collection("aulas")
            .orderBy("data", Query.Direction.DESCENDING)
            .addSnapshotListener { snap, e ->
                carregando = false
                if (e != null) {
                    erro = textoDeErro(e)
                    return@addSnapshotListener
                }
                erro = null
                aulas = snap?.documents.orEmpty().map { d ->
                    AulaUi(
                        id = d.id,
                        data = d.getTimestamp("data")?.toDate()?.time ?: 0L,
                        aberta = d.getString("status") == "aberta"
                    )
                }
            }
    }

    // Conta os documentos de presenças da aula (consulta de contagem, sem baixar os documentos)
    fun carregarContagem(aulaId: String) {
        db.collection("turmas").document(turmaId)
            .collection("aulas").document(aulaId)
            .collection("presencas")
            .count().get(AggregateSource.SERVER)
            .addOnSuccessListener { contagens[aulaId] = it.count.toInt() }
            .addOnFailureListener { contagens[aulaId] = -1 }
    }

    override fun onCleared() {
        listener?.remove()
    }
}