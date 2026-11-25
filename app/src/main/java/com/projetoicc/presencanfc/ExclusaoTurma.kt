package com.projetoicc.presencanfc

import com.google.android.gms.tasks.Task
import com.google.android.gms.tasks.Tasks
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Source
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import java.util.concurrent.ExecutionException
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException

enum class ResultadoExclusao { SAIU, TURMA_APAGADA }

object ExclusaoTurma {

    // Lotes pequenos para ficar dentro do limite de verificações das regras de segurança
    private const val LOTE_APAGAR = 15
    private const val LOTE_ALUNOS = 400

    // Sem rede, uma gravação ficaria esperando para sempre; o limite de tempo evita isso
    private fun <T> aguardar(tarefa: Task<T>): T = Tasks.await(tarefa, 30, TimeUnit.SECONDS)

    /**
     * Se a turma tem outros professores, só tira o [uid] da lista.
     * Se ele é o último, apaga a turma inteira.
     */
    suspend fun excluirOuSair(turmaId: String, uid: String): ResultadoExclusao =
        withContext(Dispatchers.IO) {
            val db = FirebaseFirestore.getInstance()
            val turmaRef = db.collection("turmas").document(turmaId)

            // A decisão é tomada numa transação, para dois professores excluindo
            // ao mesmo tempo não deixarem a turma sem dono
            val apagarTudo: Boolean = aguardar(
                db.runTransaction { tx ->
                    val snap = tx.get(turmaRef)
                    val ids = (snap.get("professorIds") as? List<*>)
                        ?.filterIsInstance<String>().orEmpty()
                    when {
                        uid !in ids -> false   // já tinha saído
                        ids.any { it != uid } -> {
                            tx.update(turmaRef, "professorIds", FieldValue.arrayRemove(uid))
                            false
                        }
                        else -> true           // é o último professor
                    }
                }
            )

            if (!apagarTudo) return@withContext ResultadoExclusao.SAIU

            apagarTurmaInteira(db, turmaRef, turmaId)
            ResultadoExclusao.TURMA_APAGADA
        }

    private suspend fun apagarTurmaInteira(
        db: FirebaseFirestore,
        turmaRef: DocumentReference,
        turmaId: String
    ) {
        // Source.SERVER: sem internet não dá para ter certeza de que nada ficou para trás
        val aulas = aguardar(turmaRef.collection("aulas").get(Source.SERVER)).documents

        val paraApagar = mutableListOf<DocumentReference>()
        for (aula in aulas) {
            val presencas =
                aguardar(aula.reference.collection("presencas").get(Source.SERVER)).documents
            presencas.forEach { paraApagar.add(it.reference) }
            paraApagar.add(aula.reference)
        }

        val alunos = aguardar(
            db.collection("alunos").whereArrayContains("turmaIds", turmaId).get(Source.SERVER)
        ).documents

        // 1. Presenças e aulas
        coroutineScope {
            paraApagar.chunked(LOTE_APAGAR).map { lote ->
                async {
                    val batch = db.batch()
                    lote.forEach { batch.delete(it) }
                    aguardar(batch.commit())
                }
            }.awaitAll()
        }

        // 2. Alunos: apaga quem só estava nesta turma; dos demais, só tira a turma
        alunos.chunked(LOTE_ALUNOS).forEach { lote ->
            val batch = db.batch()
            lote.forEach { doc ->
                val turmasDoAluno = (doc.get("turmaIds") as? List<*>).orEmpty()
                if (turmasDoAluno.size <= 1) {
                    batch.delete(doc.reference)
                } else {
                    batch.update(doc.reference, "turmaIds", FieldValue.arrayRemove(turmaId))
                }
            }
            aguardar(batch.commit())
        }

        // 3. Por último, a própria turma
        aguardar(turmaRef.delete())
    }

    fun textoDoErro(e: Throwable): String {
        val causa = (e as? ExecutionException)?.cause ?: e
        return when {
            causa is TimeoutException ->
                "Tempo esgotado. Confira a conexão e tente de novo"
            (causa as? FirebaseFirestoreException)?.code ==
                    FirebaseFirestoreException.Code.PERMISSION_DENIED ->
                "Sem permissão. Verifique as regras de segurança"
            (causa as? FirebaseFirestoreException)?.code ==
                    FirebaseFirestoreException.Code.UNAVAILABLE ->
                "Sem conexão com a internet"
            else -> "Não foi possível concluir a exclusão"
        }
    }
}