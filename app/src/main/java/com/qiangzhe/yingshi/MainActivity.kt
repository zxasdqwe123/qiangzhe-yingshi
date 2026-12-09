package com.qiangzhe.yingshi

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.qiangzhe.yingshi.ui.QiangzheApp
import com.qiangzhe.yingshi.ui.theme.QiangzheTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            // 看片场景固定深色，夜间不刺眼
            QiangzheTheme(darkTheme = true) {
                QiangzheApp()
            }
        }
    }
}
