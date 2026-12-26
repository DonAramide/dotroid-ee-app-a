package com.dotroid.ee.integrationlab

import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.NavHostFragment
import androidx.navigation.ui.setupWithNavController
import android.widget.Toast
import com.dotroid.ee.integrationlab.common.LabNavigator
import com.dotroid.ee.integrationlab.databinding.ActivityMainBinding
import com.dotroid.ee.integrationlab.ipc.GatewayHost
import com.dotroid.ee.integrationlab.storage.StorageHost
import kotlinx.coroutines.launch

class MainActivity : AppCompatActivity(), LabNavigator {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)
        val navHost = supportFragmentManager.findFragmentById(R.id.nav_host) as NavHostFragment
        val navController = navHost.navController
        binding.toolbar.setupWithNavController(navController)
        navigator = { destination ->
            if (navController.currentDestination?.id != destination) {
                navController.navigate(destination)
            }
        }
        lifecycleScope.launch {
            (application as StorageHost).preferences.theme.collect { theme ->
                val mode = when (theme) {
                    "DARK" -> AppCompatDelegate.MODE_NIGHT_YES
                    "LIGHT" -> AppCompatDelegate.MODE_NIGHT_NO
                    else -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
                }
                if (AppCompatDelegate.getDefaultNightMode() != mode) {
                    AppCompatDelegate.setDefaultNightMode(mode)
                }
            }
        }
    }

    private var navigator: (Int) -> Unit = {}

    override fun onResume() {
        super.onResume()
        lifecycleScope.launch {
            val result = (application as GatewayHost).gateway.recoverProductUiResult() ?: return@launch
            Toast.makeText(this@MainActivity, result.message, Toast.LENGTH_LONG).show()
        }
    }

    override fun openSettings() = navigator(R.id.settingsFragment)
    override fun openPay() = navigator(R.id.payFragment)
    override fun openBalance() = navigator(R.id.balanceFragment)
    override fun openRecovery() = navigator(R.id.recoveryFragment)
    override fun openUpdates() = navigator(R.id.updatesFragment)
    override fun openExplorer() = navigator(R.id.explorerFragment)
    override fun openRunner() = navigator(R.id.runnerFragment)
    override fun openSecurity() = navigator(R.id.securityFragment)
    override fun openReports() = navigator(R.id.reportsFragment)
    override fun openDiagnostics() = navigator(R.id.diagnosticsFragment)
    override fun openEntry() = navigator(R.id.entryFragment)
    override fun openGuide() = navigator(R.id.guideFragment)
    override fun openReconciliation() = navigator(R.id.reconciliationFragment)
}
