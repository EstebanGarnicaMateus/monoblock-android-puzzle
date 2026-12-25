package com.studio.monoblock.core.engine

enum class GameMode(val id: String, val dailyTargetScore: Int = 0) {
    CLASSIC("classic", 0),
    DAILY("daily", 3000)
}

data class PlacementOutcome(
    val newBoardMask: ULong,
    val placedMask: ULong,
    val clearedRowsMask: Int, // bits 0..7
    val clearedColsMask: Int, // bits 0..7
    val clearedLinesCount: Int,
    val clearedMask: ULong,
    val pointsAwarded: Int,
    val placementPoints: Int,
    val lineBonusPoints: Int,
    val allClearBonusPoints: Int,
    val newComboStreak: Int,
    val newStreakWindow: Int,
    val comboMultiplier: Double,
    val isAllClear: Boolean
)

data class ReviveClearOutcome(
    val newBoardMask: ULong,
    val clearedMask: ULong,
    val clearedCells: List<Pair<Int, Int>>
)

object BitboardEngine {
    const val GRID_SIZE = 8
    const val STREAK_WINDOW_TURNS = 3
    const val CENTER_4X4_MASK: ULong = 0x00003C3C3C3C0000UL

    val ROW_MASKS: ULongArray = ULongArray(GRID_SIZE) { r -> 0xFFUL shl (r * GRID_SIZE) }
    val COL_MASKS: ULongArray = ULongArray(GRID_SIZE) { c -> 0x0101010101010101UL shl c }

    fun cellIndex(row: Int, col: Int): Int = row * GRID_SIZE + col

    fun isCellOccupied(boardMask: ULong, row: Int, col: Int): Boolean {
        if (row !in 0 until GRID_SIZE || col !in 0 until GRID_SIZE) return false
        return (boardMask and (1UL shl cellIndex(row, col))) != 0UL
    }

    fun pieceMaskAt(piece: PieceDef, row: Int, col: Int): ULong {
        if (row < 0 || col < 0 || row + piece.height > GRID_SIZE || col + piece.width > GRID_SIZE) {
            return 0UL
        }
        var mask = 0UL
        for ((dr, dc) in piece.cells) {
            mask = mask or (1UL shl ((row + dr) * GRID_SIZE + (col + dc)))
        }
        return mask
    }

    fun canPlace(boardMask: ULong, piece: PieceDef, row: Int, col: Int): Boolean {
        val pm = pieceMaskAt(piece, row, col)
        return pm != 0UL && (boardMask and pm) == 0UL
    }

    /**
     * Vista previa en tiempo real de líneas que se limpiarían al soltar la pieza en (row, col).
     * Devuelve Pair(clearedRowsMask, clearedColsMask).
     */
    fun previewLines(boardMask: ULong, piece: PieceDef, row: Int, col: Int): Pair<Int, Int> {
        val pm = pieceMaskAt(piece, row, col)
        if (pm == 0UL || (boardMask and pm) != 0UL) return 0 to 0
        val afterPlace = boardMask or pm
        var rows = 0
        var cols = 0
        for (i in 0 until GRID_SIZE) {
            if ((afterPlace and ROW_MASKS[i]) == ROW_MASKS[i]) rows = rows or (1 shl i)
            if ((afterPlace and COL_MASKS[i]) == COL_MASKS[i]) cols = cols or (1 shl i)
        }
        return rows to cols
    }

    fun lineMultiMultiplier(totalLines: Int): Double = when (totalLines) {
        0 -> 0.0
        1 -> 1.0
        2 -> 1.5
        3 -> 2.2
        4 -> 3.0
        else -> 3.0 + 0.9 * (totalLines - 4)
    }

    fun comboMultiplierFor(comboStreak: Int): Double {
        if (comboStreak <= 0) return 1.0
        return 1.0 + 0.25 * minOf(comboStreak - 1, 12) + 0.10 * maxOf(0, comboStreak - 13)
    }

    fun applyPlacement(
        boardMask: ULong,
        piece: PieceDef,
        row: Int,
        col: Int,
        currentCombo: Int,
        currentStreakWindow: Int
    ): PlacementOutcome {
        val pm = pieceMaskAt(piece, row, col)
        require(pm != 0UL && (boardMask and pm) == 0UL) {
            "Illegal placement of ${piece.name} at ($row, $col)"
        }

        val afterPlace = boardMask or pm
        var rowsMask = 0
        var colsMask = 0
        var clearMask = 0UL
        var lr = 0
        var lc = 0

        for (i in 0 until GRID_SIZE) {
            if ((afterPlace and ROW_MASKS[i]) == ROW_MASKS[i]) {
                rowsMask = rowsMask or (1 shl i)
                clearMask = clearMask or ROW_MASKS[i]
                lr++
            }
            if ((afterPlace and COL_MASKS[i]) == COL_MASKS[i]) {
                colsMask = colsMask or (1 shl i)
                clearMask = clearMask or COL_MASKS[i]
                lc++
            }
        }

        val finalMask = afterPlace and clearMask.inv()
        val totalLines = lr + lc
        val nextCombo: Int
        val nextWindow: Int

        if (totalLines > 0) {
            nextCombo = if (currentStreakWindow > 0) currentCombo + 1 else 1
            nextWindow = STREAK_WINDOW_TURNS
        } else {
            nextWindow = (currentStreakWindow - 1).coerceAtLeast(0)
            nextCombo = if (nextWindow == 0) 0 else currentCombo
        }

        val multi = lineMultiMultiplier(totalLines)
        val comboMult = comboMultiplierFor(nextCombo)
        val placePts = piece.cells.size
        val lineBase = 10.0 * totalLines * multi
        val crossPts = if (lr > 0 && lc > 0) 15.0 * lr * lc else 0.0
        val lineBonusPts = if (totalLines > 0) ((lineBase + crossPts) * comboMult).toInt() else 0
        val isAllClear = totalLines > 0 && finalMask == 0UL
        val allClearPts = if (isAllClear) (300.0 * comboMult).toInt() else 0
        val totalPts = placePts + lineBonusPts + allClearPts

        return PlacementOutcome(
            newBoardMask = finalMask,
            placedMask = pm,
            clearedRowsMask = rowsMask,
            clearedColsMask = colsMask,
            clearedLinesCount = totalLines,
            clearedMask = clearMask,
            pointsAwarded = totalPts,
            placementPoints = placePts,
            lineBonusPoints = lineBonusPts,
            allClearBonusPoints = allClearPts,
            newComboStreak = nextCombo,
            newStreakWindow = nextWindow,
            comboMultiplier = comboMult,
            isAllClear = isAllClear
        )
    }

    /**
     * Comprueba si existe al menos una permutación válida para colocar todas las piezas de [tray]
     * simulando las limpiezas intermedias de filas/columnas.
     */
    fun hasValidSequence(boardMask: ULong, tray: List<PieceDef>): Boolean {
        if (tray.isEmpty()) return true
        for (i in tray.indices) {
            val piece = tray[i]
            val remaining = if (tray.size == 1) emptyList() else tray.filterIndexed { idx, _ -> idx != i }
            val maxR = GRID_SIZE - piece.height
            val maxC = GRID_SIZE - piece.width
            for (r in 0..maxR) {
                for (c in 0..maxC) {
                    val pm = pieceMaskAt(piece, r, c)
                    if ((boardMask and pm) == 0UL) {
                        val nextBoard = clearCompleted(boardMask or pm)
                        if (hasValidSequence(nextBoard, remaining)) return true
                    }
                }
            }
        }
        return false
    }

    fun hasAnyValidMove(boardMask: ULong, tray: List<PieceDef>): Boolean =
        tray.any { p ->
            (0..(GRID_SIZE - p.height)).any { r ->
                (0..(GRID_SIZE - p.width)).any { c -> canPlace(boardMask, p, r, c) }
            }
        }

    /**
     * Limpia la zona central 4x4 para el flujo de Rewarded Revive en Classic.
     */
    fun clearCenter4x4(boardMask: ULong): ReviveClearOutcome {
        val clearedMask = boardMask and CENTER_4X4_MASK
        val cells = mutableListOf<Pair<Int, Int>>()
        for (r in 2..5) {
            for (c in 2..5) {
                if (isCellOccupied(clearedMask, r, c)) {
                    cells.add(r to c)
                }
            }
        }
        return ReviveClearOutcome(
            newBoardMask = boardMask and CENTER_4X4_MASK.inv(),
            clearedMask = clearedMask,
            clearedCells = cells
        )
    }

    /**
     * Tablero inicial simétrico de 4 bloques para el Contrarreloj Diario.
     * Introduce decisión táctica inmediata desde el primer turno.
     */
    fun dailyInitialBoardMask(): ULong {
        var mask = 0UL
        val seeds = listOf(2 to 2, 2 to 5, 5 to 2, 5 to 5)
        for ((r, c) in seeds) {
            mask = mask or (1UL shl cellIndex(r, c))
        }
        return mask
    }

    fun clearCompleted(mask: ULong): ULong {
        var clear = 0UL
        for (i in 0 until GRID_SIZE) {
            if ((mask and ROW_MASKS[i]) == ROW_MASKS[i]) clear = clear or ROW_MASKS[i]
            if ((mask and COL_MASKS[i]) == COL_MASKS[i]) clear = clear or COL_MASKS[i]
        }
        return mask and clear.inv()
    }
}
