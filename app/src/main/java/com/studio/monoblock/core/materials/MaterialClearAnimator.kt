package com.studio.monoblock.core.materials

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope

enum class MaterialType(
    val id: String,
    val displayName: String,
    val clearVerb: String
) {
    WOOL("wool", "Lana", "Destejido"),
    MARBLE("marble", "Mármol", "Fractura"),
    SLIME("slime", "Gelatina", "Mordiscos");

    companion object {
        fun fromId(id: String?): MaterialType =
            entries.firstOrNull { it.id == id } ?: WOOL
    }
}

enum class ClearAxis { HORIZONTAL, VERTICAL, BOTH }

data class ClearedCellSnapshot(
    val row: Int,
    val col: Int,
    val rect: Rect,
    val baseColor: Color,
    val axis: ClearAxis,
    val orderIndex: Int // 0..7 para escalonamiento direccional
)

/**
 * Contrato extensible para animaciones de limpieza por material.
 * Añadir un nuevo material solo requiere implementar y registrar esta interfaz.
 */
interface MaterialClearAnimator {
    val materialId: String
    val durationMs: Long
    fun onStart(cells: List<ClearedCellSnapshot>, seed: Int)
    fun draw(scope: DrawScope, elapsedMs: Long)
    fun isFinished(elapsedMs: Long): Boolean = elapsedMs >= durationMs + 280L
}

object MaterialAnimatorRegistry {
    private val factories = mapOf<String, () -> MaterialClearAnimator>(
        MaterialType.WOOL.id to { WoolUnravelAnimator() },
        MaterialType.MARBLE.id to { MarbleFractureAnimator() },
        MaterialType.SLIME.id to { SlimeBiteAnimator() }
    )

    fun create(material: MaterialType): MaterialClearAnimator =
        factories[material.id]?.invoke() ?: WoolUnravelAnimator()

    fun registeredIds(): Set<String> = factories.keys
}
