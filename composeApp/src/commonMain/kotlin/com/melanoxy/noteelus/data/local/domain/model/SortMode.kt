package com.melanoxy.noteelus.data.local.domain.model

// How the explorer lists the folders, and the notes of each. One mode for the whole tree, kept on
// this device. Manual is the order of the rows' position: the order of creation until a move
enum class SortMode {
    Manual,
    Name,
    Date,
}
