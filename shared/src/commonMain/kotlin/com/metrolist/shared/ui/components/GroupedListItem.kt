package com.metrolist.shared.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.metrolist.shared.settings.Settings

@Composable
fun GroupedListItem(
    index: Int,
    count: Int,
    modifier: Modifier = Modifier,
    isSelected: Boolean = false,
    isCurrent: Boolean = false,
    content: @Composable () -> Unit,
) {
    val nothingUi = Settings.shared.nothingUiEnabled
    val topRadius = if (index == 0) if (nothingUi) 10.dp else 16.dp else 4.dp
    val bottomRadius = if (index == count - 1) if (nothingUi) 10.dp else 16.dp else 4.dp

    val colors =
        animateCurrentSongColors(
            isCurrent = isCurrent,
            container = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
        )

    val itemShape =
        if (isCurrent) {
            if (nothingUi) RoundedCornerShape(8.dp) else CircleShape
        } else {
            RoundedCornerShape(
                topStart = topRadius,
                topEnd = topRadius,
                bottomStart = bottomRadius,
                bottomEnd = bottomRadius,
            )
        }

    Box(modifier.padding(bottom = if (index < count - 1) 3.dp else 0.dp)) {
        Surface(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .then(
                        if (nothingUi) {
                            Modifier
                                .matrix3dTactileTile(pressedScale = 0.985f, pressedTiltX = -1.8f)
                                .nothingSolidTileReflection(shape = itemShape)
                        } else {
                            Modifier
                        },
                    ),
            shape = itemShape,
            color = colors.container,
            content = content,
        )
    }
}
