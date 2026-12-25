package com.studio.monoblock.core.materials

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * GELATINA / SLIME:
 * Fase 1 (0–18%): compresión y rebote viscoelástico (squash & stretch).
 * Fase 2 (18–100%): desaparición por "mordiscos" orgánicos circulares + burbujas reabsorbiéndose.
 */
class SlimeBiteAnimator : MaterialClearAnimator {
    override val materialId: String = MaterialType.SLIME.id
    override val durationMs: Long = 420L

    private var cells: List<ClearedCellSnapshot> = emptyList()
    private val bodyPath = Path()
    private val bitePath = Path()
    private val resultPath = Path()

    override fun onStart(cells: List<ClearedCellSnapshot>, seed: Int) {
        this.cells = cells
    }

    override fun draw(scope: DrawScope, elapsedMs: Long) {
        for (cell in cells) {
            val localMs = (elapsedMs - cell.orderIndex * 22L).coerceAtLeast(0L)
            val t = (localMs.toFloat() / durationMs).coerceIn(0f, 1f)
            if (t >= 1f) continue

            val r = cell.rect
            val pulse = if (t < 0.22f) {
                1f + 0.14f * sin((t / 0.22f) * PI).toFloat()
            } else {
                1f - (t - 0.22f) * 0.10f
            }

            val cr = CornerRadius(r.width * 0.16f, r.width * 0.16f)
            bodyPath.reset()
            bodyPath.addRoundRect(RoundRect(r, cr))

            if (t >= 0.14f) {
                val biteT = ((t - 0.14f) / 0.86f).coerceIn(0f, 1f)
                bitePath.reset()
                val maxRad = r.width * 0.86f
                val r1 = maxRad * biteT
                val r2 = maxRad * ((biteT * 1.18f) - 0.16f).coerceAtLeast(0f)
                val r3 = maxRad * ((biteT * 1.32f) - 0.34f).coerceAtLeast(0f)
                val r4 = maxRad * ((biteT * 1.45f) - 0.50f).coerceAtLeast(0f)

                if (r1 > 0.5f) bitePath.addOval(Rect(center = Offset(r.right, r.top), radius = r1))
                if (r2 > 0.5f) bitePath.addOval(Rect(center = Offset(r.left, r.bottom), radius = r2))
                if (r3 > 0.5f) bitePath.addOval(Rect(center = r.center, radius = r3))
                if (r4 > 0.5f) bitePath.addOval(Rect(center = Offset(r.left + r.width * 0.22f, r.top + r.height * 0.28f), radius = r4))

                resultPath.op(bodyPath, bitePath, PathOperation.Difference)
            } else {
                resultPath.reset()
                resultPath.addPath(bodyPath)
            }

            scope.withTransform({
                scale(scaleX = pulse, scaleY = (2f - pulse).coerceAtLeast(0.7f), pivot = r.center)
            }) {
                drawPath(resultPath, color = cell.baseColor.copy(alpha = (1f - t * 0.65f).coerceIn(0f, 1f)))
            }

            // Burbujas translúcidas con brillo especular que se reabsorben hacia el centroide
            for (b in 0 until 4) {
                val angle = (b * 90 + cell.orderIndex * 29) * PI / 180.0
                val dist = r.width * 0.42f * (1f - t * 0.88f)
                val rad = r.width * (0.11f + (b % 2) * 0.04f) * sin(t * PI).toFloat()
                if (rad > 0.8f) {
                    val pos = Offset(
                        r.center.x + cos(angle).toFloat() * dist,
                        r.center.y + sin(angle).toFloat() * dist
                    )
                    val bAlpha = (1f - t).coerceIn(0f, 1f)
                    scope.drawCircle(
                        color = cell.baseColor.copy(alpha = 0.82f * bAlpha),
                        radius = rad,
                        center = pos
                    )
                    scope.drawCircle(
                        color = Color.White.copy(alpha = 0.65f * bAlpha),
                        radius = rad * 0.34f,
                        center = pos - Offset(rad * 0.28f, rad * 0.28f)
                    )
                }
            }
        }
    }
}
