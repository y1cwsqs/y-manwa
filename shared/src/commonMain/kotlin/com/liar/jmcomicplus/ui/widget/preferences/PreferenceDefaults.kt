package com.liar.jmcomicplus.ui.widget.preferences

import androidx.compose.material3.LocalTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.sp

object PreferenceDefaults {

    val TitleFontStyle: TextStyle
        @Composable
        get() = LocalTextStyle.current.copy(
            fontSize = 16.sp,
            fontWeight = FontWeight.Medium,
            lineHeight = 18.sp
        )

    val SubtitleFontStyle: TextStyle
        @Composable
        get() = LocalTextStyle.current.copy(
            fontSize = 12.sp,
            textAlign = TextAlign.Start,
            fontWeight = FontWeight.Normal,
            lineHeight = 14.sp
        )

    val TitleFontStyleCenteredSmall: TextStyle
        @Composable
        get() = LocalTextStyle.current.copy(
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            lineHeight = 16.sp,
            textAlign = TextAlign.Center
        )
}
