package com.wxkzd.yuanlu.feature.review

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wxkzd.yuanlu.feature.player.Ink400
import com.wxkzd.yuanlu.feature.player.Ink800
import com.wxkzd.yuanlu.feature.player.Ink900
import com.wxkzd.yuanlu.feature.player.Primary400
import com.wxkzd.yuanlu.feature.player.Primary600
import com.wxkzd.yuanlu.feature.player.isDarkAppearance
import kotlin.math.ceil

private val QuotaErrorColor = Color(0xFFD2503F)
private val QuotaWarningTextLight = Color(0xFFB96F0F)
private val QuotaWarningTextDark = Color(0xFFF59E0B)
private val QuotaWarningBarColor = Color(0xFFD98A17)

internal enum class QuotaLevel { SAFE, WARNING, FULL }

internal fun computeQuotaLevel(used: Int, limit: Int): QuotaLevel = when {
    limit > 0 && used >= limit -> QuotaLevel.FULL
    limit > 0 && used >= ceil(limit * 0.8).toInt() -> QuotaLevel.WARNING
    else -> QuotaLevel.SAFE
}

/**
 * 免费用户双栏配额状态卡（1:1 复刻微信小程序 components/common/quota-card）：
 * - 上栏：主容量（生词本容量 / 句子本容量）
 * - 下栏：今日额度（今日收藏生词 / 今日复习评测）
 * - 三态颜色阈值：满/耗尽红、≥80% 琥珀预警、安全态绿条+灰字。
 */
@Composable
fun QuotaStatusCard(
    primaryLabel: String,
    primaryStatusText: String,
    primaryUsed: Int,
    primaryLimit: Int,
    dailyLabel: String,
    dailyStatusText: String,
    dailyUsed: Int,
    dailyLimit: Int,
    onPrimaryClick: (() -> Unit)? = null,
    onDailyClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val isDark = isDarkAppearance()
    val cardBg = if (isDark) Ink900 else Color.White

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = cardBg,
        shadowElevation = 2.dp,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            QuotaProgressBarRow(
                label = primaryLabel,
                statusText = primaryStatusText,
                used = primaryUsed,
                limit = primaryLimit,
                isDark = isDark,
                onClick = onPrimaryClick
            )
            QuotaProgressBarRow(
                label = dailyLabel,
                statusText = dailyStatusText,
                used = dailyUsed,
                limit = dailyLimit,
                isDark = isDark,
                onClick = onDailyClick
            )
        }
    }
}

@Composable
private fun QuotaProgressBarRow(
    label: String,
    statusText: String,
    used: Int,
    limit: Int,
    isDark: Boolean,
    onClick: (() -> Unit)? = null
) {
    val level = computeQuotaLevel(used, limit)
    val fraction = if (limit > 0) (used.toFloat() / limit.toFloat()).coerceIn(0f, 1f) else 0f

    val statusColor = when (level) {
        QuotaLevel.FULL -> QuotaErrorColor
        QuotaLevel.WARNING -> if (isDark) QuotaWarningTextDark else QuotaWarningTextLight
        QuotaLevel.SAFE -> Ink400
    }
    val fillColor = when (level) {
        QuotaLevel.FULL -> QuotaErrorColor
        QuotaLevel.WARNING -> QuotaWarningBarColor
        QuotaLevel.SAFE -> if (isDark) Primary400 else Primary600
    }
    val trackColor = if (isDark) Ink800 else Color(0xFFF3F1EA)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (onClick != null) {
                    Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onClick)
                } else {
                    Modifier
                }
            )
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = label,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = statusText,
                fontSize = 12.sp,
                fontWeight = FontWeight.ExtraBold,
                color = statusColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(RoundedCornerShape(50))
                .background(trackColor)
        ) {
            if (fraction > 0f) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(fraction)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(50))
                        .background(fillColor)
                )
            }
        }
    }
}
