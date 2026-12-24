@file:OptIn(InternalComposeUiApi::class)

package com.melanoxy.noteelus.app

import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.platform.PlatformInsets
import androidx.compose.ui.platform.PlatformWindowInsets
import androidx.compose.ui.platform.PlatformWindowInsetsProviderNode

// A phone with its keyboard up, as Android and iOS report it. The scene is 800 by 600: the room
// left between the two is what the dialog has
internal data class PhoneWithKeyboard(
    val statusBarHeight: Int,
    val keyboardHeight: Int
) : ModifierNodeElement<PhoneWithKeyboardNode>() {
    override fun create() = PhoneWithKeyboardNode(statusBarHeight, keyboardHeight)
    override fun update(node: PhoneWithKeyboardNode) {}
}

internal class PhoneWithKeyboardNode(
    private val statusBarHeight: Int,
    private val keyboardHeight: Int
) : PlatformWindowInsetsProviderNode() {
    override fun calculatePlatformInsets(windowInsets: PlatformWindowInsets) = object : PlatformWindowInsets {
        override val statusBars = PlatformInsets(top = statusBarHeight)
        override val systemBars = statusBars
        override val ime = PlatformInsets(bottom = keyboardHeight)
    }
}
