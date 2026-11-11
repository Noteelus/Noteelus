package com.melanoxy.noteelus.data.local.domain.model

// A container's colour: the app's accent colours, by the same names, and a neutral grey. Stored
// and sent to Drive by its name
enum class ContainerColor { Coral, Blue, Green, Violet, Gold, Grey }

// A name read back from Drive. One this version does not know is grey
fun containerColorOf(name: String?): ContainerColor =
    ContainerColor.entries.firstOrNull { it.name == name } ?: ContainerColor.Grey
