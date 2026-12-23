/**
 * Vegas desktop: paints the Windows 11 title bar with the window's background colour. Windows 10
 * and other systems ignore it and keep their own title bar.
 * Licensed under GPL-3.0
 */

package dev.alextorres.vegas.desktop.system

import com.sun.jna.Native
import com.sun.jna.Pointer
import com.sun.jna.platform.win32.WinDef.HWND
import com.sun.jna.ptr.IntByReference
import com.sun.jna.win32.StdCallLibrary

object TitleBar {
    private const val DARK_MODE = 20
    private const val CAPTION_COLOR = 35

    @Suppress("FunctionName")
    private interface Dwm : StdCallLibrary {
        fun DwmSetWindowAttribute(window: HWND, attribute: Int, value: IntByReference, size: Int): Int
    }

    private val dwm: Dwm? by lazy {
        if (System.getProperty("os.name").startsWith("Windows")) runCatching { Native.load("dwmapi", Dwm::class.java) }.getOrNull() else null
    }

    fun paint(windowHandle: Long, argb: Int) {
        val api = dwm ?: return
        runCatching {
            val window = HWND(Pointer(windowHandle))
            api.DwmSetWindowAttribute(window, DARK_MODE, IntByReference(1), Int.SIZE_BYTES)
            api.DwmSetWindowAttribute(window, CAPTION_COLOR, IntByReference(colorRef(argb)), Int.SIZE_BYTES)
        }
    }

    /** Windows wants 0x00BBGGRR. */
    internal fun colorRef(argb: Int): Int = (argb and 0xFF shl 16) or (argb and 0xFF00) or (argb shr 16 and 0xFF)
}
