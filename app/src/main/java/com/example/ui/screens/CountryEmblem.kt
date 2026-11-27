package com.example.ui.screens

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.network.CountryCatalog
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.NeonPurple
import com.example.ui.theme.StatusConnected
import com.example.ui.theme.ZeXaNBlack
import com.example.ui.theme.ZeXaNDeepNavy
import kotlin.math.cos
import kotlin.math.sin

/**
 * Large circular animated connection percentage ring wrapping a custom-designed country crest emblem.
 */
@Composable
fun CountryConnectionGauge(
    countryName: String,
    countryCode: String,
    percent: Int,
    accentColor: Color,
    isActive: Boolean,
    size: Dp = 104.dp,
    modifier: Modifier = Modifier
) {
    val clamped = percent.coerceIn(0, 100)
    val animatedSweep by animateFloatAsState(
        targetValue = (clamped / 100f) * 360f,
        animationSpec = tween(durationMillis = 650, easing = FastOutSlowInEasing),
        label = "countryGaugeSweep"
    )

    Box(
        modifier = modifier.size(size),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokePx = 6.dp.toPx()
            val inset = strokePx / 2f
            val arcSize = Size(this.size.width - strokePx, this.size.height - strokePx)

            // Outer ambient glow ring
            drawArc(
                color = accentColor.copy(alpha = if (isActive) 0.16f else 0.08f),
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = strokePx + 4.dp.toPx())
            )

            // Track ring
            drawArc(
                color = Color.White.copy(alpha = 0.10f),
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round)
            )

            // Active percentage arc
            if (animatedSweep > 0.5f) {
                drawArc(
                    brush = Brush.sweepGradient(
                        colors = listOf(CyberCyan, accentColor, NeonPurple, CyberCyan)
                    ),
                    startAngle = -90f,
                    sweepAngle = animatedSweep,
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = arcSize,
                    style = Stroke(width = strokePx, cap = StrokeCap.Round)
                )
            }
        }

        CountryEmblemBadge(
            countryName = countryName,
            countryCode = countryCode,
            accentColor = accentColor,
            isActive = isActive,
            size = size - 22.dp
        )

        // Percentage pill anchored at bottom of gauge
        Surface(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .offset(y = 6.dp),
            shape = RoundedCornerShape(50),
            color = ZeXaNBlack,
            border = androidx.compose.foundation.BorderStroke(1.dp, accentColor.copy(alpha = 0.8f))
        ) {
            Text(
                text = "$clamped%",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 11.sp
                ),
                color = if (isActive) accentColor else Color.White.copy(alpha = 0.72f),
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
            )
        }
    }
}

/**
 * Custom-drawn geometric country flag & cyber crest medallion.
 * Supports crisp vector artwork for countries worldwide with an ISO-coded cyber globe fallback.
 */
@Composable
fun CountryEmblemBadge(
    countryName: String,
    countryCode: String,
    accentColor: Color = CyberCyan,
    isActive: Boolean = true,
    size: Dp = 56.dp,
    modifier: Modifier = Modifier
) {
    val iso = CountryCatalog.isoCodeFor(countryName, countryCode)
    val hasCustomVectorFlag = iso in SUPPORTED_VECTOR_COUNTRIES

    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(
                Brush.linearGradient(
                    listOf(
                        accentColor.copy(alpha = if (isActive) 0.85f else 0.35f),
                        ElectricBlue.copy(alpha = if (isActive) 0.75f else 0.25f),
                        NeonPurple.copy(alpha = if (isActive) 0.8f else 0.3f)
                    )
                )
            )
            .padding(2.dp)
            .clip(CircleShape)
            .background(ZeXaNDeepNavy),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawCountryFlagArtwork(iso = iso, isActive = isActive, accent = accentColor)

            // Subtle glass dome sheen on top half
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.20f),
                        Color.Transparent
                    ),
                    startY = 0f,
                    endY = this.size.height * 0.52f
                ),
                size = Size(this.size.width, this.size.height * 0.52f)
            )
        }

        if (!hasCustomVectorFlag && iso.isNotBlank()) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(ZeXaNBlack.copy(alpha = 0.72f))
                    .border(1.dp, accentColor.copy(alpha = 0.6f), RoundedCornerShape(8.dp))
                    .padding(horizontal = 6.dp, vertical = 2.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = iso,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold
                    ),
                    color = Color.White
                )
            }
        }
    }
}

private val SUPPORTED_VECTOR_COUNTRIES = setOf(
    "BD", "US", "GB", "DE", "FR", "NL", "JP", "SG", "CA", "IN", "AU",
    "KR", "CH", "SE", "IT", "ES", "TR", "AE", "BR", "PL", "ID", "MY",
    "TH", "VN", "UA", "HK"
)

private fun DrawScope.drawCountryFlagArtwork(
    iso: String,
    isActive: Boolean,
    accent: Color
) {
    val w = size.width
    val h = size.height

    when (iso) {
        "BD" -> {
            drawRect(color = Color(0xFF006A4E))
            drawCircle(
                color = Color(0xFFF42A41),
                radius = w * 0.23f,
                center = Offset(w * 0.46f, h * 0.50f)
            )
        }
        "JP" -> {
            drawRect(color = Color(0xFFF9FAFB))
            drawCircle(
                color = Color(0xFFBC002D),
                radius = w * 0.24f,
                center = Offset(w * 0.50f, h * 0.50f)
            )
        }
        "US" -> {
            val stripeH = h / 9f
            for (i in 0 until 9) {
                drawRect(
                    color = if (i % 2 == 0) Color(0xFFB22234) else Color(0xFFF9FAFB),
                    topLeft = Offset(0f, i * stripeH),
                    size = Size(w, stripeH + 1f)
                )
            }
            drawRect(
                color = Color(0xFF3C3B6E),
                topLeft = Offset(0f, 0f),
                size = Size(w * 0.52f, stripeH * 5f)
            )
            val cols = 4
            val rows = 3
            for (r in 0 until rows) {
                for (c in 0 until cols) {
                    drawCircle(
                        color = Color.White,
                        radius = w * 0.022f,
                        center = Offset(
                            w * (0.10f + c * 0.11f),
                            h * (0.11f + r * 0.14f)
                        )
                    )
                }
            }
        }
        "GB" -> {
            drawRect(color = Color(0xFF012169))
            // White diagonal cross
            drawLine(Color.White, Offset(0f, 0f), Offset(w, h), strokeWidth = w * 0.16f)
            drawLine(Color.White, Offset(w, 0f), Offset(0f, h), strokeWidth = w * 0.16f)
            // Red diagonal cross
            drawLine(Color(0xFFC8102E), Offset(0f, 0f), Offset(w, h), strokeWidth = w * 0.07f)
            drawLine(Color(0xFFC8102E), Offset(w, 0f), Offset(0f, h), strokeWidth = w * 0.07f)
            // White St George cross
            drawRect(Color.White, Offset(w * 0.39f, 0f), Size(w * 0.22f, h))
            drawRect(Color.White, Offset(0f, h * 0.39f), Size(w, h * 0.22f))
            // Red St George cross
            drawRect(Color(0xFFC8102E), Offset(w * 0.43f, 0f), Size(w * 0.14f, h))
            drawRect(Color(0xFFC8102E), Offset(0f, h * 0.43f), Size(w, h * 0.14f))
        }
        "DE" -> drawHorizontalTri(Color(0xFF111827), Color(0xFFDD0000), Color(0xFFFFCE00))
        "NL" -> drawHorizontalTri(Color(0xFFAE1C28), Color(0xFFF9FAFB), Color(0xFF21468B))
        "IN" -> {
            drawHorizontalTri(Color(0xFFFF9933), Color(0xFFF9FAFB), Color(0xFF138808))
            drawCircle(
                color = Color(0xFF000080),
                radius = w * 0.12f,
                center = Offset(w * 0.5f, h * 0.5f),
                style = Stroke(width = w * 0.03f)
            )
            drawCircle(color = Color(0xFF000080), radius = w * 0.028f, center = Offset(w * 0.5f, h * 0.5f))
        }
        "FR" -> drawVerticalTri(Color(0xFF0055A4), Color(0xFFF9FAFB), Color(0xFFEF4135))
        "IT" -> drawVerticalTri(Color(0xFF009246), Color(0xFFF9FAFB), Color(0xFFCE2B37))
        "CA" -> {
            drawRect(Color(0xFFF9FAFB))
            drawRect(Color(0xFFD80621), Offset(0f, 0f), Size(w * 0.26f, h))
            drawRect(Color(0xFFD80621), Offset(w * 0.74f, 0f), Size(w * 0.26f, h))
            // Stylized geometric maple emblem
            val path = Path().apply {
                moveTo(w * 0.50f, h * 0.26f)
                lineTo(w * 0.56f, h * 0.40f)
                lineTo(w * 0.68f, h * 0.38f)
                lineTo(w * 0.60f, h * 0.52f)
                lineTo(w * 0.66f, h * 0.62f)
                lineTo(w * 0.52f, h * 0.60f)
                lineTo(w * 0.52f, h * 0.74f)
                lineTo(w * 0.48f, h * 0.74f)
                lineTo(w * 0.48f, h * 0.60f)
                lineTo(w * 0.34f, h * 0.62f)
                lineTo(w * 0.40f, h * 0.52f)
                lineTo(w * 0.32f, h * 0.38f)
                lineTo(w * 0.44f, h * 0.40f)
                close()
            }
            drawPath(path, color = Color(0xFFD80621))
        }
        "SG" -> {
            drawRect(Color(0xFFEF3340), Offset(0f, 0f), Size(w, h * 0.5f))
            drawRect(Color(0xFFF9FAFB), Offset(0f, h * 0.5f), Size(w, h * 0.5f))
            drawCircle(Color.White, radius = w * 0.14f, center = Offset(w * 0.34f, h * 0.29f))
            drawCircle(Color(0xFFEF3340), radius = w * 0.12f, center = Offset(w * 0.39f, h * 0.29f))
            for (i in 0 until 5) {
                val angle = Math.toRadians((i * 72 - 90).toDouble())
                drawCircle(
                    Color.White,
                    radius = w * 0.024f,
                    center = Offset(
                        (w * 0.46f + cos(angle) * w * 0.08f).toFloat(),
                        (h * 0.29f + sin(angle) * w * 0.08f).toFloat()
                    )
                )
            }
        }
        "AU" -> {
            drawRect(Color(0xFF00008B))
            drawRect(Color(0xFF012169), Offset(0f, 0f), Size(w * 0.5f, h * 0.5f))
            drawRect(Color.White, Offset(w * 0.20f, 0f), Size(w * 0.10f, h * 0.5f))
            drawRect(Color.White, Offset(0f, h * 0.20f), Size(w * 0.5f, h * 0.10f))
            drawRect(Color(0xFFC8102E), Offset(w * 0.22f, 0f), Size(w * 0.06f, h * 0.5f))
            drawRect(Color(0xFFC8102E), Offset(0f, h * 0.22f), Size(w * 0.5f, h * 0.06f))
            drawCircle(Color.White, radius = w * 0.045f, center = Offset(w * 0.28f, h * 0.72f))
            drawCircle(Color.White, radius = w * 0.032f, center = Offset(w * 0.74f, h * 0.32f))
            drawCircle(Color.White, radius = w * 0.032f, center = Offset(w * 0.82f, h * 0.52f))
            drawCircle(Color.White, radius = w * 0.032f, center = Offset(w * 0.72f, h * 0.72f))
            drawCircle(Color.White, radius = w * 0.025f, center = Offset(w * 0.62f, h * 0.50f))
        }
        "KR" -> {
            drawRect(Color(0xFFF9FAFB))
            drawArc(
                color = Color(0xFFCD2E3A),
                startAngle = 180f,
                sweepAngle = 180f,
                useCenter = true,
                topLeft = Offset(w * 0.30f, h * 0.30f),
                size = Size(w * 0.40f, h * 0.40f)
            )
            drawArc(
                color = Color(0xFF0047A0),
                startAngle = 0f,
                sweepAngle = 180f,
                useCenter = true,
                topLeft = Offset(w * 0.30f, h * 0.30f),
                size = Size(w * 0.40f, h * 0.40f)
            )
        }
        "CH" -> {
            drawRect(Color(0xFFD52B1E))
            drawRect(Color.White, Offset(w * 0.41f, h * 0.22f), Size(w * 0.18f, h * 0.56f))
            drawRect(Color.White, Offset(w * 0.22f, h * 0.41f), Size(w * 0.56f, h * 0.18f))
        }
        "SE" -> {
            drawRect(Color(0xFF006AA7))
            drawRect(Color(0xFFFECC00), Offset(w * 0.32f, 0f), Size(w * 0.16f, h))
            drawRect(Color(0xFFFECC00), Offset(0f, h * 0.42f), Size(w, h * 0.16f))
        }
        "ES" -> {
            drawRect(Color(0xFFAA151B), Offset(0f, 0f), Size(w, h * 0.28f))
            drawRect(Color(0xFFF1BF00), Offset(0f, h * 0.28f), Size(w, h * 0.44f))
            drawRect(Color(0xFFAA151B), Offset(0f, h * 0.72f), Size(w, h * 0.28f))
        }
        "TR" -> {
            drawRect(Color(0xFFE30A17))
            drawCircle(Color.White, radius = w * 0.21f, center = Offset(w * 0.43f, h * 0.5f))
            drawCircle(Color(0xFFE30A17), radius = w * 0.165f, center = Offset(w * 0.48f, h * 0.5f))
            drawCircle(Color.White, radius = w * 0.065f, center = Offset(w * 0.66f, h * 0.5f))
        }
        "AE" -> {
            drawRect(Color(0xFF00732F), Offset(w * 0.28f, 0f), Size(w * 0.72f, h / 3f))
            drawRect(Color(0xFFF9FAFB), Offset(w * 0.28f, h / 3f), Size(w * 0.72f, h / 3f))
            drawRect(Color(0xFF111827), Offset(w * 0.28f, h * 2f / 3f), Size(w * 0.72f, h / 3f))
            drawRect(Color(0xFFFF0000), Offset(0f, 0f), Size(w * 0.28f, h))
        }
        "BR" -> {
            drawRect(Color(0xFF009C3B))
            val diamond = Path().apply {
                moveTo(w * 0.50f, h * 0.16f)
                lineTo(w * 0.84f, h * 0.50f)
                lineTo(w * 0.50f, h * 0.84f)
                lineTo(w * 0.16f, h * 0.50f)
                close()
            }
            drawPath(diamond, Color(0xFFFFDF00))
            drawCircle(Color(0xFF002776), radius = w * 0.16f, center = Offset(w * 0.5f, h * 0.5f))
        }
        "PL" -> {
            drawRect(Color(0xFFF9FAFB), Offset(0f, 0f), Size(w, h * 0.5f))
            drawRect(Color(0xFFDC143C), Offset(0f, h * 0.5f), Size(w, h * 0.5f))
        }
        "ID" -> {
            drawRect(Color(0xFFFF0000), Offset(0f, 0f), Size(w, h * 0.5f))
            drawRect(Color(0xFFF9FAFB), Offset(0f, h * 0.5f), Size(w, h * 0.5f))
        }
        "UA" -> {
            drawRect(Color(0xFF0057B7), Offset(0f, 0f), Size(w, h * 0.5f))
            drawRect(Color(0xFFFFD700), Offset(0f, h * 0.5f), Size(w, h * 0.5f))
        }
        "TH" -> {
            drawRect(Color(0xFFA51931), Offset(0f, 0f), Size(w, h * 0.18f))
            drawRect(Color(0xFFF9FAFB), Offset(0f, h * 0.18f), Size(w, h * 0.16f))
            drawRect(Color(0xFF2D2A4A), Offset(0f, h * 0.34f), Size(w, h * 0.32f))
            drawRect(Color(0xFFF9FAFB), Offset(0f, h * 0.66f), Size(w, h * 0.16f))
            drawRect(Color(0xFFA51931), Offset(0f, h * 0.82f), Size(w, h * 0.18f))
        }
        "MY" -> {
            val stripeH = h / 8f
            for (i in 0 until 8) {
                drawRect(
                    color = if (i % 2 == 0) Color(0xFFCC0001) else Color(0xFFF9FAFB),
                    topLeft = Offset(0f, i * stripeH),
                    size = Size(w, stripeH + 1f)
                )
            }
            drawRect(Color(0xFF010066), Offset(0f, 0f), Size(w * 0.54f, stripeH * 4.5f))
            drawCircle(Color(0xFFFFCC00), radius = w * 0.11f, center = Offset(w * 0.28f, h * 0.27f))
            drawCircle(Color(0xFF010066), radius = w * 0.09f, center = Offset(w * 0.32f, h * 0.27f))
        }
        "VN" -> {
            drawRect(Color(0xFFDA251D))
            drawCircle(Color(0xFFFFFF00), radius = w * 0.17f, center = Offset(w * 0.5f, h * 0.5f))
        }
        "HK" -> {
            drawRect(Color(0xFFDE2910))
            for (i in 0 until 5) {
                val angle = Math.toRadians((i * 72 - 90).toDouble())
                drawCircle(
                    Color.White,
                    radius = w * 0.085f,
                    center = Offset(
                        (w * 0.5f + cos(angle) * w * 0.16f).toFloat(),
                        (h * 0.5f + sin(angle) * w * 0.16f).toFloat()
                    )
                )
            }
        }
        else -> {
            // Futuristic cyber globe emblem for unmapped/disconnected states
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(
                        if (isActive) accent.copy(alpha = 0.38f) else Color(0xFF1D2845),
                        Color(0xFF090F22)
                    )
                )
            )
            val strokeColor = if (isActive) StatusConnected.copy(alpha = 0.75f) else CyberCyan.copy(alpha = 0.45f)
            drawCircle(
                color = strokeColor,
                radius = w * 0.34f,
                center = Offset(w * 0.5f, h * 0.5f),
                style = Stroke(width = w * 0.04f)
            )
            drawOval(
                color = strokeColor,
                topLeft = Offset(w * 0.32f, h * 0.16f),
                size = Size(w * 0.36f, h * 0.68f),
                style = Stroke(width = w * 0.03f)
            )
            drawLine(
                color = strokeColor,
                start = Offset(w * 0.16f, h * 0.5f),
                end = Offset(w * 0.84f, h * 0.5f),
                strokeWidth = w * 0.03f
            )
        }
    }
}

private fun DrawScope.drawHorizontalTri(top: Color, mid: Color, bottom: Color) {
    val third = size.height / 3f
    drawRect(top, Offset(0f, 0f), Size(size.width, third + 1f))
    drawRect(mid, Offset(0f, third), Size(size.width, third + 1f))
    drawRect(bottom, Offset(0f, third * 2f), Size(size.width, third + 1f))
}

private fun DrawScope.drawVerticalTri(left: Color, mid: Color, right: Color) {
    val third = size.width / 3f
    drawRect(left, Offset(0f, 0f), Size(third + 1f, size.height))
    drawRect(mid, Offset(third, 0f), Size(third + 1f, size.height))
    drawRect(right, Offset(third * 2f, 0f), Size(third + 1f, size.height))
}
