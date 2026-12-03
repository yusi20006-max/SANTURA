package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.santuracademy.app.AppContainer
import com.example.santuracademy.app.SanturAcademyApp
import com.example.santuracademy.app.SanturAcademyViewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val container = AppContainer.getOrCreateDefault(applicationContext)

        setContent {
            val viewModel: SanturAcademyViewModel = viewModel(
                factory = SanturAcademyViewModel.Factory(container)
            )
            SanturAcademyApp(viewModel = viewModel)
        }
    }
}
