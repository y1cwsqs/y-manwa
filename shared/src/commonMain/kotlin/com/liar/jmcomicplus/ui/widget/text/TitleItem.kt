package com.liar.jmcomicplus.ui.widget.text

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.liar.jmcomicplus.ui.widget.IconShapeContainer
import com.liar.jmcomicplus.ui.widget.IconShapeDefaults
import com.liar.jmcomicplus.ui.widget.preferences.PreferenceDefaults

@Composable
fun TitleItem(
    icon: ImageVector? = null,
    text: String,
    modifier: Modifier = Modifier.padding(16.dp),
    subtitle: String? = null,
    iconEndPadding: Dp = 8.dp,
    endContent: (@Composable RowScope.() -> Unit)? = null,
    iconContainerColor: Color = IconShapeDefaults.containerColor,
    iconContentColor: Color = IconShapeDefaults.contentColor,
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically
    ) {
        icon?.let { icon ->
            IconShapeContainer(
                content = {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = LocalContentColor.current
                    )
                },
                containerColor = iconContainerColor,
                contentColor = iconContentColor
            )
            Spacer(Modifier.width(iconEndPadding))
        }
        Column(modifier = Modifier.weight(1f, endContent != null)) {
            Text(
                text = text,
                style = PreferenceDefaults.TitleFontStyle
            )
            subtitle?.let {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = it,
                    fontSize = 12.sp,
                    textAlign = TextAlign.Start,
                    fontWeight = FontWeight.Normal,
                    lineHeight = 14.sp,
                    color = LocalContentColor.current.copy(alpha = 0.5f)
                )
            }
        }
        endContent?.let {
            Spacer(Modifier.width(8.dp))
            it()
        }
    }
}
