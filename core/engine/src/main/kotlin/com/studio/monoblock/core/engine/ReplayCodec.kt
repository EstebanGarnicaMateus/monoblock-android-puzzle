package com.studio.monoblock.core.engine

import java.security.MessageDigest

/**
 * Registro compacto de 2 bytes por jugada:
 * Byte 0: slot (2 bits) | row (3 bits) | col (3 bits)
 * Byte 1: deltaTimeTenths (0..255, décimas de segundo desde la jugada anterior)
 */
data class MoveRecord(
    val slot: Int,
    val row: Int,
    val col: Int,
    val deltaTenths: Int
)

data class VerificationResult(
    val valid: Boolean,
    val computedScore: Int,
    val maxCombo: Int,
    val moveCount: Int,
    val replayBytesCount: Int,
    val sha256Hex: String,
    val reason: String
)

object ReplayCodec {
    fun encode(moves: List<MoveRecord>): ByteArray {
        val out = ByteArray(moves.size * 2)
        for (i in moves.indices) {
            val m = moves[i]
            require(m.slot in 0..2 && m.row in 0..7 && m.col in 0..7) {
                "Move out of bounds: $m"
            }
            val header = ((m.slot and 0x3) shl 6) or ((m.row and 0x7) shl 3) or (m.col and 0x7)
            val delta = m.deltaTenths.coerceIn(0, 255)
            out[i * 2] = header.toByte()
            out[i * 2 + 1] = delta.toByte()
        }
        return out
    }

    fun decode(bytes: ByteArray): List<MoveRecord> {
        require(bytes.size % 2 == 0) { "Replay byte array length must be even" }
        val count = bytes.size / 2
        return List(count) { i ->
            val b0 = bytes[i * 2].toInt() and 0xFF
            val b1 = bytes[i * 2 + 1].toInt() and 0xFF
            MoveRecord(
                slot = (b0 shr 6) and 0x3,
                row = (b0 shr 3) and 0x7,
                col = b0 and 0x7,
                deltaTenths = b1
            )
        }
    }

    fun sha256Hex(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        return digest.joinToString("") { "%02x".format(it) }
    }
}

/**
 * Verificador autoritativo determinista: re-simula toda la partida a partir de la semilla
 * y los bytes del replay. Es la misma lógica que corre en la Edge Function del servidor.
 */
object ReplayVerifier {
    fun verify(
        rngInitial: Xoshiro256StarStar,
        initialBoardMask: ULong,
        moves: List<MoveRecord>,
        claimedScore: Int,
        catalog: List<PieceDef> = PieceCatalog.ALL
    ): VerificationResult {
        val bytes = ReplayCodec.encode(moves)
        val hash = ReplayCodec.sha256Hex(bytes)
        val rng = rngInitial.copy()
        val generator = ViableTrayGenerator(catalog)

        var board = initialBoardMask
        var score = 0
        var combo = 0
        var window = 0
        var maxCombo = 0
        var tray = generator.nextTray(board, rng, isFirstTurn = true).toMutableList<PieceDef?>()

        for ((idx, move) in moves.withIndex()) {
            if (move.slot !in 0..2) {
                return VerificationResult(false, score, maxCombo, moves.size, bytes.size, hash, "INVALID_SLOT_$idx")
            }
            val piece = tray[move.slot]
                ?: return VerificationResult(false, score, maxCombo, moves.size, bytes.size, hash, "EMPTY_SLOT_$idx")
            if (!BitboardEngine.canPlace(board, piece, move.row, move.col)) {
                return VerificationResult(false, score, maxCombo, moves.size, bytes.size, hash, "ILLEGAL_MOVE_$idx")
            }
            val outcome = BitboardEngine.applyPlacement(board, piece, move.row, move.col, combo, window)
            board = outcome.newBoardMask
            score += outcome.pointsAwarded
            combo = outcome.newComboStreak
            window = outcome.newStreakWindow
            if (combo > maxCombo) maxCombo = combo
            tray[move.slot] = null

            if (tray.all { it == null }) {
                tray = generator.nextTray(board, rng, isFirstTurn = false).toMutableList<PieceDef?>()
            }
        }

        val matches = score == claimedScore
        return VerificationResult(
            valid = matches,
            computedScore = score,
            maxCombo = maxCombo,
            moveCount = moves.size,
            replayBytesCount = bytes.size,
            sha256Hex = hash,
            reason = if (matches) "VERIFIED" else "SCORE_MISMATCH_${score}_VS_${claimedScore}"
        )
    }
}
