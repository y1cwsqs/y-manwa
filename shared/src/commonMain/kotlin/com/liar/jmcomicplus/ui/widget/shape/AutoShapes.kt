package com.liar.jmcomicplus.ui.widget.shape

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp

@Composable
fun AutoCircleShape(): Shape = CircleShape

@Composable
fun AutoCornersShape(corner: CornerSize): Shape = RoundedCornerShape(corner)

@Composable
fun AutoCornersShape(size: Dp): Shape = AutoCornersShape(CornerSize(size))
