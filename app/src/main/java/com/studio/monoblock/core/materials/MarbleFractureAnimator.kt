package com.studio.monoblock.core.materials

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * MÁRMOL / PIEDRA:
 * Fase 1 (0–25%): micro-sacudida y propagación de grietas radiales tipo Voronoi.
 * Fase 2 (25–100%): fractura en 4 fragmentos rígidos con rotación, gravedad y polvo calcáreo.
 */
class MarbleFractureAnimator : MaterialClearAnimator {
    override val materialId: String = MaterialType.MARBLE.id
    override val durationMs: Long = 480L

    private var cells: List<ClearedCellSnapshot> = emptyList()
    private var seed: Int = 0
    private val shardPath = Path()

    // (vx, vy, rotationDeg) prealocados para cero asignaciones en onDraw
    private val shardVectors = arrayOf(
        floatArrayOf(-0.62f, -0.52f, -148f),
        floatArrayOf(0.68f, -0.44f, 132f),
        floatArrayOf(-0.54f, 0.58f, -118f),
        floatArrayOf(0.62f, 0.64f, 162f)
    )

    override fun onStart(cells: List<ClearedCellSnapshot>, seed: Int) {
        this.cells = cells
        this.seed = seed
    }

    override fun draw(scope: DrawScope, elapsedMs: Long) {
        for (cell in cells) {
            val localMs = (elapsedMs - cell.orderIndex * 18L).coerceAtLeast(0L)
            val t = (localMs.toFloat() / durationMs).coerceIn(0f, 1f)
            if (t >= 1f) continue

            val r = cell.rect
            val cx = r.center.x
            val cy = r.center.y
            val crackAngles = ((seed + cell.row * 17 + cell.col * 31) % 30).toFloat()

            if (t < 0.25f) {
                val crackT = t / 0.25f
                val shake = sin(crackT * 32f) * (r.width * 0.04f)
                scope.drawRoundRect(
                    color = cell.baseColor,
                    topLeft = Offset(r.left + shake, r.top),
                    size = r.size,
                    cornerRadius = CornerRadius(r.width * 0.1f, r.width * 0.1f)
                )
                for (i in 0 until 5) {
                    val angle = (i * 72f + crackAngles) * PI / 180.0
                    val len = r.width * 0.58f * crackT
                    val midX = cx + cos(angle).toFloat() * len * 0.5f + shake
                    val midY = cy + sin(angle).toFloat() * len * 0.5f
                    val endX = cx + cos(angle + 0.18).toFloat() * len + shake
                    val endY = cy + sin(angle + 0.18).toFloat() * len
                    scope.drawLine(
                        color = Color(0xD8111111),
                        start = Offset(cx + shake, cy),
                        end = Offset(midX, midY),
                        strokeWidth = 2.4f,
                        cap = StrokeCap.Round
                    )
                    scope.drawLine(
                        color = Color(0xB8111111),
                        start = Offset(midX, midY),
                        end = Offset(endX, endY),
                        strokeWidth = 1.6f,
                        cap = StrokeCap.Round
                    )
                }
            } else {
                val fallT = (t - 0.25f) / 0.75f
                val halfW = r.width * 0.5f
                val halfH = r.height * 0.5f
                val gravityY = r.height * 2.4f * fallT * fallT
                val alpha = (1f - fallT * fallT).coerceIn(0f, 1f)

                for (i in shardVectors.indices) {
                    val vx = shardVectors[i][0] * r.width * 0.95f * fallT
                    val vy = shardVectors[i][1] * r.height * 0.65f * fallT + gravityY
                    val rot = shardVectors[i][2] * fallT
                    val ox = if (i % 2 == 0) r.left else cx
                    val oy = if (i < 2) r.top else cy

                    scope.withTransform({
                        translate(left = vx, top = vy)
                        rotate(degrees = rot, pivot = Offset(ox + halfW * 0.5f, oy + halfH * 0.5f))
                    }) {
                        shardPath.reset()
                        shardPath.moveTo(ox, oy + halfH * 0.08f)
                        shardPath.lineTo(ox + halfW * 0.95f, oy)
                        shardPath.lineTo(ox + halfW * 0.84f, oy + halfH)
                        shardPath.lineTo(ox + halfW * 0.12f, oy + halfH * 0.88f)
                        shardPath.close()
                        drawPath(shardPath, color = cell.baseColor.copy(alpha = alpha))
                        drawPath(
                            shardPath,
                            color = Color.White.copy(alpha = alpha * 0.28f),
                            style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.1f)
                        )
                    }
                }

                // Motas de polvo calcáreo
                for (d in 0 until 5) {
                    val a = (d * 72 + crackAngles) * PI / 180.0
                    val dist = r.width * (0.2f + fallT * 0.85f)
                    val px = cx + cos(a).toFloat() * dist
                    val py = cy + sin(a).toFloat() * dist + gravityY * 0.3f
                    scope.drawCircle(
                        color = Color(0xFFF0EDE6).copy(alpha = (1f - fallT) * 0.7f),
                        radius = (r.width * 0.055f) * (1f - fallT * 0.5f),
                        center = Offset(px, py)
                    )
                }
            }
        }
    }
}
