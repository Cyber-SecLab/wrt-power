package com.seclab.wrtpower

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.RadioGroup
import android.widget.TextView
import android.widget.Toast
import com.jcraft.jsch.JSchException
import kotlin.concurrent.thread

class MainActivity : Activity() {

    private data class Creds(
        val host: String,
        val port: Int,
        val user: String,
        val password: String,
        val poweroffMode: RouterSsh.PoweroffMode,
    )

    private lateinit var host: EditText
    private lateinit var port: EditText
    private lateinit var user: EditText
    private lateinit var password: EditText
    private lateinit var poweroffModeGroup: RadioGroup
    private lateinit var remember: CheckBox
    private lateinit var status: TextView
    private lateinit var loginPanel: View
    private lateinit var controlPanel: View
    private lateinit var btnLogout: View
    private lateinit var buttons: List<View>

    private val store by lazy { SecureStore(this) }

    /** 当前登录凭据；未勾选保存时只存在内存里。 */
    private var creds: Creds? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        host = findViewById(R.id.host)
        port = findViewById(R.id.port)
        user = findViewById(R.id.user)
        password = findViewById(R.id.password)
        poweroffModeGroup = findViewById(R.id.poweroffModeGroup)
        remember = findViewById(R.id.remember)
        status = findViewById(R.id.status)
        loginPanel = findViewById(R.id.loginPanel)
        controlPanel = findViewById(R.id.controlPanel)
        btnLogout = findViewById(R.id.btnLogout)
        val btnLogin = findViewById<Button>(R.id.btnLogin)
        val btnReboot = findViewById<Button>(R.id.btnReboot)
        val btnPoweroff = findViewById<Button>(R.id.btnPoweroff)
        buttons = listOf(btnLogin, btnReboot, btnPoweroff, btnLogout)

        val pkg = packageManager.getPackageInfo(packageName, 0)
        findViewById<TextView>(R.id.version).text = "版本 ${pkg.versionName} (${pkg.longVersionCode})"

        // 清除旧版本明文保存的数据
        getSharedPreferences("router", Context.MODE_PRIVATE).edit().clear().apply()

        creds = loadSaved()

        btnLogin.setOnClickListener { login() }
        btnReboot.setOnClickListener { confirm(RouterSsh.Action.REBOOT) }
        btnPoweroff.setOnClickListener { confirm(RouterSsh.Action.POWEROFF) }
        btnLogout.setOnClickListener { logout() }

        refreshPanels()
        if (savedInstanceState == null) handleShortcut(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleShortcut(intent)
    }

    private fun loadSaved(): Creds? {
        val h = store.get(K_HOST) ?: return null
        val u = store.get(K_USER) ?: return null
        val p = store.get(K_PASS) ?: return null
        val sshPort = store.get(K_PORT)?.toIntOrNull()?.takeIf { it in 1..65535 } ?: 22
        val mode = RouterSsh.PoweroffMode.fromId(store.get(K_MODE))
        return Creds(h, sshPort, u, p, mode)
    }

    private fun refreshPanels() {
        val ok = creds != null
        loginPanel.visibility = if (ok) View.GONE else View.VISIBLE
        controlPanel.visibility = if (ok) View.VISIBLE else View.GONE
        btnLogout.visibility = if (ok) View.VISIBLE else View.GONE
    }

    private fun handleShortcut(intent: Intent?) {
        val action = when (intent?.action) {
            ACTION_REBOOT -> RouterSsh.Action.REBOOT
            ACTION_POWEROFF -> RouterSsh.Action.POWEROFF
            else -> return
        }
        intent.action = Intent.ACTION_MAIN // 防止重复触发
        if (creds == null) {
            status.text = "请先登录路由器"
            return
        }
        confirm(action)
    }

    private fun selectedPoweroffMode(): RouterSsh.PoweroffMode =
        if (poweroffModeGroup.checkedRadioButtonId == R.id.modeStandard) {
            RouterSsh.PoweroffMode.STANDARD
        } else {
            RouterSsh.PoweroffMode.HARD_ROUTER
        }

    private fun login() {
        val h = host.text.toString().trim()
        val sshPort = port.text.toString().trim().ifEmpty { "22" }.toIntOrNull()
        val u = user.text.toString().trim()
        val p = password.text.toString()
        if (h.isEmpty() || u.isEmpty() || p.isEmpty()) {
            Toast.makeText(this, "请填写完整", Toast.LENGTH_SHORT).show()
            return
        }
        if (sshPort == null || sshPort !in 1..65535) {
            Toast.makeText(this, "SSH 端口需在 1–65535 之间", Toast.LENGTH_SHORT).show()
            port.requestFocus()
            return
        }
        val c = Creds(h, sshPort, u, p, selectedPoweroffMode())
        val save = remember.isChecked
        background("正在登录 ${c.host}:${c.port} …", { RouterSsh.login(c.host, c.port, c.user, c.password) }) {
            creds = c
            if (save) {
                store.put(K_HOST, c.host)
                store.put(K_PORT, c.port.toString())
                store.put(K_USER, c.user)
                store.put(K_PASS, c.password)
                store.put(K_MODE, c.poweroffMode.id)
            } else {
                store.clear()
            }
            password.setText("")
            refreshPanels()
            if (save) "登录成功，已加密保存" else "登录成功（未保存，退出 App 后需重新登录）"
        }
    }

    private fun logout() {
        AlertDialog.Builder(this)
            .setMessage("退出登录并删除已保存的配置和密码？")
            .setPositiveButton("退出") { _, _ ->
                store.clear()
                creds = null
                status.text = ""
                refreshPanels()
            }
            .setNegativeButton("取消", null)
            .show()
    }

    private fun confirm(action: RouterSsh.Action) {
        val c = creds ?: return
        val extra = if (action == RouterSsh.Action.POWEROFF) "\n\n${c.poweroffMode.confirmHint}" else ""
        val target = if (c.port == 22) c.host else "${c.host}:${c.port}"
        AlertDialog.Builder(this)
            .setTitle("确认${action.label}？")
            .setMessage("将对 $target 执行${action.label}。$extra")
            .setPositiveButton(action.label) { _, _ -> execute(c, action) }
            .setNegativeButton("取消", null)
            .show()
    }

    private fun execute(c: Creds, action: RouterSsh.Action) {
        background("正在发送${action.label}命令 …", {
            RouterSsh.run(c.host, c.port, c.user, c.password, action, c.poweroffMode)
        }) { "✅ 路由器正在${action.label}" }
    }

    /** 后台执行 work，成功后在 UI 线程调用 onSuccess 生成提示文字。 */
    private fun <T> background(busyText: String, work: () -> T, onSuccess: (T) -> String) {
        buttons.forEach { it.isEnabled = false }
        status.text = busyText
        thread {
            val result: Result<T> = runCatching(work)
            runOnUiThread {
                buttons.forEach { it.isEnabled = true }
                val msg = result.fold(onSuccess, ::describeError)
                status.text = msg
                Toast.makeText(this, msg, Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun describeError(e: Throwable): String {
        val msg = e.message.orEmpty()
        return when {
            e is JSchException && msg.contains("Auth", true) -> "❌ 用户名或密码错误"
            e is JSchException && (msg.contains("timeout", true) ||
                msg.contains("connect", true) || msg.contains("route", true)) ->
                "❌ 连接失败：请确认手机已连上路由器 WiFi 且端口正确\n($msg)"
            else -> "❌ 失败：${e.javaClass.simpleName}: $msg"
        }
    }

    companion object {
        const val ACTION_REBOOT = "com.seclab.wrtpower.REBOOT"
        const val ACTION_POWEROFF = "com.seclab.wrtpower.POWEROFF"
        private const val K_HOST = "host"
        private const val K_PORT = "port"
        private const val K_USER = "user"
        private const val K_PASS = "password"
        private const val K_MODE = "poweroff_mode"
    }
}
