package com.studio.monoblock.core.materials

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import kotlin.math.PI
import kotlin.math.sin

/**
 * LANA / TELA: destejido progresivo de lado a lado (horizontal o vertical)
 * con hebras sueltas en curva Bézier cúbica que oscilan y caen.
 */
class WoolUnravelAnimator : MaterialClearAnimator {
    override val materialId: String = MaterialType.WOOL.id
    override val durationMs: Long = 440L

    private var cells: List<ClearedCellSnapshot> = emptyList()
    private val strandPath = Path()

    override fun onStart(cells: List<ClearedCellSnapshot>, seed: Int) {
        this.cells = cells
    }

    override fun draw(scope: DrawScope, elapsedMs: Long) {
        val bands = 5
        for (cell in cells) {
            val localMs = (elapsedMs - cell.orderIndex * 28L).coerceAtLeast(0L)
            val t = (localMs.toFloat() / durationMs).coerceIn(0f, 1f)
            if (t >= 1f) continue

            val vertical = cell.axis == ClearAxis.VERTICAL
            val r = cell.rect

            if (!vertical) {
                val bandH = r.height / bands
                for (b in 0 until bands) {
                    val bandT = ((t * 1.38f) - b * 0.08f).coerceIn(0f, 1f)
                    val remainingW = r.width * (1f - bandT)
                    val yTop = r.top + b * bandH
                    val edgeOffset = if (b % 2 == 0) 0f else (r.width - remainingW)

                    if (remainingW > 1f) {
                        scope.drawRect(
                            color = cell.baseColor.copy(alpha = (1f - bandT * 0.25f).coerceIn(0f, 1f)),
                            topLeft = Offset(r.left + edgeOffset * 0f, yTop),
                            size = Size(remainingW, (bandH - 1f).coerceAtLeast(1f))
                        )
                        // Textura de trama sutil
                        scope.drawLine(
                            color = Color.White.copy(alpha = 0.20f * (1f - bandT)),
                            start = Offset(r.left, yTop + bandH * 0.5f),
                            end = Offset(r.left + remainingW, yTop + bandH * 0.5f),
                            strokeWidth = 1f
                        )
                    }

                    if (bandT in 0.02f..0.96f) {
                        val startX = r.left + remainingW
                        val midY = yTop + bandH * 0.5f
                        val tailLen = r.width * 0.78f * sin(bandT * PI).toFloat()
                        val wave = sin((bandT * 12f + b * 1.1f) * PI / 2f).toFloat() * (bandH * 0.95f)
                        val drop = bandT * r.height * 0.45f

                        strandPath.reset()
                        strandPath.moveTo(startX, midY)
                        strandPath.cubicTo(
                            startX + tailLen * 0.35f, midY + wave,
                            startX + tailLen * 0.70f, midY - wave + drop * 0.5f,
                            startX + tailLen, midY + drop
                        )
                        scope.drawPath(
                            path = strandPath,
                            color = cell.baseColor.copy(alpha = (1f - bandT * 0.95f).coerceIn(0f, 1f)),
                            style = Stroke(width = (bandH * 0.42f).coerceAtLeast(1.8f), cap = StrokeCap.Round)
                        )
                    }
                }
            } else {
                val bandW = r.width / bands
                for (b in 0 until bands) {
                    val bandT = ((t * 1.38f) - b * 0.08f).coerceIn(0f, 1f)
                    val remainingH = r.height * (1f - bandT)
                    val xLeft = r.left + b * bandW

                    if (remainingH > 1f) {
                        scope.drawRect(
                            color = cell.baseColor.copy(alpha = (1f - bandT * 0.25f).coerceIn(0f, 1f)),
                            topLeft = Offset(xLeft, r.top),
                            size = Size((bandW - 1f).coerceAtLeast(1f), remainingH)
                        )
                    }

                    if (bandT in 0.02f..0.96f) {
                        val startY = r.top + remainingH
                        val midX = xLeft + bandW * 0.5f
                        val tailLen = r.height * 0.78f * sin(bandT * PI).toFloat()
                        val wave = sin((bandT * 12f + b * 1.1f) * PI / 2f).toFloat() * (bandW * 0.95f)

                        strandPath.reset()
                        strandPath.moveTo(midX, startY)
                        strandPath.cubicTo(
                            midX + wave, startY + tailLen * 0.35f,
                            midX - wave, startY + tailLen * 0.70f,
                            midX + wave * 0.4f, startY + tailLen
                        )
                        scope.drawPath(
                            path = strandPath,
                            color = cell.baseColor.copy(alpha = (1f - bandT * 0.95f).coerceIn(0f, 1f)),
                            style = Stroke(width = (bandW * 0.42f).coerceAtLeast(1.8f), cap = StrokeCap.Round)
                        )
                    }
                }
            }
        }
    }
}
