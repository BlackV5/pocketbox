package com.pocketbox.core.designsystem

import androidx.compose.runtime.Composable

/**
 * 系统返回键：Android 上接管返回，桌面端没有物理返回键，因此是空实现。
 * 有它面板才能用返回键关闭，而不是把整个应用退出。
 */
@Composable
expect fun PlatformBackHandler(enabled: Boolean, onBack: () -> Unit)
