package com.mitra.d3tec7or

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.mitra.d3tec7or.ui.D3App
import com.mitra.d3tec7or.ui.theme.D3tec7orTheme
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            D3tec7orTheme {
                D3App()
            }
        }
    }
}
