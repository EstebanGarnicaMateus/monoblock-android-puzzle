package com.studio.monoblock.core.designsystem

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.luminance
import com.studio.monoblock.core.materials.MaterialType

/**
 * Renderizador minimalista de bloques en reposo.
 * Mantiene máxima legibilidad sólida con sutiles pistas del material activo (<=12% alfa)
 * y codificación geométrica redundante para daltonismo.
 */
object BlockVisualRenderer {
    private val reusablePath = Path()

    fun drawBlockCell(
        scope: DrawScope,
        rect: Rect,
        baseColor: Color,
        styleIndex: Int,
        material: MaterialType,
        colorblindMode: ColorblindMode,
        cornerRadiusPx: Float,
        alpha: Float = 1f,
        isHighlightedForClear: Boolean = false,
        highlightBorderColor: Color = Color.Black
    ) {
        val color = baseColor.copy(alpha = baseColor.alpha * alpha)
        val radius = CornerRadius(cornerRadiusPx, cornerRadiusPx)

        // Relleno plano principal
        scope.drawRoundRect(
            color = color,
            topLeft = rect.topLeft,
            size = rect.size,
            cornerRadius = radius
        )

        // Sutil pista táctil del material (baja opacidad para evitar ruido visual)
        val onColor = if (baseColor.luminance() > 0.48f) {
            Color(0xFF111111)
        } else {
            Color(0xFFF8F6F1)
        }
        drawMaterialHint(scope, rect, material, onColor, alpha)

        // Codificación redundante para daltónicos
        if (colorblindMode != ColorblindMode.OFF) {
            drawColorblindPattern(scope, rect, styleIndex, onColor, alpha * if (colorblindMode == ColorblindMode.HIGH_CONTRAST) 0.72f else 0.50f)
        }

        // Borde fino de separación (o borde fuerte al previsualizar limpieza)
        if (isHighlightedForClear) {
            scope.drawRoundRect(
                color = highlightBorderColor.copy(alpha = alpha),
                topLeft = rect.topLeft,
                size = rect.size,
                cornerRadius = radius,
                style = Stroke(width = (rect.width * 0.085f).coerceAtLeast(2.2f))
            )
        } else {
            scope.drawRoundRect(
                color = onColor.copy(alpha = 0.16f * alpha),
                topLeft = rect.topLeft,
                size = rect.size,
                cornerRadius = radius,
                style = Stroke(width = 1.2f)
            )
        }
    }

    private fun drawMaterialHint(
        scope: DrawScope,
        rect: Rect,
        material: MaterialType,
        ink: Color,
        alpha: Float
    ) {
        val w = rect.width
        val h = rect.height
        when (material) {
            MaterialType.WOOL -> {
                val hintColor = ink.copy(alpha = 0.11f * alpha)
                val step = h / 4f
                for (i in 1..3) {
                    val y = rect.top + step * i
                    scope.drawLine(
                        color = hintColor,
                        start = Offset(rect.left + w * 0.14f, y),
                        end = Offset(rect.right - w * 0.14f, y),
                        strokeWidth = (h * 0.032f).coerceAtLeast(0.8f),
                        cap = StrokeCap.Round
                    )
                }
            }
            MaterialType.MARBLE -> {
                val hintColor = ink.copy(alpha = 0.12f * alpha)
                reusablePath.reset()
                reusablePath.moveTo(rect.left + w * 0.15f, rect.top + h * 0.78f)
                reusablePath.lineTo(rect.left + w * 0.48f, rect.top + h * 0.48f)
                reusablePath.lineTo(rect.left + w * 0.64f, rect.top + h * 0.54f)
                reusablePath.lineTo(rect.left + w * 0.86f, rect.top + h * 0.22f)
                scope.drawPath(
                    path = reusablePath,
                    color = hintColor,
                    style = Stroke(width = (w * 0.035f).coerceAtLeast(0.9f), cap = StrokeCap.Round)
                )
            }
            MaterialType.SLIME -> {
                val shineColor = Color.White.copy(alpha = 0.22f * alpha)
                scope.drawRoundRect(
                    color = shineColor,
                    topLeft = Offset(rect.left + w * 0.16f, rect.top + h * 0.15f),
                    size = Size(w * 0.34f, h * 0.14f),
                    cornerRadius = CornerRadius(h * 0.08f, h * 0.08f)
                )
                scope.drawCircle(
                    color = shineColor,
                    radius = (w * 0.055f).coerceAtLeast(1.2f),
                    center = Offset(rect.left + w * 0.61f, rect.top + h * 0.22f)
                )
            }
        }
    }

    private fun drawColorblindPattern(
        scope: DrawScope,
        rect: Rect,
        styleIndex: Int,
        ink: Color,
        alpha: Float
    ) {
        val stroke = (rect.width * 0.06f).coerceAtLeast(1.3f)
        val c = ink.copy(alpha = alpha)
        val cx = rect.center.x
        val cy = rect.center.y
        val r = rect.width * 0.22f

        scope.clipRect(rect.left + 2f, rect.top + 2f, rect.right - 2f, rect.bottom - 2f) {
            when (((styleIndex % 7) + 7) % 7) {
                0 -> { // Anillo
                    scope.drawCircle(color = c, radius = r, center = Offset(cx, cy), style = Stroke(width = stroke))
                }
                1 -> { // Diagonales 45°
                    val d = rect.width * 0.28f
                    scope.drawLine(c, Offset(cx - d, cy + d), Offset(cx + d, cy - d), strokeWidth = stroke, cap = StrokeCap.Round)
                    scope.drawLine(c, Offset(cx - d * 1.15f, cy - d * 0.05f), Offset(cx - d * 0.05f, cy - d * 1.15f), strokeWidth = stroke, cap = StrokeCap.Round)
                }
                2 -> { // Cruz
                    scope.drawLine(c, Offset(cx - r, cy), Offset(cx + r, cy), strokeWidth = stroke, cap = StrokeCap.Round)
                    scope.drawLine(c, Offset(cx, cy - r), Offset(cx, cy + r), strokeWidth = stroke, cap = StrokeCap.Round)
                }
                3 -> { // 4 puntos
                    val o = rect.width * 0.17f
                    val dotR = (rect.width * 0.065f).coerceAtLeast(1.4f)
                    scope.drawCircle(c, dotR, Offset(cx - o, cy - o))
                    scope.drawCircle(c, dotR, Offset(cx + o, cy - o))
                    scope.drawCircle(c, dotR, Offset(cx - o, cy + o))
                    scope.drawCircle(c, dotR, Offset(cx + o, cy + o))
                }
                4 -> { // Rombo
                    reusablePath.reset()
                    reusablePath.moveTo(cx, cy - r)
                    reusablePath.lineTo(cx + r, cy)
                    reusablePath.lineTo(cx, cy + r)
                    reusablePath.lineTo(cx - r, cy)
                    reusablePath.close()
                    scope.drawPath(reusablePath, c, style = Stroke(width = stroke))
                }
                5 -> { // Chevrón
                    reusablePath.reset()
                    reusablePath.moveTo(cx - r, cy + r * 0.4f)
                    reusablePath.lineTo(cx, cy - r * 0.55f)
                    reusablePath.lineTo(cx + r, cy + r * 0.4f)
                    scope.drawPath(reusablePath, c, style = Stroke(width = stroke, cap = StrokeCap.Round))
                }
                else -> { // Doble barra horizontal
                    val off = rect.height * 0.14f
                    scope.drawLine(c, Offset(cx - r, cy - off), Offset(cx + r, cy - off), strokeWidth = stroke, cap = StrokeCap.Round)
                    scope.drawLine(c, Offset(cx - r, cy + off), Offset(cx + r, cy + off), strokeWidth = stroke, cap = StrokeCap.Round)
                }
            }
        }
    }
}
