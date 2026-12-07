package com.chenyun.boltgroupdesigner

import android.os.Bundle
import androidx.compose.runtime.CompositionLocalProvider
import com.chenyun.boltgroupdesigner.ui.components.LocalPrecision
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import com.chenyun.boltgroupdesigner.ui.design.DesignViewModel
import com.chenyun.boltgroupdesigner.ui.navigation.BoltNavigation
import com.chenyun.boltgroupdesigner.ui.theme.BoltTheme

class MainActivity : ComponentActivity() {
    private val design by viewModels<DesignViewModel>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { BoltTheme { CompositionLocalProvider(LocalPrecision provides design.settings.precision) { BoltNavigation(design) } } }
    }
}
