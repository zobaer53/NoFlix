package com.zobaer53.zedmovies.ui.settings.component

import androidx.annotation.DrawableRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.zobaer53.zedmovies.ui.designsystem.component.zedMoviesCircularProgressIndicator
import com.zobaer53.zedmovies.ui.designsystem.component.zedMoviesIcon
import com.zobaer53.zedmovies.ui.designsystem.theme.zedMoviesTheme

/** Card surfaces are semi-opaque so the app-wide background image shows around and through. */
private const val CardAlpha = 0.82f
private val IconContainerSize = 40.dp
private val IconSize = 22.dp

/** A titled group of settings on a rounded, semi-opaque card. */
@Composable
fun SettingsSection(
    title: String,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            modifier = Modifier.padding(
                start = zedMoviesTheme.spacing.extraSmall,
                bottom = zedMoviesTheme.spacing.small
            ),
            text = title,
            style = zedMoviesTheme.typography.semiBold.h5,
            color = zedMoviesTheme.colors.accent
        )
        val shape = zedMoviesTheme.shapes.medium
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(shape)
                .background(zedMoviesTheme.colors.primaryVariant.copy(alpha = CardAlpha))
                .border(
                    width = 1.dp,
                    color = zedMoviesTheme.colors.textSecondary.copy(alpha = 0.12f),
                    shape = shape
                )
                .padding(vertical = zedMoviesTheme.spacing.extraSmall),
            content = content
        )
    }
}

/** The tinted rounded square that leads each settings row. */
@Composable
fun SettingsIcon(@DrawableRes iconResourceId: Int, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(IconContainerSize)
            .clip(zedMoviesTheme.shapes.smallMedium)
            .background(zedMoviesTheme.colors.accentContainer.copy(alpha = CardAlpha)),
        contentAlignment = Alignment.Center
    ) {
        zedMoviesIcon(
            modifier = Modifier.size(IconSize),
            iconResourceId = iconResourceId,
            contentDescription = null,
            tint = zedMoviesTheme.colors.accent
        )
    }
}

/**
 * One row: icon, title, optional summary and an optional [trailing] widget. Clickable when
 * [onClick] is set.
 */
@Composable
fun SettingsItem(
    @DrawableRes iconResourceId: Int,
    title: String,
    modifier: Modifier = Modifier,
    summary: String? = null,
    enabled: Boolean = true,
    onClick: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (onClick != null) Modifier.clickable(enabled = enabled, onClick = onClick)
                else Modifier
            )
            .padding(
                horizontal = zedMoviesTheme.spacing.medium,
                vertical = zedMoviesTheme.spacing.smallMedium
            )
            .alpha(if (enabled) 1f else DisabledAlpha),
        verticalAlignment = Alignment.CenterVertically
    ) {
        SettingsIcon(iconResourceId = iconResourceId)
        Spacer(modifier = Modifier.width(zedMoviesTheme.spacing.medium))
        SettingsTexts(modifier = Modifier.weight(1f), title = title, summary = summary)
        if (trailing != null) {
            Spacer(modifier = Modifier.width(zedMoviesTheme.spacing.small))
            trailing()
        }
    }
}

@Composable
fun SettingsTexts(title: String, summary: String?, modifier: Modifier = Modifier) {
    Column(modifier = modifier) {
        Text(
            text = title,
            style = zedMoviesTheme.typography.medium.h4,
            color = zedMoviesTheme.colors.textPrimary
        )
        if (!summary.isNullOrEmpty()) {
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = summary,
                style = zedMoviesTheme.typography.regular.h5,
                color = zedMoviesTheme.colors.textSecondary
            )
        }
    }
}

@Composable
fun SettingsChevron() {
    zedMoviesIcon(
        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
        contentDescription = null,
        tint = zedMoviesTheme.colors.textSecondary
    )
}

@Composable
fun SettingsProgress() {
    zedMoviesCircularProgressIndicator(modifier = Modifier.size(20.dp))
}

/** A thin divider between rows, inset to line up with the row texts. */
@Composable
fun SettingsDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(
            start = zedMoviesTheme.spacing.medium + IconContainerSize + zedMoviesTheme.spacing.medium,
            end = zedMoviesTheme.spacing.medium
        ),
        thickness = 0.5.dp,
        color = zedMoviesTheme.colors.textSecondary.copy(alpha = 0.2f)
    )
}

@Composable
fun SettingsSwitch(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    enabled: Boolean = true
) {
    Switch(
        checked = checked,
        onCheckedChange = onCheckedChange,
        enabled = enabled,
        colors = SwitchDefaults.colors(
            checkedThumbColor = zedMoviesTheme.colors.primary,
            checkedTrackColor = zedMoviesTheme.colors.accent,
            checkedBorderColor = zedMoviesTheme.colors.accent,
            uncheckedThumbColor = zedMoviesTheme.colors.textSecondary,
            uncheckedTrackColor = zedMoviesTheme.colors.primary,
            uncheckedBorderColor = zedMoviesTheme.colors.textSecondary,
            disabledUncheckedThumbColor = zedMoviesTheme.colors.textSecondary,
            disabledUncheckedTrackColor = zedMoviesTheme.colors.primary,
            disabledUncheckedBorderColor = zedMoviesTheme.colors.textSecondary
        )
    )
}

/** A row of mutually exclusive choices, the selected one filled with the accent color. */
@Composable
fun <T> SettingsSegmentedControl(
    options: List<T>,
    selected: T,
    label: @Composable (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = zedMoviesTheme.shapes.smallMedium
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(zedMoviesTheme.colors.primary.copy(alpha = CardAlpha))
            .padding(zedMoviesTheme.spacing.extraSmall)
            .selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(zedMoviesTheme.spacing.extraSmall)
    ) {
        options.forEach { option ->
            val isSelected = option == selected
            val containerColor by animateColorAsState(
                if (isSelected) zedMoviesTheme.colors.accent else Color.Transparent
            )
            val contentColor by animateColorAsState(
                if (isSelected) zedMoviesTheme.colors.primary
                else zedMoviesTheme.colors.textPrimaryVariant
            )
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(zedMoviesTheme.shapes.small)
                    .background(containerColor)
                    .selectable(
                        selected = isSelected,
                        role = Role.RadioButton,
                        onClick = { onSelect(option) }
                    )
                    .padding(vertical = zedMoviesTheme.spacing.smallMedium),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = label(option),
                    style = zedMoviesTheme.typography.medium.h5,
                    color = contentColor,
                    maxLines = 1
                )
            }
        }
    }
}

/**
 * Thumbnails of the backgrounds to choose from; the selected one is outlined and checked.
 * [backgrounds] are drawable resources, loaded downsampled (they're full-screen images).
 */
@Composable
fun BackgroundPicker(
    backgrounds: List<Int>,
    selectedIndex: Int,
    contentDescription: @Composable (index: Int) -> String,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(zedMoviesTheme.spacing.smallMedium)
    ) {
        backgrounds.forEachIndexed { index, background ->
            val isSelected = index == selectedIndex
            val shape = zedMoviesTheme.shapes.smallMedium
            val borderColor by animateColorAsState(
                if (isSelected) zedMoviesTheme.colors.accent
                else zedMoviesTheme.colors.textSecondary.copy(alpha = 0.25f)
            )
            val description = contentDescription(index)
            Box(
                modifier = Modifier
                    .weight(1f)
                    .aspectRatio(ThumbnailAspectRatio)
                    .clip(shape)
                    .border(width = if (isSelected) 2.5.dp else 1.dp, color = borderColor, shape = shape)
                    .selectable(
                        selected = isSelected,
                        role = Role.RadioButton,
                        onClick = { onSelect(index) }
                    )
                    .semantics { this.contentDescription = description }
            ) {
                AsyncImage(
                    modifier = Modifier.fillMaxSize(),
                    model = background,
                    contentDescription = null,
                    contentScale = ContentScale.Crop
                )
                if (isSelected) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(zedMoviesTheme.spacing.small)
                            .size(24.dp)
                            .clip(CircleShape)
                            .background(zedMoviesTheme.colors.accent),
                        contentAlignment = Alignment.Center
                    ) {
                        zedMoviesIcon(
                            modifier = Modifier.size(16.dp),
                            imageVector = Icons.Rounded.Check,
                            contentDescription = null,
                            tint = zedMoviesTheme.colors.primary
                        )
                    }
                }
            }
        }
    }
}

/** A choice in a single-choice list, with a radio button at the end. */
@Composable
fun SettingsRadioItem(
    title: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    summary: String? = null
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(
                start = zedMoviesTheme.spacing.medium + IconContainerSize + zedMoviesTheme.spacing.medium,
                end = zedMoviesTheme.spacing.small,
                top = zedMoviesTheme.spacing.extraSmall,
                bottom = zedMoviesTheme.spacing.extraSmall
            ),
        verticalAlignment = Alignment.CenterVertically
    ) {
        SettingsTexts(modifier = Modifier.weight(1f), title = title, summary = summary)
        RadioButton(
            selected = selected,
            onClick = null,
            modifier = Modifier.padding(zedMoviesTheme.spacing.smallMedium),
            colors = RadioButtonDefaults.colors(
                selectedColor = zedMoviesTheme.colors.accent,
                unselectedColor = zedMoviesTheme.colors.textSecondary
            )
        )
    }
}

private const val DisabledAlpha = 0.45f
private const val ThumbnailAspectRatio = 9f / 16f
