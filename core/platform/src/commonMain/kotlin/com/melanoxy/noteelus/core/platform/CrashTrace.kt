package com.melanoxy.noteelus.core.platform

const val CRASH_LOG_FILE_NAME = "crash.log"
const val CRASH_LOG_MAX_BYTES = 64 * 1024
const val PENDING_CRASH_FILE_NAME = "pending-crash.log"
const val PENDING_CRASH_MAX_BYTES = 16 * 1024

// The newest crashes are at the end
internal fun keepCrashLogEnd(log: ByteArray): ByteArray {
    return log.copyOfRange(maxOf(0, log.size - CRASH_LOG_MAX_BYTES), log.size)
}

// Keeps the start of the latest crash (timestamp, version, OS, exception header, top stack frames)
fun capPendingCrashBytes(bytes: ByteArray): ByteArray {
    return if (bytes.size <= PENDING_CRASH_MAX_BYTES) bytes else bytes.copyOf(PENDING_CRASH_MAX_BYTES)
}

// Short, privacy-safe OS / runtime description for crash reports (safe on a dying thread)
expect fun crashSystemSummary(): String

// A stack trace with its messages taken out: each exception's class, « Caused by: » and
// « Suppressed: » with their classes, and the frames. A line that is none of these is a message's
// A frame is « at <method>(<File.kt:line|Unknown Source|Native Method|Compiled Code>) » and nothing else:
// a line of a message that starts with « at » (a note's text quoted inside parens) is not one
private val FRAME = Regex("^\\s*(at [A-Za-z0-9_.$<>/\\-]+\\((?:[A-Za-z0-9_.\\-$]+:\\d+|Unknown Source|Native Method|Compiled Code)\\)|\\.\\.\\. \\d+ more)\\s*$")
private val HEADER = Regex("^(\\s*)(Caused by: |Suppressed: )?([\\w$.]+)(: .*)?$")
// A frame as Kotlin/Native writes it (the iPad, the iPhone): « at <number> <binary> 0x<address>
// <symbol> + <offset> », then with source information « [inlined] » and « (<path>/File.kt:line:column) ».
// The binary is a file's name. The symbol is a Kotlin one (« kfun: » and no space, in ASCII) or a
// C name, not the bare address the runtime writes where it finds no name. A line of a message
// would need a number, an address in hexadecimal and « + <number> » at the right places to be
// taken for a frame, and even then gives no free text away. A frame of the system whose symbol has
// a space in it (« -[UIApplication _run] ») is left out: the numbers of the frames kept show the gap
private val NATIVE_FRAME = Regex(
    "^\\s*at (\\d+)\\s+([A-Za-z0-9_.?\\-]+)\\s+0x[0-9a-fA-F]+\\s+(kfun:[!-~]+|[A-Za-z_][A-Za-z0-9_$.]*) \\+ (\\d+) ?(?:\\[inlined\\] ?)?" +
        "(?:\\((?:[^\\n]*/)?([A-Za-z0-9_.$+<>\\-]+:(?:\\d+(?::\\d+)?|<unknown>))\\))?\\s*$"
)
// What Kotlin/Native writes where a cause ends on the frames of what it caused
private val NATIVE_FRAMES_SKIPPED = Regex("^\\s*\\.\\.\\. and \\d+ more common stack frames skipped\\s*$")

fun withoutMessages(trace: String): String {
    var isFirst = true
    var afterAFrame = true
    return trace.lines().mapNotNull { line ->
        when {
            FRAME.containsMatchIn(line) || NATIVE_FRAME.matches(line) || NATIVE_FRAMES_SKIPPED.matches(line) ->
                line.also { afterAFrame = true }
            isFirst || (afterAFrame && line.trimStart().let { it.startsWith("Caused by: ") || it.startsWith("Suppressed: ") }) -> {
                isFirst = false
                afterAFrame = false
                HEADER.find(line)?.let { "${it.groupValues[1]}${it.groupValues[2]}${it.groupValues[3]}" }
            }
            else -> null
        }
    }.joinToString("\n")
}

// A Kotlin/Native frame as a report carries it away from the device: its number, its binary, its
// symbol without its parameters, its offset, and the file's name without its folders. The address
// changes at every launch, the parameters make a frame five times longer, and the folders are
// those of the machine that built the app. Any other line is left as it is
internal fun nativeFrameToSend(line: String): String {
    val frame = NATIVE_FRAME.matchEntire(line) ?: return line
    val (number, binary, symbol, offset, file) = frame.destructured
    val name = symbol.indexOf('#').let { hash ->
        val parameters = if (hash >= 0) symbol.indexOf('(', hash) else -1
        if (parameters > 0) symbol.substring(0, parameters) else symbol
    }
    return "    at $number $binary $name + $offset" + if (file.isEmpty()) "" else " ($file)"
}

// Whether a line of a trace made ready to send is one of its frames, of either kind
internal fun isFrameToSend(line: String): Boolean = FRAME_TO_SEND.matches(line) || NATIVE_FRAME_TO_SEND.matches(line)

private val FRAME_TO_SEND = Regex("^\\s*at [A-Za-z0-9_.$<>/\\-]+\\((?:[A-Za-z0-9_.\\-$]+:\\d+|Unknown Source|Native Method|Compiled Code)\\)\\s*$")
private val NATIVE_FRAME_TO_SEND = Regex("^\\s*at \\d+ \\S+ \\S+ \\+ \\d+(?: \\(\\S+\\))?\\s*$")

// A Kotlin/Native trace starts on the exception being made: its constructors, and the runtime's
// own throw. They are the same for every crash of one class and say nothing of where it happened
internal fun isNativeThrowPreamble(frameToSend: String): Boolean = NATIVE_THROW_PREAMBLE.matches(frameToSend)

private val NATIVE_THROW_PREAMBLE = Regex("^\\s*at \\d+ \\S+ (?:\\S+#<init>|\\S*Throw\\S*) \\+ \\d+(?: \\(\\S+\\))?\\s*$")

