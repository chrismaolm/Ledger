package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LocalHospital
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.ShoppingBag
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.ui.theme.ChartDining
import com.example.ui.theme.ChartEducation
import com.example.ui.theme.ChartEntertainment
import com.example.ui.theme.ChartHousing
import com.example.ui.theme.ChartMedical
import com.example.ui.theme.ChartOther
import com.example.ui.theme.ChartShopping
import com.example.ui.theme.ChartTransport
import com.example.ui.theme.LocalLedgerColors

object CategoryVisuals {
    fun iconFor(category: String): ImageVector = when (category) {
        "餐饮" -> Icons.Rounded.Restaurant
        "交通" -> Icons.Rounded.DirectionsCar
        "购物" -> Icons.Rounded.ShoppingBag
        "居住" -> Icons.Rounded.Home
        "娱乐" -> Icons.Rounded.Movie
        "医疗" -> Icons.Rounded.LocalHospital
        "教育" -> Icons.Rounded.School
        else -> Icons.Rounded.ReceiptLong
    }

    fun colorFor(category: String): Color = when (category) {
        "餐饮" -> ChartDining
        "交通" -> ChartTransport
        "购物" -> ChartShopping
        "居住" -> ChartHousing
        "娱乐" -> ChartEntertainment
        "医疗" -> ChartMedical
        "教育" -> ChartEducation
        else -> ChartOther
    }
}

@Composable
fun CategoryBadgeIcon(
    category: String,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp
) {
    val accent = CategoryVisuals.colorFor(category)
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(12.dp))
            .background(accent.copy(alpha = 0.12f)),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = CategoryVisuals.iconFor(category),
            contentDescription = category,
            tint = accent,
            modifier = Modifier.size(20.dp)
        )
    }
}

@Composable
fun PaperCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    contentPadding: Dp = 16.dp,
    content: @Composable ColumnScope.() -> Unit
) {
    val hairline = LocalLedgerColors.current.hairlineBorder
    if (onClick != null) {
        Surface(
            onClick = onClick,
            modifier = modifier,
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, hairline),
            tonalElevation = 0.dp
        ) {
            Column(modifier = Modifier.padding(contentPadding), content = content)
        }
    } else {
        Surface(
            modifier = modifier,
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, hairline),
            tonalElevation = 0.dp
        ) {
            Column(modifier = Modifier.padding(contentPadding), content = content)
        }
    }
}

@Composable
fun ChannelIcon(): ImageVector = Icons.Rounded.AccountBalanceWallet
