package com.pocketbox.app

import android.os.Build
import android.os.Bundle
import android.view.Display
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.pocketbox.core.data.platform.AndroidPlatformContext

class MainActivity : ComponentActivity() {

    /** 目标刷新率，0 表示没取到（保持系统默认）。 */
    private var targetRate = 0f

    override fun onCreate(savedInstanceState: Bundle?) {
        AndroidPlatformContext.install(applicationContext)
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        bindMaxRefreshRate()
        setContent { App() }
    }

    /**
     * 回到前台、分屏切换之后系统会把窗口的帧率提示重置成默认值，
     * 每次拿回焦点重新声明一次，避免用一阵子又掉回 60Hz。
     */
    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) applyFrameRate()
    }

    /**
     * 把窗口钉在「同分辨率下的最高刷新率」上。
     *
     * 只设 `preferredDisplayModeId` 是不够的：显示模式管的是"这块屏按 120Hz 扫描"，
     * 而每个窗口还有一个"我打算以多少帧提交"的请求，不声明时系统按 60 算，
     * 于是刷新率读数与实际合成节奏都停在 60。这里三个层次一起声明：
     * 显示模式、窗口偏好、以及 Android 15 起的 View 帧率请求。
     */
    private fun bindMaxRefreshRate() {
        val win = window ?: return
        val dsp: Display = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            display ?: return
        } else {
            @Suppress("DEPRECATION")
            win.windowManager.defaultDisplay ?: return
        }

        val current = dsp.mode ?: return
        // 只在同分辨率里挑：换到另一种分辨率会闪一下黑屏，还可能改变排版取样
        val best = dsp.supportedModes
            .asSequence()
            .filter {
                it.physicalWidth == current.physicalWidth && it.physicalHeight == current.physicalHeight
            }
            .maxByOrNull { it.refreshRate } ?: return

        targetRate = best.refreshRate

        if (best.refreshRate > current.refreshRate + 0.1f) {
            win.attributes = win.attributes.apply {
                preferredDisplayModeId = best.modeId
                @Suppress("DEPRECATION")
                preferredRefreshRate = best.refreshRate
            }
        }
        applyFrameRate()
    }

    /** Android 15 起系统按"应用请求的帧率"调度，不声明就一直按 60 走。 */
    private fun applyFrameRate() {
        val rate = targetRate
        if (rate <= 0f) return
        if (Build.VERSION.SDK_INT >= 35) {
            window?.decorView?.setRequestedFrameRate(rate)
        }
    }
}
