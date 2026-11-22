package cx.m42.apps.morse

import kotlin.random.Random
import kotlinx.serialization.Serializable

/**
 * How far a person has got in one alphabet. Signs come in one at a time, shortest codes first
 * ([Alphabet.order]); the next one comes when every sign so far has been answered right
 * [MASTERED] times more often than wrong.
 */
@Serializable
internal data class Progress(
    val unlocked: Int = START,
    val scores: Map<String, Int> = emptyMap(),
    val streak: Int = 0,
    val best: Int = 0,
) {
    /** The signs in play. */
    fun known(alphabet: Alphabet): String = alphabet.order.take(unlocked.coerceIn(START, alphabet.order.length))

    fun score(sign: Char): Int = scores[sign.toString()] ?: 0

    /** How many signs are answered reliably. */
    fun learnt(alphabet: Alphabet): Int = alphabet.order.count { score(it) >= MASTERED }

    fun answered(alphabet: Alphabet, sign: Char, correct: Boolean): Progress {
        val score = if (correct) minOf(score(sign) + 1, MASTERED * 2) else maxOf(score(sign) - 1, 0)
        val next = copy(
            scores = scores + (sign.toString() to score),
            streak = if (correct) streak + 1 else 0,
            best = if (correct) maxOf(best, streak + 1) else best,
        )
        val all = next.known(alphabet)
        val more = all.length < alphabet.order.length && all.all { next.score(it) >= MASTERED }
        return if (more) next.copy(unlocked = all.length + 1) else next
    }

    companion object {
        /** Enough signs for a choice of four from the first question. */
        const val START = 4
        const val MASTERED = 3
    }
}

/** The next sign to ask: any of the known ones but [previous], the shaky ones more often. */
internal fun nextSign(alphabet: Alphabet, progress: Progress, previous: Char?, random: Random): Char {
    val pool = progress.known(alphabet).filter { it != previous }
    val weights = pool.map { 1 + (Progress.MASTERED - progress.score(it)).coerceAtLeast(0) * 2 }
    var pick = random.nextInt(weights.sum())
    for ((index, weight) in weights.withIndex()) {
        pick -= weight
        if (pick < 0) return pool[index]
    }
    return pool.last()
}

/** Four signs to choose from, [sign] among them, in no order. */
internal fun optionsFor(alphabet: Alphabet, progress: Progress, sign: Char, random: Random): List<Char> {
    val others = progress.known(alphabet).filter { it != sign }.toList().shuffled(random).take(3)
    return (others + sign).shuffled(random)
}
