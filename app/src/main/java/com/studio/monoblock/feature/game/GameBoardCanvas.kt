package com.studio.monoblock.feature.game

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import com.studio.monoblock.core.designsystem.BlockVisualRenderer
import com.studio.monoblock.core.designsystem.ColorblindMode
import com.studio.monoblock.core.designsystem.MonoblockPalette
import com.studio.monoblock.core.engine.BitboardEngine
import com.studio.monoblock.core.engine.PieceDef
import com.studio.monoblock.core.materials.ClearedCellSnapshot
import com.studio.monoblock.core.materials.MaterialAnimatorRegistry
import com.studio.monoblock.core.materials.MaterialClearAnimator
import com.studio.monoblock.core.materials.MaterialType
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

private class ActiveAnimation(
    val animator: MaterialClearAnimator,
    val startNanos: Long
)

/**
 * Lienzo unificado 60/120 FPS (tablero 8x8 + bandeja de 3 piezas).
 * Al compartir el mismo Canvas, el drag-and-drop es fluido y exacto sin saltos
 * entre vistas, con vista previa en tiempo real y resaltado predictivo de líneas.
 */
@Composable
fun GameBoardCanvas(
    boardMask: ULong,
    cellStyles: List<Int>,
    tray: List<PieceDef?>,
    palette: MonoblockPalette,
    material: MaterialType,
    colorblindMode: ColorblindMode,
    clearAnimationEvent: ClearAnimationRequest?,
    isInputBlocked: Boolean,
    showFps: Boolean,
    onFpsUpdated: (Int) -> Unit,
    onTryPlace: (slot: Int, row: Int, col: Int) -> Boolean,
    onHoverCell: (row: Int, col: Int) -> Unit,
    onDragEnded: () -> Unit,
    modifier: Modifier = Modifier
) {
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }

    // Estado de arrastre
    var draggingSlot by remember { mutableIntStateOf(-1) }
    var dragFingerPos by remember { mutableStateOf(Offset.Zero) }
    var hoverRow by remember { mutableIntStateOf(-1) }
    var hoverCol by remember { mutableIntStateOf(-1) }

    // Animaciones de limpieza activas
    val activeAnimations = remember { mutableStateListOf<ActiveAnimation>() }
    var frameNanos by remember { mutableLongStateOf(0L) }
    var lastHandledAnimId by remember { mutableLongStateOf(-1L) }

    // Geometría calculada al cambiar tamaño
    val geometry = remember(canvasSize) { computeLayout(canvasSize) }
    val currentBoardMask by rememberUpdatedState(boardMask)
    val currentTray by rememberUpdatedState(tray)
    val currentBlocked by rememberUpdatedState(isInputBlocked)
    val currentPalette by rememberUpdatedState(palette)
    val currentColorblind by rememberUpdatedState(colorblindMode)

    // Medición opcional de FPS
    var fpsFrameCount by remember { mutableIntStateOf(0) }
    var fpsWindowStartNanos by remember { mutableLongStateOf(0L) }
    var pulsePhase by remember { mutableFloatStateOf(0f) }

    // Disparo de animaciones de limpieza por material
    LaunchedEffect(clearAnimationEvent?.id, geometry) {
        val req = clearAnimationEvent ?: return@LaunchedEffect
        if (req.id == lastHandledAnimId || geometry.cellSize <= 0f) return@LaunchedEffect
        lastHandledAnimId = req.id

        val animator = MaterialAnimatorRegistry.create(req.material)
        val snapshots = req.cells.map { c ->
            val left = geometry.boardLeft + c.col * geometry.cellStep + geometry.cellGap * 0.5f
            val top = geometry.boardTop + c.row * geometry.cellStep + geometry.cellGap * 0.5f
            val sz = geometry.cellSize
            ClearedCellSnapshot(
                row = c.row,
                col = c.col,
                rect = Rect(left, top, left + sz, top + sz),
                baseColor = currentPalette.blockColor(c.styleIndex, currentColorblind),
                axis = c.axis,
                orderIndex = c.orderIndex
            )
        }
        animator.onStart(snapshots, req.seed)
        activeAnimations.add(ActiveAnimation(animator, System.nanoTime()))
    }

    // Bucle de frames 60/120 Hz solo cuando hay animaciones, arrastre con preview o medición FPS
    val needsLoop = activeAnimations.isNotEmpty() || draggingSlot >= 0 || showFps
    LaunchedEffect(needsLoop) {
        if (!needsLoop) return@LaunchedEffect
        while (true) {
            withFrameNanos { nanos ->
                frameNanos = nanos
                pulsePhase = ((nanos / 1_000_000L) % 900L) / 900f
                val iter = activeAnimations.iterator()
                while (iter.hasNext()) {
                    val anim = iter.next()
                    val elapsedMs = (nanos - anim.startNanos) / 1_000_000L
                    if (anim.animator.isFinished(elapsedMs)) {
                        iter.remove()
                    }
                }
                if (showFps) {
                    if (fpsWindowStartNanos == 0L) fpsWindowStartNanos = nanos
                    fpsFrameCount++
                    val dt = nanos - fpsWindowStartNanos
                    if (dt >= 500_000_000L) {
                        onFpsUpdated(((fpsFrameCount * 1_000_000_000L) / dt).toInt())
                        fpsFrameCount = 0
                        fpsWindowStartNanos = nanos
                    }
                }
            }
        }
    }

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .onSizeChanged { canvasSize = it }
            .pointerInput(geometry) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    if (currentBlocked || geometry.cellSize <= 0f) return@awaitEachGesture

                    val hitSlot = findTraySlot(down.position, geometry, currentTray)
                    if (hitSlot < 0) return@awaitEachGesture
                    val piece = currentTray.getOrNull(hitSlot) ?: return@awaitEachGesture

                    down.consume()
                    draggingSlot = hitSlot
                    dragFingerPos = down.position

                    fun updateHover(finger: Offset) {
                        val liftY = geometry.cellStep * 1.9f
                        val pieceCenter = Offset(finger.x, finger.y - liftY)
                        val rawCol = ((pieceCenter.x - geometry.boardLeft) / geometry.cellStep - piece.width / 2f).roundToInt()
                        val rawRow = ((pieceCenter.y - geometry.boardTop) / geometry.cellStep - piece.height / 2f).roundToInt()
                        if (rawRow in 0..(8 - piece.height) && rawCol in 0..(8 - piece.width)) {
                            if (rawRow != hoverRow || rawCol != hoverCol) {
                                hoverRow = rawRow
                                hoverCol = rawCol
                                if (BitboardEngine.canPlace(currentBoardMask, piece, rawRow, rawCol)) {
                                    onHoverCell(rawRow, rawCol)
                                }
                            }
                        } else {
                            hoverRow = -1
                            hoverCol = -1
                        }
                    }

                    updateHover(down.position)

                    var pointerUp = false
                    while (!pointerUp) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull() ?: break
                        if (!change.pressed) {
                            pointerUp = true
                            change.consume()
                        } else {
                            dragFingerPos = change.position
                            updateHover(change.position)
                            change.consume()
                        }
                    }

                    if (hoverRow >= 0 && hoverCol >= 0) {
                        onTryPlace(hitSlot, hoverRow, hoverCol)
                    }
                    draggingSlot = -1
                    hoverRow = -1
                    hoverCol = -1
                    onDragEnded()
                }
            }
    ) {
        if (geometry.cellSize <= 0f) return@Canvas
        // Leer frameNanos para invalidar en cada vsync durante animaciones
        val nowNanos = if (frameNanos == 0L) System.nanoTime() else frameNanos

        // 1. Fondo del marco del tablero 8x8
        val boardPad = geometry.cellGap * 1.8f
        drawRoundRect(
            color = palette.boardSurface,
            topLeft = Offset(geometry.boardLeft - boardPad, geometry.boardTop - boardPad),
            size = Size(geometry.boardSize + boardPad * 2f, geometry.boardSize + boardPad * 2f),
            cornerRadius = CornerRadius(geometry.cellSize * 0.32f, geometry.cellSize * 0.32f)
        )

        // Calcular preview de limpieza en tiempo real si se arrastra sobre posición válida
        val draggedPiece = if (draggingSlot in 0..2) tray.getOrNull(draggingSlot) else null
        val isHoverValid = draggedPiece != null && hoverRow >= 0 && hoverCol >= 0 &&
            BitboardEngine.canPlace(boardMask, draggedPiece, hoverRow, hoverCol)
        val (previewRowsMask, previewColsMask) = if (isHoverValid && draggedPiece != null) {
            BitboardEngine.previewLines(boardMask, draggedPiece, hoverRow, hoverCol)
        } else {
            0 to 0
        }
        val ghostMask = if (isHoverValid && draggedPiece != null) {
            BitboardEngine.pieceMaskAt(draggedPiece, hoverRow, hoverCol)
        } else {
            0UL
        }
        val pulse = 0.72f + 0.28f * sin(pulsePhase * Math.PI * 2.0).toFloat()
        val cr = geometry.cellSize * 0.16f

        // 2. Celdas vacías y bloques ocupados
        for (r in 0..7) {
            val rowWillClear = (previewRowsMask and (1 shl r)) != 0
            for (c in 0..7) {
                val colWillClear = (previewColsMask and (1 shl c)) != 0
                val willClear = rowWillClear || colWillClear

                val left = geometry.boardLeft + c * geometry.cellStep + geometry.cellGap * 0.5f
                val top = geometry.boardTop + r * geometry.cellStep + geometry.cellGap * 0.5f
                val rect = Rect(left, top, left + geometry.cellSize, top + geometry.cellSize)
                val idx = BitboardEngine.cellIndex(r, c)
                val occupied = (boardMask and (1UL shl idx)) != 0UL

                if (!occupied) {
                    drawRoundRect(
                        color = palette.cellEmpty,
                        topLeft = rect.topLeft,
                        size = rect.size,
                        cornerRadius = CornerRadius(cr, cr)
                    )
                    // Ghost preview de encaje válido
                    if ((ghostMask and (1UL shl idx)) != 0UL && draggedPiece != null) {
                        val ghostColor = palette.blockColor(draggedPiece.styleIndex, colorblindMode)
                        drawRoundRect(
                            color = ghostColor.copy(alpha = if (willClear) 0.55f else 0.34f),
                            topLeft = rect.topLeft,
                            size = rect.size,
                            cornerRadius = CornerRadius(cr, cr)
                        )
                        drawRoundRect(
                            color = palette.clearHighlight.copy(alpha = 0.55f),
                            topLeft = rect.topLeft,
                            size = rect.size,
                            cornerRadius = CornerRadius(cr, cr),
                            style = Stroke(width = 2f)
                        )
                    } else if (willClear) {
                        drawRoundRect(
                            color = palette.clearHighlight.copy(alpha = 0.16f * pulse),
                            topLeft = rect.topLeft,
                            size = rect.size,
                            cornerRadius = CornerRadius(cr, cr)
                        )
                    }
                } else {
                    val styleIdx = cellStyles.getOrElse(idx) { 0 }
                    BlockVisualRenderer.drawBlockCell(
                        scope = this,
                        rect = rect,
                        baseColor = palette.blockColor(styleIdx, colorblindMode),
                        styleIndex = styleIdx,
                        material = material,
                        colorblindMode = colorblindMode,
                        cornerRadiusPx = cr,
                        alpha = if (willClear) 0.90f + 0.10f * pulse else 1f,
                        isHighlightedForClear = willClear,
                        highlightBorderColor = palette.clearHighlight
                    )
                }
            }
        }

        // Borde luminoso en filas/columnas que se limpiarán al soltar
        for (r in 0..7) {
            if ((previewRowsMask and (1 shl r)) != 0) {
                val top = geometry.boardTop + r * geometry.cellStep
                drawRoundRect(
                    color = palette.clearHighlight.copy(alpha = 0.72f * pulse),
                    topLeft = Offset(geometry.boardLeft - 2f, top),
                    size = Size(geometry.boardSize + 4f, geometry.cellStep),
                    cornerRadius = CornerRadius(cr * 1.2f, cr * 1.2f),
                    style = Stroke(width = 3.2f)
                )
            }
        }
        for (c in 0..7) {
            if ((previewColsMask and (1 shl c)) != 0) {
                val left = geometry.boardLeft + c * geometry.cellStep
                drawRoundRect(
                    color = palette.clearHighlight.copy(alpha = 0.72f * pulse),
                    topLeft = Offset(left, geometry.boardTop - 2f),
                    size = Size(geometry.cellStep, geometry.boardSize + 4f),
                    cornerRadius = CornerRadius(cr * 1.2f, cr * 1.2f),
                    style = Stroke(width = 3.2f)
                )
            }
        }

        // 3. Bandeja inferior de 3 piezas
        for (slot in 0..2) {
            val slotRect = geometry.traySlots[slot]
            val piece = tray.getOrNull(slot)
            val fitsAnywhere = piece != null && BitboardEngine.hasAnyValidMove(boardMask, listOf(piece))

            // Fondo sutil de ranura de bandeja
            drawRoundRect(
                color = palette.boardSurface.copy(alpha = if (piece != null) 0.85f else 0.38f),
                topLeft = slotRect.topLeft,
                size = slotRect.size,
                cornerRadius = CornerRadius(18f, 18f)
            )
            if (piece == null || slot == draggingSlot) continue

            val maxDim = maxOf(piece.width, piece.height, 3)
            val miniStep = (min(slotRect.width, slotRect.height) * 0.78f) / maxDim.toFloat()
            val miniSize = miniStep * 0.88f
            val totalW = piece.width * miniStep
            val totalH = piece.height * miniStep
            val startX = slotRect.center.x - totalW * 0.5f
            val startY = slotRect.center.y - totalH * 0.5f
            val pieceAlpha = if (fitsAnywhere) 1f else 0.32f
            val color = palette.blockColor(piece.styleIndex, colorblindMode)

            for ((dr, dc) in piece.cells) {
                val rect = Rect(
                    left = startX + dc * miniStep + (miniStep - miniSize) * 0.5f,
                    top = startY + dr * miniStep + (miniStep - miniSize) * 0.5f,
                    right = startX + dc * miniStep + (miniStep + miniSize) * 0.5f,
                    bottom = startY + dr * miniStep + (miniStep + miniSize) * 0.5f
                )
                BlockVisualRenderer.drawBlockCell(
                    scope = this,
                    rect = rect,
                    baseColor = color,
                    styleIndex = piece.styleIndex,
                    material = material,
                    colorblindMode = colorblindMode,
                    cornerRadiusPx = miniSize * 0.16f,
                    alpha = pieceAlpha
                )
            }
        }

        // 4. Overlay de animaciones de limpieza por material (Lana / Mármol / Gelatina)
        for (anim in activeAnimations) {
            val elapsedMs = ((nowNanos - anim.startNanos) / 1_000_000L).coerceAtLeast(0L)
            anim.animator.draw(this, elapsedMs)
        }

        // 5. Pieza arrastrada elevada sobre el dedo a escala real 1:1
        if (draggedPiece != null && draggingSlot in 0..2) {
            val liftY = geometry.cellStep * 1.9f
            val center = Offset(dragFingerPos.x, dragFingerPos.y - liftY)
            val totalW = draggedPiece.width * geometry.cellStep
            val totalH = draggedPiece.height * geometry.cellStep
            val startX = center.x - totalW * 0.5f
            val startY = center.y - totalH * 0.5f
            val color = palette.blockColor(draggedPiece.styleIndex, colorblindMode)

            for ((dr, dc) in draggedPiece.cells) {
                val left = startX + dc * geometry.cellStep + geometry.cellGap * 0.5f
                val top = startY + dr * geometry.cellStep + geometry.cellGap * 0.5f
                val rect = Rect(left, top, left + geometry.cellSize, top + geometry.cellSize)
                // Sombra suave de elevación
                drawRoundRect(
                    color = Color.Black.copy(alpha = 0.16f),
                    topLeft = Offset(rect.left + 4f, rect.top + 8f),
                    size = rect.size,
                    cornerRadius = CornerRadius(cr, cr)
                )
                BlockVisualRenderer.drawBlockCell(
                    scope = this,
                    rect = rect,
                    baseColor = color,
                    styleIndex = draggedPiece.styleIndex,
                    material = material,
                    colorblindMode = colorblindMode,
                    cornerRadiusPx = cr,
                    alpha = 0.96f
                )
            }
        }
    }
}

private data class CanvasGeometry(
    val boardLeft: Float,
    val boardTop: Float,
    val boardSize: Float,
    val cellStep: Float,
    val cellGap: Float,
    val cellSize: Float,
    val traySlots: List<Rect>
) {
    companion object {
        val Empty = CanvasGeometry(0f, 0f, 0f, 0f, 0f, 0f, emptyList())
    }
}

private fun computeLayout(size: IntSize): CanvasGeometry {
    if (size.width <= 0 || size.height <= 0) return CanvasGeometry.Empty
    val w = size.width.toFloat()
    val h = size.height.toFloat()

    val sideMargin = w * 0.055f
    val maxBoardW = w - sideMargin * 2f
    val maxBoardH = h * 0.67f
    val boardSize = min(maxBoardW, maxBoardH)
    val boardLeft = (w - boardSize) * 0.5f
    val boardTop = (h * 0.03f).coerceAtLeast(12f)

    val cellStep = boardSize / 8f
    val cellGap = cellStep * 0.075f
    val cellSize = cellStep - cellGap

    val trayTop = boardTop + boardSize + (h - (boardTop + boardSize)) * 0.16f
    val trayBottom = (h - h * 0.035f).coerceAtLeast(trayTop + 80f)
    val trayH = (trayBottom - trayTop).coerceAtMost(boardSize * 0.36f)
    val trayGap = w * 0.028f
    val slotW = (boardSize - trayGap * 2f) / 3f

    val slots = (0..2).map { i ->
        val l = boardLeft + i * (slotW + trayGap)
        Rect(l, trayTop, l + slotW, trayTop + trayH)
    }

    return CanvasGeometry(
        boardLeft = boardLeft,
        boardTop = boardTop,
        boardSize = boardSize,
        cellStep = cellStep,
        cellGap = cellGap,
        cellSize = cellSize,
        traySlots = slots
    )
}

private fun findTraySlot(pos: Offset, geo: CanvasGeometry, tray: List<PieceDef?>): Int {
    for (i in geo.traySlots.indices) {
        if (tray.getOrNull(i) == null) continue
        val r = geo.traySlots[i]
        // Área táctil generosa alrededor de cada ranura
        val expanded = Rect(r.left - 14f, r.top - 22f, r.right + 14f, r.bottom + 26f)
        if (expanded.contains(pos)) return i
    }
    return -1
}
