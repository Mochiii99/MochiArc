package com.mochiarc.app.ui.icons

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import com.mochiarc.app.R
import com.mochiarc.app.ui.theme.Spacing

/** Custom 24dp icon family: 2dp stroke, round caps and joins, vector drawables in res/drawable. */
object AppIcons {
    @DrawableRes val Archive = R.drawable.ic_archive
    @DrawableRes val ArchivePlus = R.drawable.ic_archive_plus
    @DrawableRes val Folder = R.drawable.ic_folder
    @DrawableRes val File = R.drawable.ic_file
    @DrawableRes val Lock = R.drawable.ic_lock
    @DrawableRes val Layers = R.drawable.ic_layers
    @DrawableRes val Shield = R.drawable.ic_shield
    @DrawableRes val Play = R.drawable.ic_play
    @DrawableRes val Pause = R.drawable.ic_pause
    @DrawableRes val Check = R.drawable.ic_check
    @DrawableRes val Close = R.drawable.ic_close
    @DrawableRes val Refresh = R.drawable.ic_refresh
    @DrawableRes val Share = R.drawable.ic_share
    @DrawableRes val Download = R.drawable.ic_download
    @DrawableRes val Link = R.drawable.ic_link
    @DrawableRes val Settings = R.drawable.ic_settings
    @DrawableRes val Info = R.drawable.ic_info
    @DrawableRes val Search = R.drawable.ic_search
    @DrawableRes val Trash = R.drawable.ic_trash
}

/** Renders a stroke icon tinted with the local content color. */
@Composable
fun AppIcon(
    @DrawableRes resId: Int,
    contentDescription: String? = null,
    modifier: Modifier = Modifier,
    tint: Color = LocalContentColor.current,
    size: Dp = Spacing.icon,
) {
    Image(
        painter = painterResource(resId),
        contentDescription = contentDescription,
        modifier = modifier.size(size),
        colorFilter = ColorFilter.tint(tint),
    )
}
