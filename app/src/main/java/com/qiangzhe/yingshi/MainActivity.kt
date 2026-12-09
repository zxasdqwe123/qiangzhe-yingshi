package com.qiangzhe.yingshi

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.Text
import com.qiangzhe.yingshi.ui.theme.QiangzheTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            QiangzheTheme(darkTheme = true) {
                Text("强者影视")
            }
        }
    }
}
