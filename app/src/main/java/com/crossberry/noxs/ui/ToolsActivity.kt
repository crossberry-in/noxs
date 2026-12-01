/*
 * Noxs — original implementation.
 * Unified developer tools dashboard: one grid with every real Noxs tool
 * screen (files, packages, editor, processes, plugins, services, users,
 * storage, security, permission center, activity center, diagnostics,
 * emulator, terminal settings). Every tile launches existing, working
 * functionality — nothing here is simulated.
 */
package com.crossberry.noxs.ui

import android.content.Intent
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.crossberry.noxs.R
import com.crossberry.noxs.databinding.ActivityStackBinding

class ToolsActivity : AppCompatActivity() {

    private lateinit var binding: ActivityStackBinding

    private data class Tool(
        val titleRes: Int,
        val descRes: Int,
        val iconRes: Int,
        val tint: Long,
        val target: Class<*>
    )

    private val tools = listOf(
        Tool(R.string.nav_files, R.string.tools_files_desc, R.drawable.ic_nav_files, 0xFF20E879, FileBrowserActivity::class.java),
        Tool(R.string.nav_packages, R.string.tools_packages_desc, R.drawable.ic_nav_packages, 0xFF00BFA5, PackageManagerActivity::class.java),
        Tool(R.string.nav_editor, R.string.tools_editor_desc, R.drawable.ic_nav_editor, 0xFF3D8BFF, EditorActivity::class.java),
        Tool(R.string.nav_processes, R.string.tools_processes_desc, R.drawable.ic_nav_processes, 0xFFFF9A3D, ProcessManagerActivity::class.java),
        Tool(R.string.nav_plugins, R.string.tools_plugins_desc, R.drawable.ic_nav_plugins, 0xFF9B6BFF, PluginStoreActivity::class.java),
        Tool(R.string.nav_services, R.string.tools_services_desc, R.drawable.ic_nav_services, 0xFF16C6D6, ServiceManagerActivity::class.java),
        Tool(R.string.nav_env, R.string.tools_env_desc, R.drawable.ic_nav_env, 0xFFFF5B9D, EnvVarsActivity::class.java),
        Tool(R.string.nav_storage, R.string.tools_storage_desc, R.drawable.ic_nav_storage, 0xFF20E879, StorageActivity::class.java),
        Tool(R.string.nav_users, R.string.tools_users_desc, R.drawable.ic_nav_users, 0xFF00BFA5, UserManagerActivity::class.java),
        Tool(R.string.nav_security, R.string.tools_security_desc, R.drawable.ic_nav_security, 0xFFFF5252, SecurityActivity::class.java),
        Tool(R.string.settings_permission_title, R.string.settings_permission_desc, R.drawable.ic_nav_security, 0xFFFF9A3D, PermissionCenterActivity::class.java),
        Tool(R.string.nav_activity_center, R.string.tools_activity_desc, R.drawable.ic_nav_activity, 0xFF3D8BFF, ActivityCenterActivity::class.java),
        Tool(R.string.nav_diagnostics, R.string.tools_diagnostics_desc, R.drawable.ic_nav_diagnostics, 0xFF16C6D6, DiagnosticsActivity::class.java),
        Tool(R.string.nav_noxos, R.string.tools_noxos_desc, R.drawable.ic_nav_noxos, 0xFF9B6BFF, com.crossberry.noxs.emulator.EmulatorActivity::class.java),
        Tool(R.string.nav_mirror_account, R.string.tools_account_desc, R.drawable.ic_nav_users, 0xFFFF5B9D, NoxsMirrorAccountActivity::class.java),
        Tool(R.string.title_terminal, R.string.tools_terminal_settings_desc, R.drawable.ic_settings_keyboard, 0xFF20E879, TerminalSettingsActivity::class.java)
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityStackBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.screenTitle.text = getString(R.string.tools_title)
        binding.btnBack.setOnClickListener { finish() }

        // Edge-to-edge: never draw controls under the system bars.
        androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(binding.settingsRoot) { view, insets ->
            val bars = insets.getInsets(
                androidx.core.view.WindowInsetsCompat.Type.systemBars() or
                    androidx.core.view.WindowInsetsCompat.Type.displayCutout()
            )
            view.setPadding(0, bars.top, 0, bars.bottom)
            insets
        }

        binding.stack.addView(SettingsWidgets.sectionHeader(this, getString(R.string.tools_subtitle)))

        // Two-column tool grid.
        var index = 0
        while (index < tools.size) {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
                )
            }
            row.addView(toolTile(tools[index]))
            if (index + 1 < tools.size) row.addView(toolTile(tools[index + 1])) else row.addView(spacer())
            binding.stack.addView(row)
            index += 2
        }
    }

    private fun spacer(): View = View(this).apply {
        layoutParams = LinearLayout.LayoutParams(0, 0, 1f)
    }

    private fun toolTile(tool: Tool): View {
        val tile = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(12), dp(16), dp(12), dp(14))
            val shape = GradientDrawable().apply {
                cornerRadius = dp(16).toFloat()
                setColor(0xFF111519.toInt())
                setStroke(dp(1), 0xFF28312F.toInt())
            }
            background = RippleDrawable(
                android.content.res.ColorStateList.valueOf(0x2AFFFFFF), shape, null
            )
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = dp(8)
                bottomMargin = dp(8)
            }
            isClickable = true
            isFocusable = true
            contentDescription = getString(tool.titleRes)
        }

        // Colored icon badge.
        tile.addView(LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                cornerRadius = dp(12).toFloat()
                setColor(0xFF1A2025.toInt())
                setStroke(dp(1), 0xFF28312F.toInt())
            }
            val badge = LinearLayout.LayoutParams(dp(42), dp(42))
            layoutParams = badge
            addView(ImageView(this@ToolsActivity).apply {
                setImageResource(tool.iconRes)
                setColorFilter(tool.tint.toInt())
                val glyph = LinearLayout.LayoutParams(dp(22), dp(22))
                layoutParams = glyph
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            })
        })

        tile.addView(TextView(this).apply {
            text = getString(tool.titleRes)
            textSize = 13f
            setTextColor(0xFFE7EDF0.toInt())
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            maxLines = 1
            setPadding(0, dp(10), 0, 0)
        })

        tile.addView(TextView(this).apply {
            text = getString(tool.descRes)
            textSize = 11f
            setTextColor(0xFF89949D.toInt())
            gravity = Gravity.CENTER
            maxLines = 2
            setPadding(0, dp(3), 0, 0)
        })

        tile.setOnClickListener {
            startActivity(Intent(this, tool.target))
        }
        return tile
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()
}
