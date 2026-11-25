package com.projetoicc.presencanfc

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.Source

// Se true, quem acabou de ser cadastrado já entra como presente na chamada atual
private const val CADASTRO_TAMBEM_REGISTRA_PRESENCA = false

enum class Modo { CONTABILIZAR, CADASTRAR }
enum class FaseCadastro { AGUARDANDO_CRACHA, FORMULARIO }
enum class TipoAviso { SUCESSO, ATENCAO, ERRO }

data class AlunoUi(val id: String, val nome: String, val matricula: String, val uidCracha: String)
data class PresencaUi(val alunoId: String, val horario: Long, val origem: String)
data class CadastroRecente(val alunoId: String, val nome: String, val matricula: String)
data class Aviso(
    val tipo: TipoAviso,
    val titulo: String,
    val detalhe: String = "",
    val alunoIdDesfazer: String? = null,   // se preenchido, o aviso mostra o botão Desfazer
    val id: Long = System.nanoTime()
)

class ChamadaViewModel(savedStateHandle: SavedStateHandle) : ViewModel() {

    val turmaId: String = checkNotNull(savedStateHandle.get<String>("turmaId"))
    private val db = FirebaseFirestore.getInstance()

    var nomeTurma by mutableStateOf("")
        private set
    var modo by mutableStateOf(Modo.CONTABILIZAR)
        private set
    var carregando by mutableStateOf(true)
        private set
    var erro by mutableStateOf<String?>(null)
        private set
    var aulaId by mutableStateOf<String?>(null)
        private set
    var alunos by mutableStateOf<List<AlunoUi>>(emptyList())
        private set
    var presencas by mutableStateOf<List<PresencaUi>>(emptyList())
        private set
    var aviso by mutableStateOf<Aviso?>(null)
        private set
    var fase by mutableStateOf(FaseCadastro.AGUARDANDO_CRACHA)
        private set
    var uidCapturado by mutableStateOf<String?>(null)
        private set
    var cadastrosRecentes by mutableStateOf<List<CadastroRecente>>(emptyList())
        private set

    var nomeForm by mutableStateOf("")
    var matriculaForm by mutableStateOf("")

    private val presentesIds = mutableSetOf<String>()
    private var ultimoUid = ""
    private var ultimaLeitura = 0L
    private var verificando = false
    private var listenerAlunos: ListenerRegistration? = null
    private var listenerPresencas: ListenerRegistration? = null

    init {
        db.collection("turmas").document(turmaId).get()
            .addOnSuccessListener { nomeTurma = it.getString("nome") ?: "" }

        // Alunos da turma, em tempo real (a busca pelo crachá é feita nesta lista)
        listenerAlunos = db.collection("alunos")
            .whereArrayContains("turmaIds", turmaId)
            .addSnapshotListener { snap, e ->
                if (e != null) {
                    erro = mensagemErro(e)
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
            }

        // Se veio de "Continuar chamada", abre exatamente aquela aula
        val aulaPedida = savedStateHandle.get<String>("aulaId")
        if (aulaPedida != null) iniciarAula(aulaPedida) else abrirAula()
    }

    private fun aulasRef() = db.collection("turmas").document(turmaId).collection("aulas")

    // Retoma a aula aberta da turma; se não houver, cria uma nova
    private fun abrirAula() {
        aulasRef().whereEqualTo("status", "aberta").limit(1).get()
            .addOnSuccessListener { snap ->
                val existente = snap.documents.firstOrNull()
                if (existente != null) {
                    iniciarAula(existente.id)
                } else {
                    aulasRef().add(mapOf("data" to Timestamp.now(), "status" to "aberta"))
                        .addOnSuccessListener { iniciarAula(it.id) }
                        .addOnFailureListener { erro = mensagemErro(it); carregando = false }
                }
            }
            .addOnFailureListener { erro = mensagemErro(it); carregando = false }
    }

    private fun iniciarAula(id: String) {
        aulaId = id
        carregando = false
        listenerPresencas = aulasRef().document(id).collection("presencas")
            .addSnapshotListener { snap, e ->
                if (e != null) {
                    erro = mensagemErro(e)
                    return@addSnapshotListener
                }
                val lista = snap?.documents.orEmpty().map { d ->
                    PresencaUi(
                        alunoId = d.id,
                        horario = d.getTimestamp("horario")?.toDate()?.time ?: 0L,
                        origem = d.getString("origem") ?: ""
                    )
                }
                presentesIds.clear()
                presentesIds.addAll(lista.map { it.alunoId })
                presencas = lista.sortedByDescending { it.horario }
            }
    }

    // ---------- Modo ----------

    fun trocarModo(novo: Modo) {
        modo = novo
        cancelarFormulario()
        aviso = null
    }

    fun limparAviso(id: Long) {
        if (aviso?.id == id) aviso = null
    }

    // ---------- Leitura do crachá ----------

    fun aoLerCracha(uid: String) {
        if (verificando) return
        val agora = System.currentTimeMillis()
        if (uid == ultimoUid && agora - ultimaLeitura < 1500) return   // ignora leitura repetida
        ultimoUid = uid
        ultimaLeitura = agora

        when (modo) {
            Modo.CONTABILIZAR -> contabilizar(uid)
            Modo.CADASTRAR -> if (fase == FaseCadastro.AGUARDANDO_CRACHA) processarCadastro(uid)
        }
    }

    // ---------- Modo Contabilizar ----------

    private fun contabilizar(uid: String) {
        val aula = aulaId ?: return
        val aluno = alunos.firstOrNull { it.uidCracha == uid }
        if (aluno != null) {
            registrarPresenca(aluno, aula)
            return
        }
        // Não está na turma: consulta o banco para saber se o crachá existe em outra turma
        db.collection("alunos").whereEqualTo("uidCracha", uid).limit(1).get()
            .addOnSuccessListener { snap ->
                val doc = snap.documents.firstOrNull()
                if (doc == null) {
                    mostrar(Aviso(TipoAviso.ERRO, "Crachá não cadastrado", "Use o modo Cadastrar"))
                } else {
                    mostrar(
                        Aviso(
                            TipoAviso.ERRO,
                            doc.getString("nome") ?: "Aluno",
                            "Não está nesta turma. Use o modo Cadastrar"
                        )
                    )
                }
            }
            .addOnFailureListener {
                mostrar(Aviso(TipoAviso.ERRO, "Falha na leitura", mensagemErro(it)))
            }
    }

    private fun registrarPresenca(aluno: AlunoUi, aula: String, comAviso: Boolean = true) {
        if (aluno.id in presentesIds) {
            if (comAviso) mostrar(Aviso(TipoAviso.ATENCAO, aluno.nome, "Já estava presente"))
            return
        }
        presentesIds.add(aluno.id)
        aulasRef().document(aula).collection("presencas").document(aluno.id)
            .set(mapOf("horario" to Timestamp.now(), "origem" to "nfc"))
            .addOnFailureListener {
                presentesIds.remove(aluno.id)
                mostrar(Aviso(TipoAviso.ERRO, "Falha ao registrar ${aluno.nome}", mensagemErro(it)))
            }
        if (comAviso) mostrar(Aviso(TipoAviso.SUCESSO, aluno.nome, "Matrícula ${aluno.matricula}"))
    }

    // ---------- Modo Cadastrar ----------

    private fun processarCadastro(uid: String) {
        // Já está nesta turma (lista carregada na memória)
        val naTurma = alunos.firstOrNull { it.uidCracha == uid }
        if (naTurma != null) {
            mostrar(Aviso(TipoAviso.ATENCAO, naTurma.nome, "Já está nesta turma"))
            return
        }

        // Source.SERVER: sem internet não dá para saber se o crachá é novo, então falha
        verificando = true
        db.collection("alunos").whereEqualTo("uidCracha", uid).limit(1).get(Source.SERVER)
            .addOnSuccessListener { snap ->
                verificando = false
                val existente = snap.documents.firstOrNull()
                if (existente != null) {
                    tratarAlunoExistente(existente)
                } else {
                    // Crachá novo: abre o formulário com o crachá já capturado
                    uidCapturado = uid
                    fase = FaseCadastro.FORMULARIO
                }
            }
            .addOnFailureListener {
                verificando = false
                mostrar(Aviso(TipoAviso.ERRO, "Não foi possível verificar o crachá", mensagemErro(it)))
            }
    }

    // Aluno que já existe no sistema: entra na turma direto, sem formulário
    private fun tratarAlunoExistente(doc: DocumentSnapshot) {
        val nome = doc.getString("nome") ?: "Aluno"
        val turmas = (doc.get("turmaIds") as? List<*>).orEmpty()
        if (turmas.contains(turmaId)) {
            mostrar(Aviso(TipoAviso.ATENCAO, nome, "Já está nesta turma"))
            return
        }
        db.collection("alunos").document(doc.id)
            .update("turmaIds", FieldValue.arrayUnion(turmaId))
            .addOnFailureListener {
                mostrar(Aviso(TipoAviso.ERRO, "Falha ao adicionar $nome", mensagemErro(it)))
            }
        registrarCadastro(
            AlunoUi(
                id = doc.id,
                nome = nome,
                matricula = doc.getString("matricula") ?: "",
                uidCracha = doc.getString("uidCracha") ?: ""
            )
        )
    }

    fun cancelarFormulario() {
        uidCapturado = null
        nomeForm = ""
        matriculaForm = ""
        fase = FaseCadastro.AGUARDANDO_CRACHA
    }

    fun confirmarFormulario() {
        val uid = uidCapturado ?: return
        if (nomeForm.isBlank() || matriculaForm.isBlank()) {
            mostrar(Aviso(TipoAviso.ERRO, "Preencha nome e matrícula"))
            return
        }
        if (verificando) return

        // Confere de novo: outro professor pode ter cadastrado este crachá com o formulário aberto
        verificando = true
        db.collection("alunos").whereEqualTo("uidCracha", uid).limit(1).get(Source.SERVER)
            .addOnSuccessListener { snap ->
                verificando = false
                val existente = snap.documents.firstOrNull()
                if (existente != null) {
                    cancelarFormulario()
                    tratarAlunoExistente(existente)
                } else {
                    criarAluno(uid)
                }
            }
            .addOnFailureListener {
                verificando = false
                mostrar(Aviso(TipoAviso.ERRO, "Não foi possível verificar o crachá", mensagemErro(it)))
            }
    }

    private fun criarAluno(uid: String) {
        val ref = db.collection("alunos").document()
        val novo = AlunoUi(ref.id, nomeForm.trim(), matriculaForm.trim(), uid)
        ref.set(
            mapOf(
                "nome" to novo.nome,
                "matricula" to novo.matricula,
                "uidCracha" to uid,
                "turmaIds" to listOf(turmaId)
            )
        ).addOnFailureListener {
            mostrar(Aviso(TipoAviso.ERRO, "Falha ao cadastrar ${novo.nome}", mensagemErro(it)))
        }
        cancelarFormulario()
        registrarCadastro(novo)
    }

    // Guarda na lista de recentes, avisa (com Desfazer) e, se configurado, já marca presença
    private fun registrarCadastro(aluno: AlunoUi) {
        cadastrosRecentes = (
                listOf(CadastroRecente(aluno.id, aluno.nome, aluno.matricula)) +
                        cadastrosRecentes.filter { it.alunoId != aluno.id }
                ).take(8)

        mostrar(
            Aviso(
                tipo = TipoAviso.SUCESSO,
                titulo = "${aluno.nome} adicionado(a)",
                detalhe = "Matrícula ${aluno.matricula}",
                alunoIdDesfazer = aluno.id
            )
        )

        if (CADASTRO_TAMBEM_REGISTRA_PRESENCA) {
            aulaId?.let { registrarPresenca(aluno, it, comAviso = false) }
        }
    }

    // Tira o aluno desta turma; se não estiver em nenhuma outra, apaga o cadastro
    fun desfazerCadastro(alunoId: String) {
        val item = cadastrosRecentes.firstOrNull { it.alunoId == alunoId } ?: return
        val alunoRef = db.collection("alunos").document(alunoId)

        db.runTransaction { tx ->
            val snap = tx.get(alunoRef)
            if (snap.exists()) {
                val restantes = (snap.get("turmaIds") as? List<*>).orEmpty()
                    .filter { it != turmaId }
                if (restantes.isEmpty()) {
                    tx.delete(alunoRef)
                } else {
                    tx.update(alunoRef, "turmaIds", FieldValue.arrayRemove(turmaId))
                }
            }
            null
        }.addOnSuccessListener {
            // Se já tinha presença na chamada aberta, remove também
            aulaId?.let {
                aulasRef().document(it).collection("presencas").document(alunoId).delete()
            }
            cadastrosRecentes = cadastrosRecentes.filter { it.alunoId != alunoId }
            mostrar(Aviso(TipoAviso.ATENCAO, "Cadastro desfeito", item.nome))
        }.addOnFailureListener {
            mostrar(Aviso(TipoAviso.ERRO, "Não foi possível desfazer", mensagemErro(it)))
        }
    }

    // ---------- Encerrar ----------

    fun encerrarChamada(aoConcluir: () -> Unit) {
        val aula = aulaId
        if (aula != null) aulasRef().document(aula).update("status", "encerrada")
        aoConcluir()
    }

    // ---------- Utilitários ----------

    private fun mostrar(novo: Aviso) {
        aviso = novo
    }

    private fun mensagemErro(e: Exception): String =
        when ((e as? FirebaseFirestoreException)?.code) {
            FirebaseFirestoreException.Code.PERMISSION_DENIED ->
                "Sem permissão. Verifique as regras de segurança."
            FirebaseFirestoreException.Code.UNAVAILABLE -> "Sem conexão com a internet"
            else -> "Algo deu errado. Tente novamente"
        }

    override fun onCleared() {
        listenerAlunos?.remove()
        listenerPresencas?.remove()
    }
}