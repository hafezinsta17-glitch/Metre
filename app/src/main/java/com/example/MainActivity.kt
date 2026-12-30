package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.ViewModelProvider
import com.example.data.local.AppDatabase
import com.example.data.local.OfficeProfileRepository
import com.example.data.repository.MaterialPriceRepository
import com.example.data.repository.ProjectRepository
import com.example.ui.MainApp
import com.example.ui.theme.MetrehSazehTheme
import com.example.ui.viewmodel.TakeoffViewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val database = AppDatabase.getInstance(applicationContext)
        val repository = ProjectRepository(database.projectDao())
        val officeProfileRepository = OfficeProfileRepository(applicationContext)
        val materialPriceRepository = MaterialPriceRepository(database.materialPriceDao())
        val viewModel = ViewModelProvider(
            this,
            TakeoffViewModel.Factory(repository, officeProfileRepository, materialPriceRepository),
        )[TakeoffViewModel::class.java]

        setContent {
            MetrehSazehTheme {
                MainApp(viewModel = viewModel)
            }
        }
    }
}
