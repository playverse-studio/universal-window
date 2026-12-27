package io.github.playverse.window.client

import icyllis.modernui.R
import icyllis.modernui.resources.AssetManager
import icyllis.modernui.resources.ResourceId
import icyllis.modernui.resources.Resources
import icyllis.modernui.resources.ResourcesBuilder
import icyllis.modernui.resources.ResourcesLoader
import icyllis.modernui.util.ColorStateList

/** Puts the colors of a [Style] into the Material 3 theme of Modern UI, so that its own widgets use them. */
internal object MaterialTheme {

    private val OVERLAY = ResourceId.parse("$MOD_ID:style/overlay")

    private val COLORS = mapOf(
        R.attr.colorPrimary to "primary", R.attr.colorOnPrimary to "on_primary",
        R.attr.colorPrimaryContainer to "primary_container", R.attr.colorOnPrimaryContainer to "on_primary_container",
        R.attr.colorSecondary to "secondary", R.attr.colorOnSecondary to "on_secondary",
        R.attr.colorSecondaryContainer to "secondary_container", R.attr.colorOnSecondaryContainer to "on_secondary_container",
        R.attr.colorTertiary to "tertiary", R.attr.colorOnTertiary to "on_tertiary",
        R.attr.colorTertiaryContainer to "tertiary_container", R.attr.colorOnTertiaryContainer to "on_tertiary_container",
        R.attr.colorBackground to "surface", R.attr.colorOnBackground to "on_surface",
        R.attr.colorSurface to "surface", R.attr.colorOnSurface to "on_surface",
        R.attr.colorSurfaceVariant to "surface_variant", R.attr.colorOnSurfaceVariant to "on_surface_variant",
        R.attr.colorSurfaceContainerLowest to "surface_container_lowest", R.attr.colorSurfaceContainerLow to "surface_container_low",
        R.attr.colorSurfaceContainer to "surface_container", R.attr.colorSurfaceContainerHigh to "surface_container_high",
        R.attr.colorSurfaceContainerHighest to "surface_container_highest",
        R.attr.colorOutline to "outline", R.attr.colorOutlineVariant to "outline_variant",
        R.attr.colorError to "error", R.attr.colorOnError to "on_error",
        R.attr.colorErrorContainer to "error_container", R.attr.colorOnErrorContainer to "on_error_container",
        R.attr.colorControlNormal to "on_surface_variant", R.attr.colorControlActivated to "primary_container"
    )

    fun createAssets(style: Style): AssetManager {
        val builder = ResourcesBuilder(MOD_ID)
        val overlay = builder.newStyle(OVERLAY, null)
        for ((attribute, name) in COLORS) overlay.addColor(R.ns, attribute, style.color(name))
        fun addText(attribute: String, name: String) {
            val states = arrayOf(intArrayOf(-R.attr.state_enabled), intArrayOf())
            val colors = ColorStateList(states, intArrayOf(ColorStateList.modulateColor(style.color("on_surface"), 0.38f), style.color(name)))
            overlay.addColor(R.ns, attribute) { _, _ -> colors }
        }
        addText(R.attr.textColorPrimary, "on_surface")
        addText(R.attr.textColorSecondary, "on_surface_variant")
        addText(R.attr.textColorPrimaryDisableOnly, "on_surface")
        addText(R.attr.textColorHint, "on_surface_variant")
        addText(R.attr.textColorLink, "primary")
        overlay.addColor(R.ns, R.attr.textColorHighlight, ColorStateList.modulateColor(style.color("primary"), 0.4f))
        return AssetManager.Builder().addLoader(ResourcesLoader().also { it.addProvider(builder.build()) }).build()
    }

    fun apply(theme: Resources.Theme, style: Style) {
        theme.applyStyle(if (isDark(style.color("surface"))) R.style.Theme_Material3_Dark else R.style.Theme_Material3_Light, true)
        theme.applyStyle(OVERLAY, true)
    }

    private fun isDark(color: Int) = (color shr 16 and 0xFF) + (color shr 8 and 0xFF) + (color and 0xFF) < 384
}
