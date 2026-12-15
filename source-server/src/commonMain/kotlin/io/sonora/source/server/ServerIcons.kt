package io.sonora.source.server

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

internal val HomeIcon: ImageVector by lazy {
    ImageVector.Builder("Home", 24.dp, 24.dp, 960f, 960f, autoMirror = false)
        .addGroup(translationY = 960f)
        .addPath(addPathNodes(P_HOME), fill = SolidColor(Color.Black))
        .clearGroup()
        .build()
}

internal val WifiIcon: ImageVector by lazy {
    ImageVector.Builder("Wifi", 24.dp, 24.dp, 960f, 960f, autoMirror = false)
        .addGroup(translationY = 960f)
        .addPath(addPathNodes(P_WIFI), fill = SolidColor(Color.Black))
        .clearGroup()
        .build()
}

private const val P_WIFI =
    "M480-120q-42 0-71-29t-29-71q0-42 29-71t71-29q42 0 71 29t29 71q0 42-29 71t-71 29ZM254-346l-84-86q59-59 138.5-93.5T480-560q92 0 171.5 35T790-430l-84 84q-44-44-102-69t-124-25q-66 0-124 25t-102 69ZM84-516 0-600q92-94 215-147t265-53q142 0 265 53t215 147l-84 84q-77-77-178.5-120.5T480-680q-116 0-217.5 43.5T84-516Z"

private const val P_HOME =
    "M240-200h120v-200q0-17 11.5-28.5T400-440h160q17 0 28.5 11.5T600-400v200h120v-360L480-740 240-560v360Zm-80 0v-360q0-19 8.5-36t23.5-28l240-180q21-16 48-16t48 16l240 180q15 11 23.5 28t8.5 36v360q0 33-23.5 56.5T720-120H560q-17 0-28.5-11.5T520-160v-200h-80v200q0 17-11.5 28.5T400-120H240q-33 0-56.5-23.5T160-200Zm320-270Z"
