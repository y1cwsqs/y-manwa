package com.liar.jmcomicplus

import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import javax.imageio.ImageIO

object DesktopMain {

    @JvmStatic
    fun main(args: Array<String>) = application {
        Window(
            onCloseRequest = ::exitApplication,
            title = "Y生漫画",
            state = rememberWindowState(size = DpSize(1120.dp, 780.dp)),
            icon = loadWindowIcon(),
        ) {
            App()
        }
    }

    private fun loadWindowIcon(): Painter? =
        runCatching {
            ImageIO.read(DesktopMain::class.java.getResourceAsStream("/icon.png"))
                ?.toComposeImageBitmap()
                ?.let(::BitmapPainter)
        }.getOrNull()
}
