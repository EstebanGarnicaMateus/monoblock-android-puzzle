package com.studio.monoblock.core.engine

import java.security.MessageDigest

/**
 * PRNG determinista Xoshiro256** de 256 bits.
 * Reproducible de forma exacta en cliente Kotlin y verificador de servidor.
 */
class Xoshiro256StarStar(
    private var s0: ULong,
    private var s1: ULong,
    private var s2: ULong,
    private var s3: ULong
) {
    init {
        if (s0 == 0UL && s1 == 0UL && s2 == 0UL && s3 == 0UL) {
            s0 = 0x9E3779B97F4A7C15UL
            s1 = 0xBF58476D1CE4E5B9UL
            s2 = 0x94D049BB133111EBUL
            s3 = 0xD6E8FEB86659FD93UL
        }
    }

    fun nextULong(): ULong {
        val result = (s1 * 5UL).rotateLeft(7) * 9UL
        val t = s1 shl 17
        s2 = s2 xor s0
        s3 = s3 xor s1
        s1 = s1 xor s2
        s0 = s0 xor s3
        s2 = s2 xor t
        s3 = s3.rotateLeft(45)
        return result
    }

    fun nextInt(bound: Int): Int {
        require(bound > 0) { "bound must be positive" }
        return (nextULong() % bound.toULong()).toInt()
    }

    fun snapshot(): LongArray = longArrayOf(s0.toLong(), s1.toLong(), s2.toLong(), s3.toLong())

    fun copy(): Xoshiro256StarStar = Xoshiro256StarStar(s0, s1, s2, s3)

    companion object {
        private fun splitMix64(state: ULong): Pair<ULong, ULong> {
            val nextState = state + 0x9E3779B97F4A7C15UL
            var z = nextState
            z = (z xor (z shr 30)) * 0xBF58476D1CE4E5B9UL
            z = (z xor (z shr 27)) * 0x94D049BB133111EBUL
            z = z xor (z shr 31)
            return nextState to z
        }

        fun fromSeed(seed: Long): Xoshiro256StarStar {
            var st = seed.toULong()
            val r0 = splitMix64(st); st = r0.first
            val r1 = splitMix64(st); st = r1.first
            val r2 = splitMix64(st); st = r2.first
            val r3 = splitMix64(st)
            return Xoshiro256StarStar(r0.second, r1.second, r2.second, r3.second)
        }

        fun fromSnapshot(state: LongArray): Xoshiro256StarStar {
            require(state.size == 4) { "Snapshot must contain 4 longs" }
            return Xoshiro256StarStar(
                state[0].toULong(),
                state[1].toULong(),
                state[2].toULong(),
                state[3].toULong()
            )
        }

        fun fromDailyDate(utcDateIso: String): Xoshiro256StarStar {
            val digest = MessageDigest.getInstance("SHA-256")
                .digest("MONOBLOCK_DAILY_v1|$utcDateIso".toByteArray(Charsets.UTF_8))
            fun readU64(offset: Int): ULong {
                var v = 0UL
                for (i in 0 until 8) {
                    v = (v shl 8) or digest[offset + i].toUByte().toULong()
                }
                return v
            }
            return Xoshiro256StarStar(readU64(0), readU64(8), readU64(16), readU64(24))
        }

        fun dailySeedHex(utcDateIso: String): String {
            val digest = MessageDigest.getInstance("SHA-256")
                .digest("MONOBLOCK_DAILY_v1|$utcDateIso".toByteArray(Charsets.UTF_8))
            return digest.joinToString("") { "%02x".format(it) }
        }
    }
}

/**
 * Generador de bandeja de 3 piezas: "aleatoriedad pura con viabilidad mínima".
 * - Densidad < 72%: hasta 8 re-rolls deterministas para evitar deadlocks matemáticos injustos.
 * - Densidad >= 72%: RNG puro (sin rescate), salvo en el primer turno de la partida.
 */
class ViableTrayGenerator(private val catalog: List<PieceDef> = PieceCatalog.ALL) {
    private val totalWeight: Int = catalog.sumOf { it.weight }

    companion object {
        const val VIABILITY_DENSITY_THRESHOLD = 0.72
        const val MAX_REROLLS = 8
    }

    fun nextTray(
        boardMask: ULong,
        rng: Xoshiro256StarStar,
        isFirstTurn: Boolean = false
    ): List<PieceDef> {
        val occupancy = boardMask.countOneBits() / 64.0
        val maxRerolls = if (occupancy < VIABILITY_DENSITY_THRESHOLD || isFirstTurn) MAX_REROLLS else 0
        var candidate = drawPureThree(rng)
        var attempts = 0
        while (attempts < maxRerolls && !BitboardEngine.hasValidSequence(boardMask, candidate)) {
            candidate = drawPureThree(rng)
            attempts++
        }
        return candidate
    }

    private fun drawPureThree(rng: Xoshiro256StarStar): List<PieceDef> = List(3) {
        var roll = rng.nextInt(totalWeight)
        catalog.first { piece ->
            roll -= piece.weight
            roll < 0
        }
    }
}
