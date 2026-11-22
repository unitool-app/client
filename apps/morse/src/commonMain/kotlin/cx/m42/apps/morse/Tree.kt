package cx.m42.apps.morse

/**
 * One place on the chart: the sign reached by [code], and where it is drawn. [col] counts from the
 * antenna — negative to the left, where the dashes go — and [row] down from the top line.
 */
internal data class TreeNode(
    val code: String,
    /** Null for a place on the way to a sign that is not a sign itself (`....` on the way to 4 and 5). */
    val sign: Char?,
    val col: Int,
    val row: Int,
    /** True when the last mark led sideways, so a dash lies flat; false when it led down. */
    val sideways: Boolean,
)

/** The chart of an alphabet, laid out on a grid. */
internal class Tree(val nodes: List<TreeNode>) {
    val minCol: Int = nodes.minOf { it.col }
    val maxCol: Int = nodes.maxOf { it.col }
    val rows: Int = nodes.maxOf { it.row } + 1
    val cols: Int = maxCol - minCol + 1

    private val byCode = nodes.associateBy { it.code }

    operator fun get(code: String): TreeNode? = byCode[code]

    /** The place a node hangs from; the antenna (null) for the first mark. */
    fun parent(node: TreeNode): TreeNode? = byCode[node.code.dropLast(1)]
}

/**
 * The chart the way it is etched on the pocket cards: the antenna in the middle of the top line,
 * dashes to its left and dots to its right. On the left half a dash is a step further left and a
 * dot a step down; on the right half a dot is a step further right and a dash a step down. Reading
 * a sign is walking from the antenna to it.
 *
 * Nothing is placed by hand: a branch that would run into its neighbour is hung lower, which for
 * the Latin alphabet gives the card's own picture, and for Russian and the digits one of the same kind.
 */
internal fun treeOf(alphabet: Alphabet): Tree {
    val signs = alphabet.signs
    val codes = buildSet {
        for (code in signs.keys) for (length in 1..code.length) add(code.take(length))
    }

    /** A branch laid out from its own top corner: `across` steps away from the antenna, `down` rows. */
    class Branch(val code: String, val places: List<Triple<String, Int, Int>>, val across: Int, val down: Int)

    fun branch(code: String, ahead: Char, turn: Char): Branch {
        val straight = (code + ahead).takeIf { it in codes }?.let { branch(it, ahead, turn) }
        val below = (code + turn).takeIf { it in codes }?.let { branch(it, ahead, turn) }
        // The one below hangs right under, unless both spread — then under everything the straight one has.
        val drop = if (straight != null && below != null && straight.down > 1 && below.across > 1) straight.down else 1
        val places = buildList {
            add(Triple(code, 0, 0))
            straight?.places?.forEach { (c, x, y) -> add(Triple(c, x + 1, y)) }
            below?.places?.forEach { (c, x, y) -> add(Triple(c, x, y + drop)) }
        }
        return Branch(
            code = code,
            places = places,
            across = maxOf(1 + (straight?.across ?: 0), below?.across ?: 0),
            down = maxOf(straight?.down ?: 1, if (below != null) drop + below.down else 1),
        )
    }

    val nodes = buildList {
        for ((first, ahead, turn, direction) in listOf(Half('-', '-', '.', -1), Half('.', '.', '-', 1))) {
            if (first.toString() !in codes) continue
            for ((code, x, y) in branch(first.toString(), ahead, turn).places) {
                add(TreeNode(code, signs[code], col = direction * (x + 1), row = y, sideways = code.last() == ahead))
            }
        }
    }
    return Tree(nodes)
}

private data class Half(val first: Char, val ahead: Char, val turn: Char, val direction: Int)
