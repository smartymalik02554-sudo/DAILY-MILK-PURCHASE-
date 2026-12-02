package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.MilkLedgerDatabase
import com.example.data.MilkLedgerRepository
import com.example.ui.LedgerScreen
import com.example.ui.theme.DoodhKhataTheme
import com.example.viewmodel.LedgerViewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            DoodhKhataTheme {
                DoodhKhataApp()
            }
        }
    }
}

@Composable
fun DoodhKhataApp() {
    val ledgerViewModel: LedgerViewModel = viewModel(
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val dao = MilkLedgerDatabase.getInstance(app).milkLedgerDao()
                LedgerViewModel(repository = MilkLedgerRepository(dao))
            }
        }
    )

    LedgerScreen(viewModel = ledgerViewModel)
}
