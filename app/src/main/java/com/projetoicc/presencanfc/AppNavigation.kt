package com.projetoicc.presencanfc

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController

@Composable
fun AppNavigation(onLogout: () -> Unit) {
    val navController = rememberNavController()

    NavHost(navController = navController, startDestination = "turmas") {

        composable("turmas") {
            TurmasScreen(
                onVerAulas = { turmaId -> navController.navigate("aulas/$turmaId") },
                onChamada = { turmaId -> navController.navigate("chamada/$turmaId") },
                onLogout = onLogout
            )
        }

        composable("aulas/{turmaId}") { entrada ->
            val turmaId = entrada.arguments?.getString("turmaId") ?: ""
            TelaProvisoria("Aulas da turma", turmaId) { navController.popBackStack() }
        }

        composable("chamada/{turmaId}") {
            ChamadaScreen(onVoltar = { navController.popBackStack() })
        }
    }
}

// Telas temporárias, só para a navegação funcionar. Serão substituídas uma a uma.
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TelaProvisoria(titulo: String, turmaId: String, onVoltar: () -> Unit) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(titulo) },
                navigationIcon = { TextButton(onClick = onVoltar) { Text("Voltar") } }
            )
        }
    ) { padding ->
        Box(
            Modifier.fillMaxSize().padding(padding),
            contentAlignment = Alignment.Center
        ) {
            Text("Em construção\nturmaId: $turmaId", textAlign = TextAlign.Center)
        }
    }
}