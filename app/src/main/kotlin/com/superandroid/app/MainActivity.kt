package com.superandroid.app

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.material3.windowsizeclass.ExperimentalMaterial3WindowSizeClassApi
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.material3.windowsizeclass.calculateWindowSizeClass
import com.superandroid.app.shell.SuperAppShell
import com.superandroid.core.data.prefs.PreferencesRepository
import com.superandroid.core.privilege.PrivilegeCoordinator
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : AppCompatActivity() {
    @Inject
    lateinit var prefsRepo: PreferencesRepository

    @Inject
    lateinit var privilegeCoordinator: PrivilegeCoordinator

    @OptIn(ExperimentalMaterial3WindowSizeClassApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        setContent {
            val windowSizeClass = calculateWindowSizeClass(this)
            val isExpanded = windowSizeClass.widthSizeClass != WindowWidthSizeClass.Compact
            SuperAppShell(
                prefsRepo = prefsRepo,
                privilegeCoordinator = privilegeCoordinator,
                isExpanded = isExpanded,
            )
        }
    }
}
