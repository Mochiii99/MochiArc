package com.mochiarc.app.ui.icons

import androidx.compose.foundation.Image
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.unit.Dp
import com.mochiarc.app.R
import com.mochiarc.app.ui.theme.Spacing

/** MochiArc brand mark: archive box with orange lid and the letter M. */
object MochiLogo {
    @Composable
    fun vector(): ImageVector = ImageVector.Builder(
        name = "mochiarc_logo",
        defaultWidth = Spacing.logo,
        defaultHeight = Spacing.logo,
        viewportWidth = 512f,
        viewportHeight = 512f,
    ).apply {
        val background = SolidColor(colorResource(R.color.brand_background))
        val lid = SolidColor(colorResource(R.color.brand_lid))
        val body = SolidColor(colorResource(R.color.brand_body))
        path(fill = background) {
            moveTo(112f, 0f)
            lineTo(400f, 0f)
            curveTo(458.1f, 0f, 512f, 53.9f, 512f, 112f)
            lineTo(512f, 400f)
            curveTo(512f, 458.1f, 458.1f, 512f, 400f, 512f)
            lineTo(112f, 512f)
            curveTo(53.9f, 512f, 0f, 458.1f, 0f, 400f)
            lineTo(0f, 112f)
            curveTo(0f, 53.9f, 53.9f, 0f, 112f, 0f)
            close()
        }
        path(fill = lid) {
            moveTo(108f, 112f)
            lineTo(404f, 112f)
            curveTo(410.6f, 112f, 416f, 117.4f, 416f, 124f)
            lineTo(416f, 172f)
            curveTo(416f, 178.6f, 410.6f, 184f, 404f, 184f)
            lineTo(108f, 184f)
            curveTo(101.4f, 184f, 96f, 178.6f, 96f, 172f)
            lineTo(96f, 124f)
            curveTo(96f, 117.4f, 101.4f, 112f, 108f, 112f)
            close()
        }
        path(fill = body) {
            moveTo(120f, 204f)
            lineTo(392f, 204f)
            lineTo(392f, 388f)
            curveTo(392f, 394.6f, 386.6f, 400f, 380f, 400f)
            lineTo(132f, 400f)
            curveTo(125.4f, 400f, 120f, 394.6f, 120f, 388f)
            close()
        }
        path(fill = background) {
            moveTo(176f, 352f)
            lineTo(176f, 248f)
            lineTo(212f, 248f)
            lineTo(256f, 296f)
            lineTo(300f, 248f)
            lineTo(336f, 248f)
            lineTo(336f, 352f)
            lineTo(300f, 352f)
            lineTo(300f, 300f)
            lineTo(256f, 348f)
            lineTo(212f, 300f)
            lineTo(212f, 352f)
            close()
        }
    }.build()
}

@Composable
fun MochiLogoImage(
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
    tint: Color? = null,
) {
    Image(
        painter = rememberVectorPainter(MochiLogo.vector()),
        contentDescription = contentDescription,
        modifier = modifier,
        colorFilter = tint?.let { ColorFilter.tint(it) },
    )
}
