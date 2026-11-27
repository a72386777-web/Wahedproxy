package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.credentials.CredentialManager
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.auth.GoogleAuthHelper
import com.example.ui.ZeXaNApp
import com.example.ui.ZeXaNViewModel
import com.example.ui.theme.ZeXaNTheme

class MainActivity : ComponentActivity() {
    private lateinit var appContainer: ZeXaNAppContainer

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )

        appContainer = ZeXaNAppContainer(applicationContext)

        // Silent Google auto-sign-in for previously authorized accounts
        val credentialManager = CredentialManager.create(this)
        GoogleAuthHelper.attemptAutoSignIn(
            context = this,
            credentialManager = credentialManager,
            onAuthSuccess = {},
            onUnauthenticated = {},
            scope = lifecycleScope
        )

        setContent {
            ZeXaNTheme {
                val viewModel: ZeXaNViewModel = viewModel(
                    factory = viewModelFactory {
                        initializer {
                            ZeXaNViewModel(appContainer)
                        }
                    }
                )
                ZeXaNApp(viewModel = viewModel)
            }
        }
    }
}
