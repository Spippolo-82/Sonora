package io.ymusic.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import io.sonora.core.design.HomeSectionSlot
import io.sonora.core.design.SettingsSectionSlot
import io.sonora.core.design.collectSlots

/** The podcasts feature's Library tab. */
internal const val PODCASTS_TAB = "podcasts"

/** The podcasts feature's Home shelf of the latest episodes. */
internal const val PODCAST_LATEST_SECTION = "podcasts.latest"

/** The Connect feature's page, shown as the Devices section. */
internal const val CONNECT_PAGE = "connect"

/** The feature's page [id]; null while no feature offers it. */
@Composable
internal fun featurePage(graph: AppGraph, id: String): SettingsSectionSlot? =
    graph.core.uiExtensions.collectSlots<SettingsSectionSlot>().value.firstOrNull { it.id == id }

/** The feature's Home section [id]; nothing while no feature offers it. */
@Composable
internal fun FeatureHomeSection(graph: AppGraph, id: String) {
    val sections by graph.core.uiExtensions.collectSlots<HomeSectionSlot>()
    sections.firstOrNull { it.id == id }?.Content()
}
