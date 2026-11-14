package com.projetoicc.presencanfc

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.google.firebase.auth.FirebaseAuth

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            MaterialTheme {
                var logado by remember {
                    mutableStateOf(FirebaseAuth.getInstance().currentUser != null)
                }
                if (logado) {
                    AppNavigation(onLogout = { logado = false })
                } else {
                    LoginScreen(onLoginSuccess = { logado = true })
                }
            }
        }
    }
}