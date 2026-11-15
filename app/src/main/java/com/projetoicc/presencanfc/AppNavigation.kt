package com.projetoicc.presencanfc

import androidx.compose.runtime.Composable
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument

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

        composable("aulas/{turmaId}") {
            AulasScreen(
                onVoltar = { navController.popBackStack() },
                onAbrirAula = { turmaId, aulaId ->
                    navController.navigate("presenca/$turmaId/$aulaId")
                }
            )
        }

        composable("presenca/{turmaId}/{aulaId}") {
            PresencaScreen(
                onVoltar = { navController.popBackStack() },
                onContinuarChamada = { turmaId, aulaId ->
                    navController.navigate("chamada/$turmaId?aulaId=$aulaId")
                }
            )
        }

        // aulaId é opcional: sem ele a Chamada retoma a aula aberta ou cria uma nova
        composable(
            route = "chamada/{turmaId}?aulaId={aulaId}",
            arguments = listOf(
                navArgument("aulaId") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                }
            )
        ) {
            ChamadaScreen(onVoltar = { navController.popBackStack() })
        }
    }
}