package com.drhany.smilecamera.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.drhany.smilecamera.effects.DentalMode
import com.drhany.smilecamera.ui.theme.CoolSilver
import com.drhany.smilecamera.ui.theme.ElectricCyan
import com.drhany.smilecamera.ui.theme.PureWhite
import com.drhany.smilecamera.ui.theme.RoyalMedicalBlue

@Composable
fun DentalModeSelector(
    selected: DentalMode,
    onSelect: (DentalMode) -> Unit,
    modifier: Modifier = Modifier
) {
    LazyRow(
        modifier = modifier,
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 2.dp)
    ) {
        items(DentalMode.values().toList()) { mode ->
            val active = mode == selected
            Box(
                modifier = Modifier
                    .padding(end = 8.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(if (active) RoyalMedicalBlue else androidx.compose.ui.graphics.Color(0x331557C0))
                    .border(
                        width = if (active) 1.5.dp else 1.dp,
                        color = if (active) ElectricCyan else CoolSilver.copy(alpha = 0.4f),
                        shape = RoundedCornerShape(18.dp)
                    )
                    .clickable { onSelect(mode) }
                    .padding(horizontal = 14.dp, vertical = 8.dp)
            ) {
                Text(
                    text = mode.shortTitle,
                    color = if (active) PureWhite else CoolSilver,
                    fontSize = 13.sp
                )
            }
        }
    }
}
