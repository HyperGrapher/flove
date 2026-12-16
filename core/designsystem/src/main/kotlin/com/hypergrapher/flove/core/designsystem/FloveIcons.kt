package com.hypergrapher.flove.core.designsystem

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Favorite
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Timeline
import androidx.compose.ui.graphics.vector.ImageVector

/** Icons used by the shell. Material approximations in M00; M01 replaces them with the Lucide set. */
object FloveIcons {
    val Home: ImageVector get() = Icons.Outlined.Home
    val Explore: ImageVector get() = Icons.Outlined.Explore
    val Feed: ImageVector get() = Icons.Outlined.Timeline
    val Memories: ImageVector get() = Icons.Outlined.AutoStories
    val Us: ImageVector get() = Icons.Outlined.Favorite
}
