package com.studio.monoblock.core.engine

/**
 * Definición inmutable de una pieza de bloque.
 * [styleIndex] mapea a la paleta Okabe-Ito y al micro-patrón de daltonismo (0..6).
 */
data class PieceDef(
    val id: Int,
    val name: String,
    val width: Int,
    val height: Int,
    val cells: List<Pair<Int, Int>>, // (localRow, localCol)
    val weight: Int,
    val styleIndex: Int
)

/**
 * Catálogo equilibrado de 20 piezas para cuadrícula 8x8.
 * Pesos fijos y transparentes (sin sesgo dinámico de "ayuda").
 */
object PieceCatalog {
    val ALL: List<PieceDef> = listOf(
        // Monominó
        PieceDef(0, "Dot", 1, 1, listOf(0 to 0), weight = 10, styleIndex = 0),
        // Dominós
        PieceDef(1, "DominoH", 2, 1, listOf(0 to 0, 0 to 1), weight = 12, styleIndex = 1),
        PieceDef(2, "DominoV", 1, 2, listOf(0 to 0, 1 to 0), weight = 12, styleIndex = 1),
        // Triminós rectos
        PieceDef(3, "TriH", 3, 1, listOf(0 to 0, 0 to 1, 0 to 2), weight = 12, styleIndex = 2),
        PieceDef(4, "TriV", 1, 3, listOf(0 to 0, 1 to 0, 2 to 0), weight = 12, styleIndex = 2),
        // Cuadrado 2x2
        PieceDef(5, "Square2", 2, 2, listOf(0 to 0, 0 to 1, 1 to 0, 1 to 1), weight = 14, styleIndex = 3),
        // 4 esquinas L-triminó
        PieceDef(6, "CornerTL", 2, 2, listOf(0 to 0, 0 to 1, 1 to 0), weight = 8, styleIndex = 4),
        PieceDef(7, "CornerTR", 2, 2, listOf(0 to 0, 0 to 1, 1 to 1), weight = 8, styleIndex = 4),
        PieceDef(8, "CornerBL", 2, 2, listOf(0 to 0, 1 to 0, 1 to 1), weight = 8, styleIndex = 4),
        PieceDef(9, "CornerBR", 2, 2, listOf(0 to 1, 1 to 0, 1 to 1), weight = 8, styleIndex = 4),
        // Tetraminós rectos
        PieceDef(10, "TetraH", 4, 1, listOf(0 to 0, 0 to 1, 0 to 2, 0 to 3), weight = 8, styleIndex = 5),
        PieceDef(11, "TetraV", 1, 4, listOf(0 to 0, 1 to 0, 2 to 0, 3 to 0), weight = 8, styleIndex = 5),
        // T / L / J / S / Z
        PieceDef(12, "TeeDown", 3, 2, listOf(0 to 0, 0 to 1, 0 to 2, 1 to 1), weight = 9, styleIndex = 6),
        PieceDef(13, "LShape", 2, 3, listOf(0 to 0, 1 to 0, 2 to 0, 2 to 1), weight = 8, styleIndex = 0),
        PieceDef(14, "JShape", 2, 3, listOf(0 to 1, 1 to 1, 2 to 0, 2 to 1), weight = 8, styleIndex = 2),
        PieceDef(15, "SShape", 3, 2, listOf(0 to 1, 0 to 2, 1 to 0, 1 to 1), weight = 7, styleIndex = 5),
        PieceDef(16, "ZShape", 3, 2, listOf(0 to 0, 0 to 1, 1 to 1, 1 to 2), weight = 7, styleIndex = 6),
        // Piezas grandes tácticas
        PieceDef(17, "PentaH", 5, 1, listOf(0 to 0, 0 to 1, 0 to 2, 0 to 3, 0 to 4), weight = 5, styleIndex = 1),
        PieceDef(18, "PentaV", 1, 5, listOf(0 to 0, 1 to 0, 2 to 0, 3 to 0, 4 to 0), weight = 5, styleIndex = 1),
        PieceDef(19, "Rect2x3", 3, 2, listOf(0 to 0, 0 to 1, 0 to 2, 1 to 0, 1 to 1, 1 to 2), weight = 6, styleIndex = 3),
        PieceDef(20, "Rect3x2", 2, 3, listOf(0 to 0, 0 to 1, 1 to 0, 1 to 1, 2 to 0, 2 to 1), weight = 6, styleIndex = 3),
        PieceDef(21, "Square3", 3, 3, listOf(
            0 to 0, 0 to 1, 0 to 2,
            1 to 0, 1 to 1, 1 to 2,
            2 to 0, 2 to 1, 2 to 2
        ), weight = 5, styleIndex = 4),
        PieceDef(22, "BigL", 3, 3, listOf(0 to 0, 1 to 0, 2 to 0, 2 to 1, 2 to 2), weight = 6, styleIndex = 0)
    )

    val BY_ID: Map<Int, PieceDef> = ALL.associateBy { it.id }

    fun get(id: Int): PieceDef = BY_ID[id] ?: error("Unknown piece id: $id")
}
