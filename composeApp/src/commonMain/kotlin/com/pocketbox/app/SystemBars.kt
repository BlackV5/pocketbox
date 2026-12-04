package com.pocketbox.app

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/**
 * 让状态栏 / 导航栏图标颜色跟随应用主题，而不是跟随系统主题。
 * 用户可以在设置里强制深色，此时系统仍是浅色模式，需要显式改图标颜色。
 *
 * [pageColor] 同时写到窗口底色上：Activity 声明了 configChanges=uiMode，
 * 主题不会重建窗口，窗口底色会一直停在 values/ 或 values-night/ 里取到的那一份，
 * 深色下出现白色闪底（换页、输入法弹出时最明显）。
 */
@Composable
expect fun ApplySystemBars(darkTheme: Boolean, pageColor: Color)
