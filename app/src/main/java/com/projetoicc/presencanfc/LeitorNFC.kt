package com.projetoicc.presencanfc

import android.content.Context
import android.content.ContextWrapper
import android.nfc.NfcAdapter
import androidx.activity.ComponentActivity
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver

enum class EstadoNfc { OK, DESLIGADO, AUSENTE }

private fun Context.encontrarActivity(): ComponentActivity {
    var contexto = this
    while (contexto is ContextWrapper) {
        if (contexto is ComponentActivity) return contexto
        contexto = contexto.baseContext
    }
    throw IllegalStateException("Activity não encontrada")
}

private fun estadoDe(adapter: NfcAdapter?): EstadoNfc = when {
    adapter == null -> EstadoNfc.AUSENTE
    !adapter.isEnabled -> EstadoNfc.DESLIGADO
    else -> EstadoNfc.OK
}

/**
 * Liga o leitor NFC enquanto [ativo] for verdadeiro e esta tela estiver na composição.
 * Devolve o estado do NFC do aparelho (para avisar se está desligado ou ausente).
 */
@Composable
fun rememberLeitorNfc(ativo: Boolean, aoLerUid: (String) -> Unit): EstadoNfc {
    val context = LocalContext.current
    val activity = remember(context) { context.encontrarActivity() }
    val adapter = remember(activity) { NfcAdapter.getDefaultAdapter(activity) }
    val aoLerAtual by rememberUpdatedState(aoLerUid)
    var estado by remember { mutableStateOf(estadoDe(adapter)) }

    // Reavalia se o NFC foi ligado/desligado quando o app volta ao primeiro plano
    DisposableEffect(activity) {
        val observador = LifecycleEventObserver { _, evento ->
            if (evento == Lifecycle.Event.ON_RESUME) estado = estadoDe(adapter)
        }
        activity.lifecycle.addObserver(observador)
        onDispose { activity.lifecycle.removeObserver(observador) }
    }

    DisposableEffect(ativo, estado) {
        if (ativo && adapter != null && estado == EstadoNfc.OK) {
            adapter.enableReaderMode(
                activity,
                { tag ->
                    val uid = tag.id.joinToString("") { "%02X".format(it) }
                    activity.runOnUiThread { aoLerAtual(uid) }
                },
                NfcAdapter.FLAG_READER_NFC_A or
                        NfcAdapter.FLAG_READER_NFC_B or
                        NfcAdapter.FLAG_READER_NFC_F or
                        NfcAdapter.FLAG_READER_NFC_V or
                        NfcAdapter.FLAG_READER_SKIP_NDEF_CHECK,
                null
            )
        }
        onDispose {
            if (adapter != null) {
                try { adapter.disableReaderMode(activity) } catch (_: Exception) { }
            }
        }
    }
    return estado
}