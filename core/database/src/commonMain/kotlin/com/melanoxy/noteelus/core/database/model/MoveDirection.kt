package com.melanoxy.noteelus.data.local.domain.model

// Monter and Descendre in the explorer
enum class MoveDirection {
    Up,
    Down,
}

// The rows with the one at index and its neighbour swapped. null at the top, at the bottom, or
// for an index outside the list: nothing moves
fun <T> List<T>.withNeighbourSwapped(index: Int, direction: MoveDirection): List<T>? {
    val neighbour = if (direction == MoveDirection.Up) index - 1 else index + 1
    if (index !in indices || neighbour !in indices) return null
    return toMutableList().apply {
        this[index] = this@withNeighbourSwapped[neighbour]
        this[neighbour] = this@withNeighbourSwapped[index]
    }
}
