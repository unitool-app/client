package cx.m42.apps.morse

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MorseTest {

    @Test
    fun everyAlphabetIsWhole() {
        assertEquals(('A'..'Z').toSet(), Alphabet.Latin.codes.keys)
        assertEquals(('А'..'Я').toSet(), Alphabet.Cyrillic.codes.keys)
        assertEquals(('0'..'9').toSet(), Alphabet.Digits.codes.keys)
        for (alphabet in Alphabet.entries) {
            // The order of learning is the alphabet, each sign once.
            assertEquals(alphabet.codes.keys, alphabet.order.toSet(), alphabet.name)
            assertEquals(alphabet.codes.size, alphabet.order.length, alphabet.name)
            assertTrue(alphabet.codes.values.all { code -> code.isNotEmpty() && code.all { it == '.' || it == '-' } })
        }
    }

    @Test
    fun noTwoSignsShareACode() {
        for (letters in listOf(Alphabet.Latin, Alphabet.Cyrillic)) {
            val codes = letters.codes.values + Alphabet.Digits.codes.values
            assertEquals(codes.size, codes.toSet().size, letters.name)
        }
    }

    @Test
    fun theSignsEveryoneKnows() {
        assertEquals("...", codeOf('s'))
        assertEquals("---", codeOf('O'))
        assertEquals(".-.-", codeOf('я'))
        assertEquals(".", codeOf('ё'))
        assertEquals("-----", codeOf('0'))
        assertNull(codeOf('!'))
        assertEquals('Щ', signOf("--.-", Alphabet.Cyrillic))
        assertEquals('Q', signOf("--.-", Alphabet.Latin))
        assertEquals('7', signOf("--...", Alphabet.Cyrillic))
        assertNull(signOf("......", Alphabet.Latin))
        assertNull(signOf("", Alphabet.Latin))
    }

    @Test
    fun aTextBecomesSignsAndGaps() {
        assertEquals("··· −−− ···", encode("sos").written())
        assertEquals("·−−· ·−· ·· / −− ·· ·−· / −−··· ···−−", encode("  При,  мир!\n73 ").written())
        assertEquals(listOf(Token.Sign('Е', ".")), encode("ё"))
        assertEquals(emptyList(), encode(" ?! "))
    }

    @Test
    fun aDotAtTwelveWordsAMinuteIsATenthOfASecond() {
        val timing = Timing(12)
        assertEquals(100, timing.dot)
        assertEquals(300, timing.dash)
        assertEquals('.', timing.mark(199))
        assertEquals('-', timing.mark(200))
        // A speed nobody can set is still a speed.
        assertEquals(Timing(Timing.MAX_WPM).dot, Timing(1000).dot)
        assertEquals(Timing(Timing.MIN_WPM).dot, Timing(0).dot)
    }

    // ---------------------------------------------------------------- the chart

    @Test
    fun theLatinChartIsTheOneOnTheCard() {
        val tree = treeOf(Alphabet.Latin)
        fun at(sign: Char) = tree[Alphabet.Latin.codes.getValue(sign)]!!.let { it.col to it.row }

        // The top line: O M T — antenna — E I S H.
        assertEquals(listOf(-3 to 0, -2 to 0, -1 to 0), "OMT".map(::at))
        assertEquals(listOf(1 to 0, 2 to 0, 3 to 0, 4 to 0), "EISH".map(::at))
        // Left of the antenna a dot leads down: G under M, Z under G, Q beside G.
        assertEquals(-2 to 1, at('G'))
        assertEquals(-2 to 2, at('Z'))
        assertEquals(-3 to 1, at('Q'))
        // N hangs from T below everything M holds; K beside it, D under both of K's.
        assertEquals(-1 to 3, at('N'))
        assertEquals(-2 to 3, at('K'))
        assertEquals(-1 to 5, at('D'))
        // Right of it a dash leads down: V under S, J under W.
        assertEquals(3 to 1, at('V'))
        assertEquals(at('W').let { it.first to it.second + 1 }, at('J'))
        assertEquals(8, tree.cols)
        assertEquals(7, tree.rows)
    }

    @Test
    fun everyChartIsATreeWithNothingOnTopOfAnything() {
        for (alphabet in Alphabet.entries) {
            val tree = treeOf(alphabet)
            assertEquals(alphabet.codes.values.toSet(), tree.nodes.filter { it.sign != null }.map { it.code }.toSet(), alphabet.name)
            val cells = tree.nodes.map { it.col to it.row }
            assertEquals(cells.size, cells.toSet().size, "${alphabet.name}: two signs in one place")
            assertFalse(0 to 0 in cells, "${alphabet.name}: a sign on the antenna")

            for (node in tree.nodes) {
                val parent = tree.parent(node)
                val (fromCol, fromRow) = if (parent == null) 0 to 0 else parent.col to parent.row
                if (node.sideways) {
                    assertEquals(fromRow, node.row, "${alphabet.name} ${node.code}")
                    assertEquals(1, kotlin.math.abs(node.col - fromCol), "${alphabet.name} ${node.code}")
                } else {
                    assertEquals(fromCol, node.col, "${alphabet.name} ${node.code}")
                    assertTrue(node.row > fromRow, "${alphabet.name} ${node.code}")
                    // The line down to it crosses no other sign.
                    for (row in fromRow + 1 until node.row) assertFalse(node.col to row in cells, "${alphabet.name} ${node.code}")
                }
                // Dashes to the left of the antenna, dots to the right.
                assertEquals(node.code.first() == '-', node.col < 0, "${alphabet.name} ${node.code}")
            }
            println("${alphabet.name}: ${tree.cols} × ${tree.rows}")
        }
    }

    // ---------------------------------------------------------------- learning

    @Test
    fun aSignComesWhenTheOnesBeforeItAreKnown() {
        val latin = Alphabet.Latin
        var progress = Progress()
        assertEquals("ETIA", progress.known(latin))

        repeat(Progress.MASTERED) { for (sign in "ETI") progress = progress.answered(latin, sign, true) }
        assertEquals("ETIA", progress.known(latin))
        assertEquals(3, progress.learnt(latin))

        repeat(Progress.MASTERED - 1) { progress = progress.answered(latin, 'A', true) }
        progress = progress.answered(latin, 'A', false)
        assertEquals(0, progress.streak)
        assertEquals("ETIA", progress.known(latin))

        repeat(2) { progress = progress.answered(latin, 'A', true) }
        assertEquals("ETIAN", progress.known(latin))
        assertEquals(4, progress.learnt(latin))
        assertEquals(2, progress.streak)
        assertEquals(3 * Progress.MASTERED + 2, progress.best)
    }

    @Test
    fun theLastSignUnlocksNothing() {
        val digits = Alphabet.Digits
        var progress = Progress(unlocked = 10)
        repeat(Progress.MASTERED) { for (sign in digits.order) progress = progress.answered(digits, sign, true) }
        assertEquals(digits.order, progress.known(digits))
        assertEquals(10, progress.learnt(digits))
    }

    @Test
    fun aQuestionIsNeverTheOneBeforeAndIsAmongItsOptions() {
        val random = Random(7)
        for (alphabet in Alphabet.entries) {
            var previous: Char? = null
            repeat(200) {
                val sign = nextSign(alphabet, Progress(), previous, random)
                assertTrue(sign in Progress().known(alphabet))
                assertTrue(sign != previous)
                val options = optionsFor(alphabet, Progress(), sign, random)
                assertEquals(4, options.toSet().size)
                assertTrue(sign in options)
                assertNotNull(alphabet.codes[sign])
                previous = sign
            }
        }
    }
}
