package com.seclab.wrtpower

import com.jcraft.jsch.ChannelExec
import com.jcraft.jsch.JSch
import com.jcraft.jsch.Session
import java.io.ByteArrayOutputStream

object RouterSsh {

    enum class PoweroffMode(val id: String, val command: String, val confirmHint: String) {
        /**
         * 适用于 GL.iNet / OpenWrt 硬路由（如 MediaTek Filogic 等无硬件断电电路的设备）：
         * 1. 安全停掉硬件看门狗（如 mtk-wdt），防止停机后超时被强制复位重启
         * 2. sync 并将 /overlay 切为只读，避免拔电损伤闪存文件系统
         * 3. halt -f 绕过 procd 直接停机，不触发固件伪断电重启
         */
        HARD_ROUTER(
            id = "hard_router",
            command = "ubus call system watchdog '{\"magicclose\":true}' >/dev/null 2>&1; " +
                "ubus call system watchdog '{\"stop\":true}' >/dev/null 2>&1; " +
                "sync; mount -o remount,ro /overlay >/dev/null 2>&1; sync; /sbin/halt -f",
            confirmHint = "完成后路由器停止运行、闪存已设为只读，可以放心拔电。",
        ),

        /**
         * 适用于支持 ACPI / 硬件真断电的 x86 / ARM 软路由或标准 Linux 设备。
         */
        STANDARD(
            id = "standard",
            command = "sync; /sbin/poweroff",
            confirmHint = "将执行标准关机（sync; poweroff），关机后无法远程开机。",
        );

        companion object {
            fun fromId(id: String?): PoweroffMode =
                entries.firstOrNull { it.id == id } ?: HARD_ROUTER
        }
    }

    enum class Action(val label: String) {
        REBOOT("重启"),
        POWEROFF("关机"),
    }

    private fun open(host: String, port: Int, user: String, password: String): Session {
        val session = JSch().getSession(user, host, port).apply {
            setPassword(password)
            setConfig("StrictHostKeyChecking", "no")
            setConfig("PreferredAuthentications", "password,keyboard-interactive")
            timeout = 8000
        }
        session.connect(8000)
        return session
    }

    /** 执行命令，返回 (exitStatus, 输出)。exitStatus = -1 表示连接在返回前已断开。 */
    private fun exec(session: Session, command: String, waitMs: Long): Pair<Int, String> {
        val channel = session.openChannel("exec") as ChannelExec
        val out = ByteArrayOutputStream()
        channel.setCommand(command)
        channel.outputStream = out
        channel.setErrStream(out)
        channel.connect(5000)
        val deadline = System.currentTimeMillis() + waitMs
        while (!channel.isClosed && System.currentTimeMillis() < deadline) Thread.sleep(100)
        val status = channel.exitStatus
        channel.disconnect()
        return status to out.toString(Charsets.UTF_8.name()).trim()
    }

    /** 登录测试，成功返回路由器主机名。阻塞调用。 */
    fun login(host: String, port: Int, user: String, password: String): String {
        val session = open(host, port, user, password)
        try {
            val (status, output) = exec(session, "uname -n", 5000)
            if (status != 0) throw IllegalStateException("命令执行失败($status): $output")
            return output
        } finally {
            session.disconnect()
        }
    }

    /** 发送重启/关机。阻塞调用，失败抛异常。 */
    fun run(
        host: String,
        port: Int,
        user: String,
        password: String,
        action: Action,
        poweroffMode: PoweroffMode = PoweroffMode.HARD_ROUTER,
    ) {
        val command = when (action) {
            // OpenWrt 的 reboot 会通知 procd 并立即返回；不能放到后台 (&)，否则 dropbear 断开时会杀掉它
            Action.REBOOT -> "/sbin/reboot"
            Action.POWEROFF -> poweroffMode.command
        }
        val session = open(host, port, user, password)
        try {
            val (status, output) = exec(session, command, 4000)
            // 0 = 成功；-1 = 路由器已开始重启/关机，连接被断开，也视为成功
            if (status != 0 && status != -1) {
                throw IllegalStateException("命令返回 $status: $output")
            }
        } finally {
            session.disconnect()
        }
    }
}
