package com.adilfarm.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.layout.ContentScale
import androidx.compose.foundation.Image
import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.adilfarm.app.ui.theme.CardBorder
import com.adilfarm.app.ui.theme.DangerRed
import com.adilfarm.app.ui.theme.DarkGreen
import com.adilfarm.app.ui.theme.PrimaryText
import com.adilfarm.app.ui.theme.SecondaryText
import com.adilfarm.app.ui.theme.SurfaceWhite

val GoldCoinColor = Color(0xFFD4A017)
private val GoldCoinLight = Color(0xFFF6C945)
private val GoldCoinDark = Color(0xFF9E740B)

val SoftGreenStrip = Color(0xFFEEF6EC)
val SoftGreenBadge = Color(0xFFE6F3E4)
val SoftGreenTag = Color(0xFFD5EBD1)

/**
 * Аккуратная векторная стопка золотых монет (без внешних картинок).
 */
@Composable
fun GoldCoinsIcon(modifier: Modifier = Modifier.size(20.dp)) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val coinW = w * 0.78f
        val coinH = h * 0.30f
        val startX = (w - coinW) / 2f
        val strokeW = (w * 0.06f).coerceAtLeast(1.2f)

        // Нижняя монета
        val y3 = h * 0.64f
        drawRoundRect(
            color = GoldCoinColor,
            topLeft = Offset(startX, y3),
            size = Size(coinW, coinH),
            cornerRadius = CornerRadius(coinH / 2f, coinH / 2f)
        )
        drawRoundRect(
            color = GoldCoinDark,
            topLeft = Offset(startX, y3),
            size = Size(coinW, coinH),
            cornerRadius = CornerRadius(coinH / 2f, coinH / 2f),
            style = Stroke(width = strokeW)
        )

        // Средняя монета
        val y2 = h * 0.40f
        drawRoundRect(
            color = GoldCoinColor,
            topLeft = Offset(startX - w * 0.04f, y2),
            size = Size(coinW, coinH),
            cornerRadius = CornerRadius(coinH / 2f, coinH / 2f)
        )
        drawRoundRect(
            color = GoldCoinDark,
            topLeft = Offset(startX - w * 0.04f, y2),
            size = Size(coinW, coinH),
            cornerRadius = CornerRadius(coinH / 2f, coinH / 2f),
            style = Stroke(width = strokeW)
        )

        // Верхняя монета с бликом
        val y1 = h * 0.14f
        drawOval(
            color = GoldCoinLight,
            topLeft = Offset(startX + w * 0.02f, y1),
            size = Size(coinW, coinH)
        )
        drawOval(
            color = GoldCoinDark,
            topLeft = Offset(startX + w * 0.02f, y1),
            size = Size(coinW, coinH),
            style = Stroke(width = strokeW)
        )
    }
}

@Composable
fun CardIconBadge(
    icon: ImageVector,
    tint: Color = DarkGreen,
    bgColor: Color = SoftGreenBadge,
    modifier: Modifier = Modifier
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(48.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(bgColor)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(26.dp)
        )
    }
}

@Composable
fun CardVerticalDivider(
    heightDp: Int = 52,
    color: Color = CardBorder
) {
    Box(
        modifier = Modifier
            .width(1.dp)
            .height(heightDp.dp)
            .background(color)
    )
}

@Composable
fun CardMoreMenu(
    editLabel: String,
    deleteLabel: String,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }
    Box(modifier = modifier) {
        IconButton(
            onClick = { expanded = true },
            modifier = Modifier.size(32.dp)
        ) {
            Icon(
                imageVector = Icons.Default.MoreVert,
                contentDescription = null,
                tint = SecondaryText,
                modifier = Modifier.size(20.dp)
            )
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            modifier = Modifier.background(SurfaceWhite)
        ) {
            DropdownMenuItem(
                text = { Text(editLabel, color = PrimaryText, fontWeight = FontWeight.Medium) },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Outlined.Edit,
                        contentDescription = null,
                        tint = DarkGreen,
                        modifier = Modifier.size(18.dp)
                    )
                },
                onClick = {
                    expanded = false
                    onEdit()
                }
            )
            DropdownMenuItem(
                text = { Text(deleteLabel, color = DangerRed, fontWeight = FontWeight.Medium) },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Outlined.Delete,
                        contentDescription = null,
                        tint = DangerRed,
                        modifier = Modifier.size(18.dp)
                    )
                },
                onClick = {
                    expanded = false
                    onDelete()
                }
            )
        }
    }
}

@Composable
fun CardDateMetaRow(
    dateText: String,
    extraText: String? = null,
    modifier: Modifier = Modifier
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
    ) {
        Icon(
            imageVector = Icons.Outlined.CalendarToday,
            contentDescription = null,
            tint = SecondaryText,
            modifier = Modifier.size(13.dp)
        )
        Spacer(modifier = Modifier.width(5.dp))
        Text(
            text = dateText,
            fontSize = 13.sp,
            color = SecondaryText,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (!extraText.isNullOrBlank()) {
            Spacer(modifier = Modifier.width(8.dp))
            Box(
                modifier = Modifier
                    .width(1.dp)
                    .height(12.dp)
                    .background(CardBorder)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = extraText,
                fontSize = 13.sp,
                color = SecondaryText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun CardAmountStrip(
    label: String,
    amountText: String,
    amountColor: Color,
    stripColor: Color = SoftGreenStrip,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(stripColor)
            .padding(horizontal = 12.dp, vertical = 7.dp),
        horizontalArrangement = Arrangement.End,
        verticalAlignment = Alignment.CenterVertically
    ) {
        GoldCoinsIcon(modifier = Modifier.size(18.dp))
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = label,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            color = PrimaryText,
            maxLines = 1
        )
        Spacer(modifier = Modifier.width(5.dp))
        Text(
            text = amountText,
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
            color = amountColor,
            maxLines = 1
        )
    }
}

@Composable
fun CardImageBadge(
    @DrawableRes resId: Int,
    modifier: Modifier = Modifier
) {
    Image(
        painter = painterResource(id = resId),
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = modifier
            .size(48.dp)
            .clip(RoundedCornerShape(12.dp))
    )
}

@Composable
fun CardEmblemWithDate(
    @DrawableRes resId: Int,
    dateText: String,
    modifier: Modifier = Modifier
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier.width(56.dp)
    ) {
        CardImageBadge(resId = resId)
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = dateText,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            color = SecondaryText,
            textAlign = TextAlign.Center,
            maxLines = 2,
            lineHeight = 13.sp
        )
    }
}
