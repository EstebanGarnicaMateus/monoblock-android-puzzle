package com.studio.monoblock.core.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BoardEngineTest {

    @Test
    fun rowClearAndAllClearBonusAreCalculatedCorrectly() {
        // Fill row 0 except col 7
        var mask = 0UL
        for (c in 0..6) mask = mask or (1UL shl BitboardEngine.cellIndex(0, c))
        val dot = PieceCatalog.get(0)

        val preview = BitboardEngine.previewLines(mask, dot, 0, 7)
        assertEquals(1, preview.first) // row 0 bit set
        assertEquals(0, preview.second)

        val outcome = BitboardEngine.applyPlacement(mask, dot, 0, 7, currentCombo = 0, currentStreakWindow = 0)
        assertTrue(outcome.isAllClear)
        assertEquals(0UL, outcome.newBoardMask)
        assertEquals(1, outcome.newComboStreak)
        assertEquals(3, outcome.newStreakWindow)
        // 1 place + 10 line + 300 all-clear = 311
        assertEquals(311, outcome.pointsAwarded)
    }

    @Test
    fun crossClearAppliesIntersectionAndMultiLineMultiplier() {
        var mask = 0UL
        for (i in 0..7) {
            if (i != 3) {
                mask = mask or (1UL shl BitboardEngine.cellIndex(3, i))
                mask = mask or (1UL shl BitboardEngine.cellIndex(i, 3))
            }
        }
        val dot = PieceCatalog.get(0)
        val outcome = BitboardEngine.applyPlacement(mask, dot, 3, 3, currentCombo = 1, currentStreakWindow = 2)

        assertEquals(2, outcome.clearedLinesCount)
        assertEquals(2, outcome.newComboStreak)
        // multi(2) = 1.5 -> lineBase = 30; cross = 15*1*1 = 15 -> 45 * 1.25 = 56.25 -> 56
        // + 1 place + all-clear floor(300 * 1.25) = 375
        assertEquals(1, outcome.placementPoints)
        assertEquals(56, outcome.lineBonusPoints)
        assertEquals(375, outcome.allClearBonusPoints)
        assertEquals(432, outcome.pointsAwarded)
    }

    @Test
    fun comboStreakDecaysAfterThreeNonClearingTurns() {
        val dot = PieceCatalog.get(0)
        val o1 = BitboardEngine.applyPlacement(0UL, dot, 0, 0, currentCombo = 4, currentStreakWindow = 3)
        assertEquals(4, o1.newComboStreak)
        assertEquals(2, o1.newStreakWindow)

        val o2 = BitboardEngine.applyPlacement(o1.newBoardMask, dot, 0, 1, o1.newComboStreak, o1.newStreakWindow)
        assertEquals(4, o2.newComboStreak)
        assertEquals(1, o2.newStreakWindow)

        val o3 = BitboardEngine.applyPlacement(o2.newBoardMask, dot, 0, 2, o2.newComboStreak, o2.newStreakWindow)
        assertEquals(0, o3.newComboStreak)
        assertEquals(0, o3.newStreakWindow)
    }

    @Test
    fun dailySeedIsDeterministicAcrossInstances() {
        val r1 = Xoshiro256StarStar.fromDailyDate("2026-12-20")
        val r2 = Xoshiro256StarStar.fromDailyDate("2026-12-20")
        val r3 = Xoshiro256StarStar.fromDailyDate("2026-12-21")

        val seq1 = List(10) { r1.nextULong() }
        val seq2 = List(10) { r2.nextULong() }
        val seq3 = List(10) { r3.nextULong() }

        assertEquals(seq1, seq2)
        assertTrue(seq1 != seq3)
    }

    @Test
    fun center4x4ReviveClearsOnlyInnerCells() {
        val full = ULong.MAX_VALUE
        val outcome = BitboardEngine.clearCenter4x4(full)
        assertEquals(16, outcome.clearedCells.size)
        assertEquals(48, outcome.newBoardMask.countOneBits())
        assertFalse(BitboardEngine.isCellOccupied(outcome.newBoardMask, 3, 3))
        assertTrue(BitboardEngine.isCellOccupied(outcome.newBoardMask, 0, 0))
        assertTrue(BitboardEngine.isCellOccupied(outcome.newBoardMask, 7, 7))
    }

    @Test
    fun viableTrayGeneratorProducesPlayableTraysOnHealthyBoard() {
        val rng = Xoshiro256StarStar.fromSeed(42L)
        val gen = ViableTrayGenerator()
        val initial = BitboardEngine.dailyInitialBoardMask()
        repeat(20) {
            val tray = gen.nextTray(initial, rng)
            assertEquals(3, tray.size)
            assertTrue(BitboardEngine.hasValidSequence(initial, tray))
        }
    }

    @Test
    fun replayCodecAndVerifierRoundTripAndRejectTampering() {
        val rng = Xoshiro256StarStar.fromDailyDate("2026-12-20")
        val gen = ViableTrayGenerator()
        var board = BitboardEngine.dailyInitialBoardMask()
        val tray = gen.nextTray(board, rng.copy(), isFirstTurn = true)
        val rngSim = rng.copy()
        val actualTray = gen.nextTray(board, rngSim, isFirstTurn = true)
        assertEquals(tray.map { it.id }, actualTray.map { it.id })

        val moves = mutableListOf<MoveRecord>()
        var score = 0
        var combo = 0
        var window = 0
        for (slot in 0..2) {
            val p = actualTray[slot]
            var placed = false
            outer@ for (r in 0..(8 - p.height)) {
                for (c in 0..(8 - p.width)) {
                    if (BitboardEngine.canPlace(board, p, r, c)) {
                        val out = BitboardEngine.applyPlacement(board, p, r, c, combo, window)
                        board = out.newBoardMask
                        score += out.pointsAwarded
                        combo = out.newComboStreak
                        window = out.newStreakWindow
                        moves.add(MoveRecord(slot, r, c, deltaTenths = 5))
                        placed = true
                        break@outer
                    }
                }
            }
            assertTrue("Should place slot $slot", placed)
        }

        val encoded = ReplayCodec.encode(moves)
        assertEquals(6, encoded.size)
        assertEquals(moves, ReplayCodec.decode(encoded))

        val ok = ReplayVerifier.verify(
            rngInitial = Xoshiro256StarStar.fromDailyDate("2026-12-20"),
            initialBoardMask = BitboardEngine.dailyInitialBoardMask(),
            moves = moves,
            claimedScore = score
        )
        assertTrue(ok.valid)
        assertEquals(score, ok.computedScore)

        val tampered = ReplayVerifier.verify(
            rngInitial = Xoshiro256StarStar.fromDailyDate("2026-12-20"),
            initialBoardMask = BitboardEngine.dailyInitialBoardMask(),
            moves = moves,
            claimedScore = score + 500
        )
        assertFalse(tampered.valid)
    }
}
