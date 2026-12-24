package com.melanoxy.noteelus.feature.editor.composition

import com.melanoxy.noteelus.feature.pane.CompositionItem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.getAndUpdate
import kotlinx.coroutines.flow.update
import kotlin.concurrent.Volatile

// What a key typed in the note costs the pane: each build makes every item again, with functions
// of its own that hold the item's place in the note, so that every block on the screen was composed
// again. An item now gets its functions through these: an item built again equal to the one the pane
// shows, its place in the note apart, is kept, so the pane composes nothing again for it, and each of
// its functions then calls the one the newest build made. That one finds the block where the newest
// reading of the note has it, and writes nothing where the note no longer holds it, as before

// One function of an item, known by the item's key and its own name: it calls the function of the
// build that made the item, then of each newer build that kept the item. Two are equal when they are
// the same function of the same item in the same generation of it, so that two builds of an item
// compare by what they show. An item that changed is a new generation: its functions are then
// unequal to the old ones, and what the pane composed with those takes the new ones
internal abstract class PaneCall(private val id: String, @Volatile var generation: Int) {
    abstract fun takeFrom(newer: PaneCall)
    override fun equals(other: Any?) = other is PaneCall && other::class == this::class && other.id == id && other.generation == generation
    override fun hashCode() = id.hashCode()
}

internal class PaneCall0<R>(id: String, generation: Int, @Volatile private var call: () -> R) : PaneCall(id, generation), () -> R {
    override fun invoke() = call()
    @Suppress("UNCHECKED_CAST")
    override fun takeFrom(newer: PaneCall) { call = (newer as PaneCall0<R>).call }
}

internal class PaneCall1<A, R>(id: String, generation: Int, @Volatile private var call: (A) -> R) : PaneCall(id, generation), (A) -> R {
    override fun invoke(a: A) = call(a)
    @Suppress("UNCHECKED_CAST")
    override fun takeFrom(newer: PaneCall) { call = (newer as PaneCall1<A, R>).call }
}

internal class PaneCall2<A, B, R>(id: String, generation: Int, @Volatile private var call: (A, B) -> R) : PaneCall(id, generation), (A, B) -> R {
    override fun invoke(a: A, b: B) = call(a, b)
    @Suppress("UNCHECKED_CAST")
    override fun takeFrom(newer: PaneCall) { call = (newer as PaneCall2<A, B, R>).call }
}

internal class PaneCall3<A, B, C, R>(id: String, generation: Int, @Volatile private var call: (A, B, C) -> R) : PaneCall(id, generation), (A, B, C) -> R {
    override fun invoke(a: A, b: B, c: C) = call(a, b, c)
    @Suppress("UNCHECKED_CAST")
    override fun takeFrom(newer: PaneCall) { call = (newer as PaneCall3<A, B, C, R>).call }
}

internal class PaneCall4<A, B, C, D, R>(id: String, generation: Int, @Volatile private var call: (A, B, C, D) -> R) : PaneCall(id, generation), (A, B, C, D) -> R {
    override fun invoke(a: A, b: B, c: C, d: D) = call(a, b, c, d)
    @Suppress("UNCHECKED_CAST")
    override fun takeFrom(newer: PaneCall) { call = (newer as PaneCall4<A, B, C, D, R>).call }
}

internal class PaneCall5<A, B, C, D, E, R>(id: String, generation: Int, @Volatile private var call: (A, B, C, D, E) -> R) : PaneCall(id, generation), (A, B, C, D, E) -> R {
    override fun invoke(a: A, b: B, c: C, d: D, e: E) = call(a, b, c, d, e)
    @Suppress("UNCHECKED_CAST")
    override fun takeFrom(newer: PaneCall) { call = (newer as PaneCall5<A, B, C, D, E, R>).call }
}

internal class PaneCall7<A, B, C, D, E, F, G, R>(id: String, generation: Int, @Volatile private var call: (A, B, C, D, E, F, G) -> R) : PaneCall(id, generation), (A, B, C, D, E, F, G) -> R {
    override fun invoke(a: A, b: B, c: C, d: D, e: E, f: F, g: G) = call(a, b, c, d, e, f, g)
    @Suppress("UNCHECKED_CAST")
    override fun takeFrom(newer: PaneCall) { call = (newer as PaneCall7<A, B, C, D, E, F, G, R>).call }
}

// The functions one build made, by the key of their item and their name, each in the generation the
// pane shows of its item. A build is one coroutine: it makes them one after the other
internal class PaneCalls(private val generationOf: (key: String) -> Int = { 0 }) {
    val made = HashMap<String, HashMap<String, PaneCall>>()

    private fun <C : PaneCall> add(key: String, name: String, call: C): C = call.also { made.getOrPut(key) { HashMap() }[name] = it }

    fun <R> of0(key: String, name: String, call: () -> R): () -> R = add(key, name, PaneCall0("$key/$name", generationOf(key), call))
    fun <A, R> of1(key: String, name: String, call: (A) -> R): (A) -> R = add(key, name, PaneCall1("$key/$name", generationOf(key), call))
    fun <A, B, R> of2(key: String, name: String, call: (A, B) -> R): (A, B) -> R = add(key, name, PaneCall2("$key/$name", generationOf(key), call))
    fun <A, B, C, R> of3(key: String, name: String, call: (A, B, C) -> R): (A, B, C) -> R = add(key, name, PaneCall3("$key/$name", generationOf(key), call))
    fun <A, B, C, D, R> of4(key: String, name: String, call: (A, B, C, D) -> R): (A, B, C, D) -> R = add(key, name, PaneCall4("$key/$name", generationOf(key), call))
    fun <A, B, C, D, E, R> of5(key: String, name: String, call: (A, B, C, D, E) -> R): (A, B, C, D, E) -> R = add(key, name, PaneCall5("$key/$name", generationOf(key), call))
    fun <A, B, C, D, E, F, G, R> of7(key: String, name: String, call: (A, B, C, D, E, F, G) -> R): (A, B, C, D, E, F, G) -> R =
        add(key, name, PaneCall7("$key/$name", generationOf(key), call))
}

// The items the pane shows, kept from one build of the open note to the next. Called at the end of
// each build, one after the other, never for an export
internal class PaneItemsKept {
    // The items of the last build, those inside the sections and frames too, by key
    private var shown: Map<String, CompositionItem> = emptyMap()

    // The functions of each of them, as the pane holds them
    private var live: Map<String, Map<String, PaneCall>> = emptyMap()

    // The generation of each of them. Each item a build changes is a generation never given before,
    // so that no function the pane ever held is equal to its new ones
    private var generations: Map<String, Int> = emptyMap()
    private var lastGeneration = 0

    // The keys touched since the last build took them: written on the main thread while a build ends
    // on another one, so one that comes during it waits for the next
    private val touchedKeys = MutableStateFlow<Set<String>>(emptySet())

    fun generationOf(key: String): Int = generations[key] ?: 0

    // An item whose field wrote into the note on the main thread: even if that write is undone
    // before a build reads it, the next build gives the field a new reading so it takes the note back
    fun touched(key: String) {
        touchedKeys.update { it + key }
    }

    // The items of this build, each one equal to the one shown on its key replaced by it, whose
    // functions then call those of this build. A section or a frame is kept when everything in it is
    fun keep(items: List<CompositionItem>, calls: PaneCalls): List<CompositionItem> {
        val touched = touchedKeys.getAndUpdate { emptySet() }
        val nextShown = HashMap<String, CompositionItem>()
        val nextLive = HashMap<String, Map<String, PaneCall>>()
        val nextGenerations = HashMap<String, Int>()
        // A function known by no item's key would not follow its item: nothing is kept then
        val keys = HashSet<String>()
        fun collect(of: List<CompositionItem>) {
            of.forEach { item ->
                keys += item.key
                if (item is CompositionItem.Details) collect(item.items)
                if (item is CompositionItem.Frame) collect(item.items)
                if (item is CompositionItem.WebClip) collect(item.items)
            }
        }
        collect(items)
        val keepsNone = !keys.containsAll(calls.made.keys)
        fun kept(item: CompositionItem): CompositionItem {
            val built = when (item) {
                is CompositionItem.Details -> keptInside(item.items, ::kept)?.let { item.copy(items = it) } ?: item
                is CompositionItem.Frame -> keptInside(item.items, ::kept)?.let { item.copy(items = it) } ?: item
                is CompositionItem.WebClip -> keptInside(item.items, ::kept)?.let { item.copy(items = it) } ?: item
                else -> item
            }
            val old = if (item.key in touched) null else shown[item.key]
            val oldCalls = live[item.key].orEmpty()
            val newCalls = calls.made[item.key].orEmpty()
            val result = if (!keepsNone && old != null && old == built && oldCalls.keys == newCalls.keys) {
                oldCalls.forEach { (name, call) -> call.takeFrom(newCalls.getValue(name)) }
                nextLive[item.key] = oldCalls
                nextGenerations[item.key] = generationOf(item.key)
                old
            } else {
                // Before the pane sees them: what it composed with the old functions takes these
                val generation = ++lastGeneration
                newCalls.values.forEach { it.generation = generation }
                nextLive[item.key] = newCalls
                nextGenerations[item.key] = generation
                built
            }
            nextShown[item.key] = result
            return result
        }
        return items.map(::kept).also {
            shown = nextShown
            live = nextLive
            generations = nextGenerations
        }
    }

    // The items inside a container with the kept ones in, or null when none was kept
    private fun keptInside(items: List<CompositionItem>, kept: (CompositionItem) -> CompositionItem): List<CompositionItem>? {
        val inside = items.map(kept)
        return inside.takeIf { inside.indices.any { inside[it] !== items[it] } }
    }
}
