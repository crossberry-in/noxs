/*
 * Noxs — original implementation.
 * Home dashboard: NOXS LINUX branding, live network status, REAL system
 * overview (CPU/RAM/Storage from NoxsResources, architecture from the
 * device ABI, environment status from the environment manager), live
 * session cards driven by the process-wide session manager, and quick
 * actions wired to the existing screens.
 *
 * Nothing on this screen is fabricated: every value comes from the running
 * runtime, and cards degrade gracefully while the service boots.
 */
package com.crossberry.noxs.ui

import android.content.Context
import android.content.Intent
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.crossberry.noxs.NoxsApplication
import com.crossberry.noxs.R
import com.crossberry.noxs.databinding.ActivityWelcomeBinding
import com.crossberry.noxs.environments.model.EnvironmentStatus
import com.crossberry.noxs.runtime.NoxsResources
import com.crossberry.noxs.runtime.NoxsService
import com.crossberry.noxs.runtime.NoxsSessionManager
import com.crossberry.noxs.runtime.RuntimeHolder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class WelcomeActivity : AppCompatActivity() {

    private lateinit var binding: ActivityWelcomeBinding
    private var resourceProbe: NoxsResources? = null
    private var observedSessions: NoxsSessionManager? = null

    // Palette mirrors (kept literal-safe for programmatic views; values match
    // res/values/colors.xml).
    private val accent = 0xFF20E879.toInt()
    private val greenSecondary = 0xFF00BFA5.toInt()
    private val warning = 0xFFFFB74D.toInt()
    private val error = 0xFFFF5252.toInt()
    private val textPrimary = 0xFFE7EDF0.toInt()
    private val textDim = 0xFF89949D.toInt()
    private val panel = 0xFF111519.toInt()
    private val border = 0xFF28312F.toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityWelcomeBinding.inflate(layoutInflater)
        setContentView(binding.root)

        val app = application as NoxsApplication
        resourceProbe = NoxsResources(app.paths)
        NoxsService.start(this)

        binding.btnHeaderSettings.setOnClickListener {
            startActivity(Intent(this, SettingsActivity::class.java))
        }
        binding.btnCtaSetup.setOnClickListener { startActivity(Intent(this, SetupActivity::class.java)) }
        binding.btnNewSessionDash.setOnClickListener { newSessionFromDashboard(root = false) }

        // Quick actions — every tile opens its existing working screen.
        binding.qaTerminal.setOnClickListener { openTerminal(null) }
        binding.qaFiles.setOnClickListener { openTerminalOrFirstRun { startActivity(Intent(this, FileBrowserActivity::class.java)) } }
        binding.qaPackages.setOnClickListener { openTerminalOrFirstRun { startActivity(Intent(this, PackageManagerActivity::class.java)) } }
        binding.qaEditor.setOnClickListener { openTerminalOrFirstRun { startActivity(Intent(this, EditorActivity::class.java)) } }
        binding.qaProcesses.setOnClickListener { openTerminalOrFirstRun { startActivity(Intent(this, ProcessManagerActivity::class.java)) } }
        binding.qaPlugins.setOnClickListener { openTerminalOrFirstRun { startActivity(Intent(this, PluginStoreActivity::class.java)) } }
        binding.qaActivity.setOnClickListener { openTerminalOrFirstRun { startActivity(Intent(this, ActivityCenterActivity::class.java)) } }
        binding.qaDiagnostics.setOnClickListener { openTerminalOrFirstRun { startActivity(Intent(this, DiagnosticsActivity::class.java)) } }

        renderEnvironment(app)
        observeSessions()
        refreshNetworkStatus()

        // Compact system status ticker (same cadence as the terminal header).
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                while (true) {
                    refreshSystemUsage()
                    refreshNetworkStatus()
                    delay(5000)
                }
            }
        }
    }

    // ------------------------------------------------------- system overview

    private suspend fun refreshSystemUsage() {
        val r = resourceProbe ?: return
        // Real probe only — on failure keep the last honest values (never 0s
        // presented as fresh data).
        val usage = try {
            withContext(Dispatchers.IO) { r.currentUsage() }
        } catch (_: Throwable) {
            return
        }
        val cpu = "%.0f".format(usage.cpuPercent).toInt().coerceIn(0, 100)
        binding.meterCpu.progress = cpu
        binding.tvCpuValue.text = getString(R.string.status_cpu, cpu.toString())
        val memPct = if (usage.totalMemMb > 0) ((usage.memMb * 100) / usage.totalMemMb).toInt() else 0
        binding.meterMem.progress = memPct.coerceIn(0, 100)
        binding.tvMemValue.text = getString(R.string.dashboard_mem_value, usage.memMb, usage.totalMemMb)
        val storagePct = if (usage.storageWarnMb > 0) ((usage.storageUsedMb * 100) / usage.storageWarnMb).toInt() else 0
        binding.meterStorage.progress = storagePct.coerceIn(0, 100)
        binding.tvStorageValue.text =
            getString(R.string.dashboard_storage_value, usage.storageUsedMb, usage.storageWarnMb)
    }

    /** REAL network state from ConnectivityManager — no guessing. */
    private fun refreshNetworkStatus() {
        val online = try {
            val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            val caps = cm.getNetworkCapabilities(cm.activeNetwork)
            caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
        } catch (_: Throwable) {
            false
        }
        binding.networkDot.background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(if (online) accent else warning)
        }
        binding.networkLabel.text = getString(if (online) R.string.network_online else R.string.network_offline)
    }

    private fun renderEnvironment(app: NoxsApplication) {
        val list = app.environments.environments.value
        val ready = list.firstOrNull { it.status == EnvironmentStatus.READY || it.status == EnvironmentStatus.RUNNING }
        binding.chipArch.text = Build.SUPPORTED_ABIS.firstOrNull() ?: "unknown"
        if (ready != null) {
            binding.ctaSetup.visibility = View.GONE
            binding.tvEnvStatus.text = getString(
                R.string.dashboard_env_line, ready.displayName, ready.version, ready.architecture
            )
            val (label, color) = when (ready.status) {
                EnvironmentStatus.RUNNING -> getString(R.string.state_running) to accent
                EnvironmentStatus.READY -> getString(R.string.dashboard_env_status_ready) to greenSecondary
                else -> ready.status.name to textDim
            }
            binding.chipEnvStatus.text = label
            binding.chipEnvStatus.setTextColor(color)
        } else {
            binding.ctaSetup.visibility = View.VISIBLE
            binding.tvEnvStatus.text = getString(R.string.dashboard_env_not_installed)
            binding.chipEnvStatus.text = EnvironmentStatus.NOT_INSTALLED.name
            binding.chipEnvStatus.setTextColor(textDim)
        }
    }

    // -------------------------------------------------------------- sessions

    private fun observeSessions() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                // The session manager appears once the service runtime boots;
                // retry briefly instead of failing the dashboard.
                var tries = 0
                while (RuntimeHolder.sessions == null && tries < 20) {
                    delay(250); tries++
                }
                val mgr = RuntimeHolder.sessions ?: return@repeatOnLifecycle
                if (observedSessions == null) {
                    observedSessions = mgr
                    mgr.sessions.collect { renderSessions(it) }
                }
            }
        }
    }

    private fun renderSessions(list: List<NoxsSessionManager.Entry>) {
        binding.sessionsContainer.removeAllViews()
        binding.tvSessionsEmpty.visibility = if (list.isEmpty()) View.VISIBLE else View.GONE
        list.forEach { entry -> binding.sessionsContainer.addView(sessionCard(entry)) }
    }

    /** One live session card: label, ROOT badge, real running/exited state. */
    private fun sessionCard(entry: NoxsSessionManager.Entry): View {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), dp(12), dp(16), dp(12))
            val shape = GradientDrawable().apply {
                cornerRadius = dp(16).toFloat()
                setColor(panel)
                setStroke(dp(1), border)
            }
            background = RippleDrawable(
                android.content.res.ColorStateList.valueOf(0x2AFFFFFF), shape, null
            )
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(8) }
            isClickable = true
            isFocusable = true
        }

        val dot = View(this).apply {
            val running = entry.session.isRunning
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setSize(dp(10), dp(10))
                setColor(
                    when {
                        running -> accent
                        entry.session.exitCode == 0 -> warning
                        else -> error
                    }
                )
            }
            layoutParams = LinearLayout.LayoutParams(dp(10), dp(10)).apply { gravity = Gravity.CENTER_VERTICAL }
            contentDescription = getString(
                if (running) R.string.dashboard_session_status_running
                else R.string.dashboard_session_status_exited_fmt,
                entry.session.exitCode
            )
        }
        card.addView(dot)

        val nameCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = dp(12)
            }
        }
        nameCol.addView(TextView(this).apply {
            text = entry.label
            typeface = Typeface.MONOSPACE
            textSize = 14f
            setTextColor(textPrimary)
        })
        nameCol.addView(TextView(this).apply {
            val statusText = if (entry.session.isRunning) {
                getString(R.string.dashboard_session_status_running)
            } else {
                getString(R.string.dashboard_session_status_exited_fmt, entry.session.exitCode)
            }
            text = statusText +
                (if (entry.loginAsRoot) " · " + getString(R.string.session_root_badge) else "") +
                " · " + getString(R.string.dashboard_session_hint)
            textSize = 11f
            setTextColor(textDim)
            maxLines = 1
        })
        card.addView(nameCol)

        if (entry.loginAsRoot) {
            card.addView(TextView(this).apply {
                text = " ⌗ " + getString(R.string.session_root_badge)
                typeface = Typeface.MONOSPACE
                textSize = 12f
                setTextColor(warning)
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            })
        }

        card.addView(ImageView(this).apply {
            setImageResource(R.drawable.ic_nav_terminal)
            setColorFilter(accent)
            layoutParams = LinearLayout.LayoutParams(dp(20), dp(20)).apply { gravity = Gravity.CENTER_VERTICAL }
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        })

        card.setOnClickListener { openTerminal(entry.label) }
        card.setOnLongClickListener {
            showSessionCardMenu(card, entry)
            true
        }
        return card
    }

    private fun showSessionCardMenu(anchor: View, entry: NoxsSessionManager.Entry) {
        val popup = android.widget.PopupMenu(this, anchor)
        popup.menu.add(0, 1, 0, getString(R.string.dashboard_session_open))
        popup.menu.add(0, 2, 1, getString(R.string.dashboard_session_close))
        popup.setOnMenuItemClickListener { item ->
            when (item.itemId) {
                1 -> openTerminal(entry.label)
                2 -> confirmCloseSession(entry)
            }
            true
        }
        popup.show()
    }

    private fun confirmCloseSession(entry: NoxsSessionManager.Entry) {
        androidx.appcompat.app.AlertDialog.Builder(this)
            .setTitle(R.string.dashboard_session_close)
            .setMessage(getString(R.string.session_close_confirm_msg, entry.label))
            .setPositiveButton(R.string.action_confirm) { _, _ ->
                RuntimeHolder.sessions?.closeSession(entry)
            }
            .setNegativeButton(R.string.action_cancel, null)
            .show()
    }

    /** + New session: opens the terminal; the existing auto-create path makes
     *  the new shell when no session is alive yet, EXTRA forces one otherwise. */
    private fun newSessionFromDashboard(root: Boolean) {
        val mgr = RuntimeHolder.sessions
        if (mgr == null || mgr.sessions.value.isEmpty()) {
            openTerminal(null)
            return
        }
        val quota = try { resourceProbe?.load()?.maxSessions ?: 8 } catch (_: Throwable) { 8 }
        if (mgr.sessions.value.size >= quota) {
            Toast.makeText(this, getString(R.string.dashboard_session_quota, quota), Toast.LENGTH_SHORT).show()
            return
        }
        openTerminal(if (root) null else NEW_SESSION)
    }

    private fun openTerminal(focusLabel: String?) {
        NoxsService.start(this)
        if (permissionOnboardingPending()) {
            startActivity(
                Intent(this, PermissionCenterActivity::class.java)
                    .putExtra(PermissionCenterActivity.EXTRA_FIRST_RUN, true)
            )
            return
        }
        val intent = Intent(this, TerminalActivity::class.java)
        when (focusLabel) {
            NEW_SESSION -> intent.putExtra(TerminalActivity.EXTRA_NEW_SESSION, true)
            null -> {}
            else -> intent.putExtra(TerminalActivity.EXTRA_FOCUS_SESSION, focusLabel)
        }
        startActivity(intent)
    }

    /**
     * First-launch flow (Noxs API spec §9, preserved): Permission Center ->
     * verify -> Noxs Home. Runs exactly once; afterwards the action runs
     * directly. Every runtime-backed tile funnels through this guard.
     */
    private fun openTerminalOrFirstRun(action: () -> Unit) {
        NoxsService.start(this)
        if (permissionOnboardingPending()) {
            startActivity(
                Intent(this, PermissionCenterActivity::class.java)
                    .putExtra(PermissionCenterActivity.EXTRA_FIRST_RUN, true)
            )
            return
        }
        action()
    }

    private fun permissionOnboardingPending(): Boolean {
        val prefs = getSharedPreferences("noxs_settings", MODE_PRIVATE)
        if (prefs.getBoolean("permission_onboarding_done", false)) return false
        prefs.edit().putBoolean("permission_onboarding_done", true).apply()
        return true
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    private companion object {
        const val NEW_SESSION = "__new__"
    }
}
