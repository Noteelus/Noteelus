package com.melanoxy.noteelus.notee

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.pow

// Formulas, as ${budget - sum(courses.total)} or =qté * prix in a cell (4.7). A formula is read once
// into steps that a stack of values runs through, so computing it never calls itself, however long
// the formula is. Reading calls itself once for each level of (, [, not, -, ^ or call, and stops at 64

// What a formula gives
sealed interface NoteeData {

    // typed: the number as the note writes it, as 1,20, shown so. decimals: what round(x, n) asked
    data class Number(val value: Double, val typed: String? = null, val decimals: Int? = null) : NoteeData

    data class Text(val text: String) : NoteeData

    data class Bool(val value: Boolean) : NoteeData

    // A list, as a column. Two lists are the same only when they are one list, so that what a
    // function computed of a list is found again for it
    class Items(val items: List<NoteeData>) : NoteeData

    // An object of JSON or a row of a table. The keys of a row are its column names, in small
    // letters, and are compared in any case; the keys of JSON are compared exactly
    class Record(val fields: Map<String, NoteeData>, val ignoresCase: Boolean) : NoteeData {
        fun fieldOf(key: String) = fields[if (ignoresCase) key.lowercase() else key]
    }

    // An empty cell or field: what is computed of it is empty, and it shows as nothing
    data object Empty : NoteeData

    // The value of an api before its first answer on this device: what is computed of it waits too,
    // and it shows « … »
    data object Waiting : NoteeData

    // A chip in place of the value: what went wrong, and what it names
    data class Error(val problem: NoteeFormulaProblem, val args: List<String> = emptyList()) : NoteeData
}

// Why a formula gives no value, with the code its chip starts with
enum class NoteeFormulaProblem(val code: String) {
    UnknownName("#NOM?"), // [the name], as budjet in ${budjet}, a key or a place of a list
    UnknownFunction("#NOM?"), // [the function]
    Cycle("#CYCLE"), // a value that reads itself, through other values or not
    DivisionByZero("#DIV/0"),
    NotANumber("#TYPE"), // [the value]
    NotANumberWithAUnit("#TYPE"), // [the value, its unit], as 1.20 €
    NotYesOrNo("#TYPE"), // [the value] where and, or, not or if want true or false
    NotAList("#TYPE"), // [the value], as 5 in len(5)
    DecimalComma("#SYNTAX"), // [the number], as 1,5: a point, or a space after the comma
    TooDeep("#SYNTAX"), // more than 64 levels of (, [, not, -, ^ or calls
    NeverClosed("#SYNTAX"), // [the (, the [ or the quote]
    Unreadable("#SYNTAX"), // [what the formula cannot go on with]
    IsANote("#TYPE"), // [the name of a ::note line], read alone: $annuel and not $annuel.epargne
    OtherNoteApi("#NOM?"), // an api of a linked note, never read
    LinkNotFollowed("#NOM?"), // [the name of the linked note], whose value reads a third note
    NoteAbsent("#NOM?"), // [the name of a ::note line] whose note is not on this device
    NoteLocked("#NOM?"), // [the name of a ::note line] whose note is in a locked encrypted container
}

// The names a formula reads: the values of a note, and in a cell the columns of its row first
abstract class NoteeNames(
    // What a function computed of a list, kept for all the formulas of a note: each row that reads
    // sum(t.prix) does not add the column again
    internal val ofLists: MutableMap<Pair<NoteeFunction, NoteeData.Items>, NoteeData> = HashMap(),
) {
    // The value of a name, compared in any case, or null when nothing has that name
    abstract fun valueOf(name: String): NoteeData?

    // The list of the column of a table, as courses.total, or null when no table of that name has
    // that column
    open fun columnOf(table: String, column: String): NoteeData? = null
}

// A name a formula reads, with the key just after it: courses.total reads courses, then total
data class NoteeFormulaName(val name: String, val key: String?)

// A formula once read: its steps and the names it reads, or why it cannot be read
class NoteeFormula internal constructor(
    internal val steps: List<NoteeStep>,
    val names: List<NoteeFormulaName>,
    val error: NoteeData.Error?,
)

// The functions of Notee 1, a closed list: a name before ( is always one of them
enum class NoteeFunction { Sum, Avg, Min, Max, Count, Round, Abs, Floor, Ceil, If, Len, Upper, Lower }

private val FUNCTIONS = NoteeFunction.entries.associateBy { it.name.lowercase() }

// The words a formula keeps, never names: true, false, and, or and not have a meaning; null, in and
// mod are kept for later
private val KEPT_WORDS = setOf("null", "in", "mod")

private const val MAX_FORMULA_DEPTH = 64

internal sealed interface NoteeStep {
    class Push(val value: NoteeData) : NoteeStep
    // keyAfter: the key read just after the name, which can name a column of a table of that name
    class Name(val name: String, val keyAfter: String?) : NoteeStep
    class Key(val key: String) : NoteeStep
    data object Index : NoteeStep
    class MakeList(val size: Int) : NoteeStep
    class Call(val function: NoteeFunction, val size: Int) : NoteeStep
    data object Negate : NoteeStep
    data object Not : NoteeStep
    class Binary(val operator: String) : NoteeStep
    // and and or: when the left side decides, its value is the value, and the steps go on at end
    class Decides(val isAnd: Boolean, var end: Int = -1) : NoteeStep
    data object IsYesOrNo : NoteeStep
    // if(c, a, b): on to a when c is true, to orElse when it is false
    class If(var orElse: Int = -1, var end: Int = -1) : NoteeStep
    class Jump(var to: Int = -1) : NoteeStep
}

// Reads a formula: the text between ${ and }, or after the = of a cell
fun readNoteeFormula(source: String): NoteeFormula {
    return try {
        val reader = FormulaReader(tokensOf(source))
        reader.read()
        NoteeFormula(reader.steps, reader.names, null)
    } catch (stop: FormulaStop) {
        NoteeFormula(emptyList(), emptyList(), stop.error)
    }
}

private class FormulaStop(val error: NoteeData.Error) : Exception()

private fun stop(problem: NoteeFormulaProblem, vararg args: String): Nothing = throw FormulaStop(NoteeData.Error(problem, args.toList()))

private class Token(val kind: Kind, val text: String, val number: Double = 0.0) {
    enum class Kind { Number, Text, Name, Symbol, End }
}

private class FormulaReader(private val tokens: List<Token>) {

    val steps = mutableListOf<NoteeStep>()
    val names = mutableListOf<NoteeFormulaName>()
    private var at = 0
    private var depth = 0
    // The ( and [ open where the formula is read, so that one its end leaves open says so
    private val openers = ArrayList<String>()

    private val token get() = tokens[at]

    private fun isSymbol(symbol: String) = token.kind == Token.Kind.Symbol && token.text == symbol

    private fun isWord(word: String) = token.kind == Token.Kind.Name && token.text.equals(word, ignoreCase = true)

    private fun expect(symbol: String, opener: String) {
        if (token.kind == Token.Kind.End) stop(NoteeFormulaProblem.NeverClosed, opener)
        if (!isSymbol(symbol)) stop(NoteeFormulaProblem.Unreadable, token.text)
        at++
        openers.removeAt(openers.lastIndex)
    }

    private fun open(opener: String) {
        openers += opener
        at++
    }

    fun read() {
        if (token.kind == Token.Kind.End) stop(NoteeFormulaProblem.Unreadable, "")
        expression(0)
        if (token.kind != Token.Kind.End) stop(NoteeFormulaProblem.Unreadable, token.text)
    }

    // One more level of (, [, not, -, ^ or call, up to the cap
    private inline fun deeper(read: () -> Unit) {
        if (++depth > MAX_FORMULA_DEPTH) stop(NoteeFormulaProblem.TooDeep)
        read()
        depth--
    }

    // How strongly an operator holds its sides: or 1, and 2, the comparisons 4, + and - 5, *, / and
    // % 6, ^ 8. not (3) and the - before a value (7) come before a value. 0 for no operator
    private fun powerOf(token: Token): Int = when {
        token.kind == Token.Kind.Name && token.text.equals("or", ignoreCase = true) -> 1
        token.kind == Token.Kind.Name && token.text.equals("and", ignoreCase = true) -> 2
        token.kind != Token.Kind.Symbol -> 0
        token.text in COMPARISONS -> 4
        token.text == "+" || token.text == "-" -> 5
        token.text == "*" || token.text == "/" || token.text == "%" -> 6
        token.text == "^" -> 8
        else -> 0
    }

    // The operators that hold their sides at least as strongly as minPower, from left to right.
    // Only ^ reads its right side by calling itself, so 1 + 1 + … never goes deeper
    private fun expression(minPower: Int) {
        prefix()
        while (true) {
            val power = powerOf(token)
            if (power == 0 || power < minPower) return
            val operator = token.text.lowercase()
            at++
            when {
                operator == "and" || operator == "or" -> {
                    val decides = NoteeStep.Decides(isAnd = operator == "and")
                    steps += decides
                    expression(power + 1)
                    steps += NoteeStep.IsYesOrNo
                    decides.end = steps.size
                }
                // -2^2 is -4 and 2^3^2 is 512: the right side of ^ is a value with its - or not
                operator == "^" -> {
                    deeper { expression(7) }
                    steps += NoteeStep.Binary("^")
                }
                else -> {
                    expression(power + 1)
                    steps += NoteeStep.Binary(operator)
                    // a < b < c means nothing
                    if (power == 4 && powerOf(token) == 4) stop(NoteeFormulaProblem.Unreadable, token.text)
                }
            }
        }
    }

    private fun prefix() {
        when {
            isWord("not") -> {
                at++
                deeper { expression(3) }
                steps += NoteeStep.Not
            }
            isSymbol("-") -> {
                at++
                deeper { expression(7) }
                steps += NoteeStep.Negate
            }
            else -> {
                primary()
                postfix()
            }
        }
    }

    private fun primary() {
        val token = token
        when (token.kind) {
            Token.Kind.End -> if (openers.isEmpty()) stop(NoteeFormulaProblem.Unreadable, "") else stop(NoteeFormulaProblem.NeverClosed, openers.last())
            Token.Kind.Number -> {
                at++
                steps += NoteeStep.Push(NoteeData.Number(token.number))
            }
            Token.Kind.Text -> {
                at++
                steps += NoteeStep.Push(NoteeData.Text(token.text))
            }
            Token.Kind.Name -> {
                at++
                val word = token.text.lowercase()
                when {
                    word == "true" || word == "false" -> steps += NoteeStep.Push(NoteeData.Bool(word == "true"))
                    word in KEPT_WORDS || word == "and" || word == "or" || word == "not" -> stop(NoteeFormulaProblem.Unreadable, token.text)
                    isSymbol("(") -> call(token.text)
                    else -> {
                        val key = if (isSymbol(".") && tokens[at + 1].kind == Token.Kind.Name) tokens[at + 1].text else null
                        names += NoteeFormulaName(token.text, key)
                        steps += NoteeStep.Name(token.text, key)
                    }
                }
            }
            Token.Kind.Symbol -> when (token.text) {
                "(" -> {
                    open("(")
                    deeper { expression(0) }
                    expect(")", "(")
                }
                "[" -> {
                    open("[")
                    deeper { steps += NoteeStep.MakeList(listedUntil("]", "[")) }
                }
                else -> stop(NoteeFormulaProblem.Unreadable, token.text)
            }
        }
    }

    // .key and [index] after a value, as meteo.hourly.time or x["1h"]
    private fun postfix() {
        while (true) {
            when {
                isSymbol(".") -> {
                    at++
                    if (token.kind != Token.Kind.Name) stop(NoteeFormulaProblem.Unreadable, ".")
                    steps += NoteeStep.Key(token.text)
                    at++
                }
                isSymbol("[") -> {
                    open("[")
                    deeper { expression(0) }
                    expect("]", "[")
                    steps += NoteeStep.Index
                }
                else -> return
            }
        }
    }

    // The values from here to the closing symbol, between commas: how many there are
    private fun listedUntil(closing: String, opener: String): Int {
        if (isSymbol(closing)) {
            at++
            openers.removeAt(openers.lastIndex)
            return 0
        }
        var size = 0
        while (true) {
            expression(0)
            size++
            if (isSymbol(",")) at++ else break
        }
        expect(closing, opener)
        return size
    }

    // A call: the name of a function, then its values between ( and ). if computes only the side it
    // needs, so if(nb == 0, 0, total / nb) is 0 when nb is 0
    private fun call(typed: String) {
        val function = FUNCTIONS[typed.lowercase()] ?: stop(NoteeFormulaProblem.UnknownFunction, typed)
        open("(")
        deeper {
            if (function != NoteeFunction.If) {
                val size = listedUntil(")", "(")
                if (size == 0 || (size > 1 && function in ONE_VALUE)) stop(NoteeFormulaProblem.Unreadable, "$typed(")
                if (function == NoteeFunction.Round && size > 2) stop(NoteeFormulaProblem.Unreadable, "$typed(")
                steps += NoteeStep.Call(function, size)
                return@deeper
            }
            val test = NoteeStep.If()
            val jump = NoteeStep.Jump()
            expression(0)
            steps += test
            if (!isSymbol(",")) stop(NoteeFormulaProblem.Unreadable, "$typed(")
            at++
            expression(0)
            steps += jump
            test.orElse = steps.size
            if (!isSymbol(",")) stop(NoteeFormulaProblem.Unreadable, "$typed(")
            at++
            expression(0)
            expect(")", "(")
            test.end = steps.size
            jump.to = steps.size
        }
    }
}

private val COMPARISONS = setOf("==", "!=", "<", "<=", ">", ">=")
private val ONE_VALUE = setOf(NoteeFunction.Abs, NoteeFunction.Floor, NoteeFunction.Ceil, NoteeFunction.Len, NoteeFunction.Upper, NoteeFunction.Lower)
private val SYMBOLS = listOf("==", "!=", "<=", ">=", "<", ">", "+", "-", "*", "/", "%", "^", "(", ")", "[", "]", ",", ".")

// The words, numbers, strings and symbols of a formula, in one scan, then an End. A $ just before a
// name is left out: ${$budget * 2} reads budget. A , between two digits is a decimal comma
private fun tokensOf(source: String): List<Token> {
    val tokens = mutableListOf<Token>()
    var index = 0
    while (index < source.length) {
        val char = source[index]
        when {
            char.isNoteeSpace() -> index++
            char in '0'..'9' -> {
                val start = index
                while (index < source.length && source[index] in '0'..'9') index++
                if (index + 1 < source.length && source[index] == '.' && source[index + 1] in '0'..'9') {
                    index++
                    while (index < source.length && source[index] in '0'..'9') index++
                }
                // 1,5 is no list of two numbers: it is a comma written for a point
                if (index + 1 < source.length && source[index] == ',' && source[index + 1] in '0'..'9') {
                    var digits = index + 1
                    while (digits < source.length && source[digits] in '0'..'9') digits++
                    stop(NoteeFormulaProblem.DecimalComma, source.substring(start, digits))
                }
                // 2t is neither a number nor a name
                if (index < source.length && (source[index].isLetter() || source[index] == '_')) {
                    stop(NoteeFormulaProblem.Unreadable, source.substring(start, index + 1))
                }
                tokens += Token(Token.Kind.Number, source.substring(start, index), source.substring(start, index).toDouble())
            }
            char in NOTEE_OPENING_QUOTES -> {
                val (string, end) = readNoteeString(source, index) ?: stop(NoteeFormulaProblem.NeverClosed, char.toString())
                tokens += Token(Token.Kind.Text, string)
                index = end
            }
            char.isLetter() || char == '_' -> {
                val start = index
                while (index < source.length && (source[index].isLetterOrDigit() || source[index] == '_')) index++
                tokens += Token(Token.Kind.Name, source.substring(start, index))
            }
            char == '$' && index + 1 < source.length && (source[index + 1].isLetter() || source[index + 1] == '_') -> index++
            else -> {
                val symbol = SYMBOLS.firstOrNull { source.startsWith(it, index) } ?: stop(NoteeFormulaProblem.Unreadable, char.toString())
                tokens += Token(Token.Kind.Symbol, symbol)
                index += symbol.length
            }
        }
    }
    tokens += Token(Token.Kind.End, "")
    return tokens
}

// What the formula gives with these names. An error gives its chip, which the values computed of
// it keep: 1 + #NOM? is #NOM?. Empty gives empty in arithmetic
fun NoteeFormula.valueIn(names: NoteeNames): NoteeData {
    error?.let { return it }
    val stack = ArrayList<NoteeData>()
    fun pop() = stack.removeAt(stack.lastIndex)
    var index = 0
    while (index < steps.size) {
        when (val step = steps[index]) {
            is NoteeStep.Push -> stack += step.value
            is NoteeStep.Name -> {
                val column = step.keyAfter?.let { names.columnOf(step.name, it) }
                if (column != null) {
                    stack += column
                    index++ // the key was the column
                } else {
                    stack += names.valueOf(step.name) ?: NoteeData.Error(NoteeFormulaProblem.UnknownName, listOf(step.name))
                }
            }
            is NoteeStep.Key -> stack += keyOf(pop(), step.key)
            NoteeStep.Index -> {
                val place = pop()
                stack += placeOf(pop(), place)
            }
            is NoteeStep.MakeList -> {
                val items = stack.subList(stack.size - step.size, stack.size).toList()
                repeat(step.size) { pop() }
                stack += NoteeData.Items(items)
            }
            is NoteeStep.Call -> {
                val values = stack.subList(stack.size - step.size, stack.size).toList()
                repeat(step.size) { pop() }
                stack += call(step.function, values, names)
            }
            NoteeStep.Negate -> stack += when (val value = pop()) {
                is NoteeData.Error, NoteeData.Empty, NoteeData.Waiting -> value
                else -> numberOf(value)?.let { NoteeData.Number(-it) } ?: notANumber(value)
            }
            NoteeStep.Not -> stack += when (val value = pop()) {
                is NoteeData.Bool -> NoteeData.Bool(!value.value)
                is NoteeData.Error, NoteeData.Empty, NoteeData.Waiting -> value
                else -> NoteeData.Error(NoteeFormulaProblem.NotYesOrNo, listOf(argOf(value)))
            }
            is NoteeStep.Binary -> {
                val right = pop()
                stack += binary(step.operator, pop(), right)
            }
            is NoteeStep.Decides -> {
                val left = stack.last()
                when {
                    left is NoteeData.Error || left == NoteeData.Empty || left == NoteeData.Waiting -> index = step.end - 1
                    left !is NoteeData.Bool -> {
                        stack[stack.lastIndex] = NoteeData.Error(NoteeFormulaProblem.NotYesOrNo, listOf(argOf(left)))
                        index = step.end - 1
                    }
                    // false and …, true or …
                    left.value != step.isAnd -> index = step.end - 1
                    else -> pop()
                }
            }
            NoteeStep.IsYesOrNo -> {
                val right = stack.last()
                if (right !is NoteeData.Bool && right !is NoteeData.Error && right != NoteeData.Empty && right != NoteeData.Waiting) {
                    stack[stack.lastIndex] = NoteeData.Error(NoteeFormulaProblem.NotYesOrNo, listOf(argOf(right)))
                }
            }
            is NoteeStep.If -> when (val test = pop()) {
                is NoteeData.Bool -> if (!test.value) index = step.orElse - 1
                is NoteeData.Error, NoteeData.Empty, NoteeData.Waiting -> {
                    stack += test
                    index = step.end - 1
                }
                else -> {
                    stack += NoteeData.Error(NoteeFormulaProblem.NotYesOrNo, listOf(argOf(test)))
                    index = step.end - 1
                }
            }
            is NoteeStep.Jump -> index = step.to - 1
        }
        index++
    }
    return stack.single()
}

private fun keyOf(value: NoteeData, key: String): NoteeData = when (value) {
    is NoteeData.Error, NoteeData.Empty, NoteeData.Waiting -> value
    is NoteeData.Record -> value.fieldOf(key) ?: NoteeData.Error(NoteeFormulaProblem.UnknownName, listOf(key))
    // .key on a list of objects is the list of that key, as a column is
    is NoteeData.Items -> NoteeData.Items(value.items.map { item -> (item as? NoteeData.Record)?.fieldOf(key) ?: NoteeData.Empty })
    else -> NoteeData.Error(NoteeFormulaProblem.UnknownName, listOf(key))
}

// a[0] in a list, x["1h"] in an object
private fun placeOf(value: NoteeData, place: NoteeData): NoteeData = when {
    value is NoteeData.Error || value == NoteeData.Empty || value == NoteeData.Waiting -> value
    place is NoteeData.Error || place == NoteeData.Empty || place == NoteeData.Waiting -> place
    value is NoteeData.Items && place is NoteeData.Number -> {
        val rank = place.value.toInt()
        value.items.getOrNull(rank).takeIf { rank.toDouble() == place.value }
            ?: NoteeData.Error(NoteeFormulaProblem.UnknownName, listOf("[${argOf(place)}]"))
    }
    value is NoteeData.Record && place is NoteeData.Text ->
        value.fieldOf(place.text) ?: NoteeData.Error(NoteeFormulaProblem.UnknownName, listOf(place.text))
    else -> NoteeData.Error(NoteeFormulaProblem.UnknownName, listOf("[${argOf(place)}]"))
}

private fun numberOf(value: NoteeData): Double? = (value as? NoteeData.Number)?.value

// The chip of a value that is not a number. A text that is a number then a unit, as 1.20 €, says to
// put the unit in the header
private fun notANumber(value: NoteeData): NoteeData.Error {
    if (value is NoteeData.Text) {
        val text = value.text.trimNoteeSpaces()
        var end = 0
        while (end < text.length && (text[end] in "0123456789.,-−")) end++
        val unit = text.substring(end).trimNoteeSpaces()
        if (end > 0 && unit.isNotEmpty() && unit.none { it.isDigit() } && isNoteeNumber(text.substring(0, end))) {
            return NoteeData.Error(NoteeFormulaProblem.NotANumberWithAUnit, listOf(value.text, unit))
        }
    }
    return NoteeData.Error(NoteeFormulaProblem.NotANumber, listOf(argOf(value)))
}

// A value as a chip names it
internal fun argOf(value: NoteeData): String = when (value) {
    is NoteeData.Number -> noteeShownNumber(value)
    is NoteeData.Text -> value.text
    is NoteeData.Bool -> value.value.toString()
    is NoteeData.Items -> "[…]"
    is NoteeData.Record -> "{…}"
    NoteeData.Empty -> ""
    NoteeData.Waiting -> "…"
    is NoteeData.Error -> value.problem.code
}

private fun binary(operator: String, left: NoteeData, right: NoteeData): NoteeData {
    if (left is NoteeData.Error) return left
    if (right is NoteeData.Error) return right
    if (left == NoteeData.Waiting || right == NoteeData.Waiting) return NoteeData.Waiting
    if (left == NoteeData.Empty || right == NoteeData.Empty) return NoteeData.Empty
    if (operator == "==" || operator == "!=") return NoteeData.Bool((operator == "==") == isSame(left, right))
    val a = numberOf(left) ?: return notANumber(left)
    val b = numberOf(right) ?: return notANumber(right)
    return when (operator) {
        "+" -> NoteeData.Number(a + b)
        "-" -> NoteeData.Number(a - b)
        "*" -> NoteeData.Number(a * b)
        "/" -> if (b == 0.0) NoteeData.Error(NoteeFormulaProblem.DivisionByZero) else NoteeData.Number(a / b)
        "%" -> if (b == 0.0) NoteeData.Error(NoteeFormulaProblem.DivisionByZero) else NoteeData.Number(a % b)
        "^" -> NoteeData.Number(a.pow(b))
        "<" -> NoteeData.Bool(a < b)
        "<=" -> NoteeData.Bool(a <= b)
        ">" -> NoteeData.Bool(a > b)
        else -> NoteeData.Bool(a >= b)
    }
}

// == compares numbers by their value, texts exactly, and lists item by item
private fun isSame(left: NoteeData, right: NoteeData): Boolean = when {
    left is NoteeData.Number && right is NoteeData.Number -> left.value == right.value
    left is NoteeData.Items && right is NoteeData.Items ->
        left.items.size == right.items.size && left.items.indices.all { isSame(left.items[it], right.items[it]) }
    else -> left == right
}

private fun call(function: NoteeFunction, values: List<NoteeData>, names: NoteeNames): NoteeData {
    values.firstOrNull { it is NoteeData.Error }?.let { return it }
    values.firstOrNull { it == NoteeData.Waiting }?.let { return it }
    val value = values.first()
    return when (function) {
        NoteeFunction.Sum, NoteeFunction.Avg, NoteeFunction.Min, NoteeFunction.Max, NoteeFunction.Count -> {
            val list = value as? NoteeData.Items
            if (list == null || values.size > 1) ofItems(function, values)
            else names.ofLists.getOrPut(function to list) { ofItems(function, list.items) }
        }
        NoteeFunction.Len -> when (value) {
            NoteeData.Empty -> value
            is NoteeData.Items -> NoteeData.Number(value.items.size.toDouble())
            is NoteeData.Text -> NoteeData.Number(value.text.length.toDouble())
            else -> NoteeData.Error(NoteeFormulaProblem.NotAList, listOf(argOf(value)))
        }
        NoteeFunction.Upper -> (value as? NoteeData.Text)?.let { NoteeData.Text(it.text.uppercase()) } ?: value
        NoteeFunction.Lower -> (value as? NoteeData.Text)?.let { NoteeData.Text(it.text.lowercase()) } ?: value
        // if is computed by its steps
        NoteeFunction.If -> value
        NoteeFunction.Round, NoteeFunction.Abs, NoteeFunction.Floor, NoteeFunction.Ceil -> {
            if (values.any { it == NoteeData.Empty }) return NoteeData.Empty
            val number = numberOf(value) ?: return notANumber(value)
            when (function) {
                NoteeFunction.Abs -> NoteeData.Number(abs(number))
                NoteeFunction.Floor -> NoteeData.Number(floor(number))
                NoteeFunction.Ceil -> NoteeData.Number(ceil(number))
                else -> {
                    val decimals = values.getOrNull(1)?.let { numberOf(it) ?: return notANumber(it) } ?: 0.0
                    if (decimals != floor(decimals) || decimals !in 0.0..10.0) return NoteeData.Error(NoteeFormulaProblem.NotANumber, listOf(argOf(values[1])))
                    val scale = 10.0.pow(decimals)
                    // Half away from zero: round(2.5) is 3
                    val rounded = floor(abs(number) * scale + 0.5) / scale
                    NoteeData.Number(if (number < 0) -rounded else rounded, decimals = decimals.toInt())
                }
            }
        }
    }
}

// sum, avg, min, max and count of these values: empty ones are left out.
// Booleans count as 1 (true) and 0 (false) inside sum so sum(table.lu) tallies checked rows.
private fun ofItems(function: NoteeFunction, items: List<NoteeData>): NoteeData {
    val numbers = ArrayList<Double>(items.size)
    var count = 0
    for (item in items) {
        when (item) {
            NoteeData.Empty -> continue
            is NoteeData.Error, NoteeData.Waiting -> return item
            is NoteeData.Number -> numbers += item.value
            is NoteeData.Bool -> when (function) {
                NoteeFunction.Sum -> numbers += if (item.value) 1.0 else 0.0
                NoteeFunction.Count -> Unit
                else -> return notANumber(item)
            }
            else -> if (function != NoteeFunction.Count) return notANumber(item)
        }
        count++
    }
    return when (function) {
        NoteeFunction.Count -> NoteeData.Number(count.toDouble())
        NoteeFunction.Sum -> NoteeData.Number(numbers.sum())
        NoteeFunction.Avg -> if (numbers.isEmpty()) NoteeData.Empty else NoteeData.Number(numbers.sum() / numbers.size)
        NoteeFunction.Min -> numbers.minOrNull()?.let { NoteeData.Number(it) } ?: NoteeData.Empty
        else -> numbers.maxOrNull()?.let { NoteeData.Number(it) } ?: NoteeData.Empty
    }
}

// A number as the pane shows it, with a decimal comma (4.7). As typed when the note wrote it, as
// 1,20. Computed: no decimals when it is whole, all of them when it has 3 to 6, and otherwise 2:
// 80, 0,055, 45,7797, 64,80, 0,30 for 0.1 + 0.2. round(x, n) shows n
fun noteeShownNumber(number: NoteeData.Number): String {
    number.typed?.let { return it.replace('.', ',') }
    val value = number.value
    if (value.isNaN() || value.isInfinite()) return if (value.isNaN()) "?" else if (value > 0) "∞" else "-∞"
    val decimals = number.decimals ?: when {
        value == floor(value) -> 0
        else -> decimalsOf(value).let { if (it in 3..6) it else 2 }
    }
    return withDecimals(value, decimals)
}

// How many decimals the shortest writing of a number has: 0.055 has 3, 1.0E-5 has 5
private fun decimalsOf(value: Double): Int {
    val written = abs(value).toString()
    val exponent = written.substringAfter('E', "0").toInt()
    val mantissa = written.substringBefore('E')
    val decimals = mantissa.substringAfter('.', "").trimEnd('0').length
    return (decimals - exponent).coerceAtLeast(0)
}

// The number with that many decimals, rounded half away from zero, with a decimal comma
private fun withDecimals(value: Double, decimals: Int): String {
    val scale = 10.0.pow(decimals)
    val scaled = floor(abs(value) * scale + 0.5)
    // Too large to count in a Long: written as Kotlin writes it
    if (scaled >= 9.0e15) return value.toString().replace('.', ',')
    val digits = scaled.toLong().toString().padStart(decimals + 1, '0')
    val sign = if (value < 0 && scaled > 0.0) "-" else ""
    val whole = digits.substring(0, digits.length - decimals)
    return if (decimals == 0) sign + whole else "$sign$whole,${digits.substring(digits.length - decimals)}"
}
