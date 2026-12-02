package com.file.manager.v2

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import com.file.manager.v2.ui.App

class MainActivity : ComponentActivity() {
    private val viewModel: FileViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent { App(viewModel) }
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshAccess()
    }
}
