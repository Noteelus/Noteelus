package com.melanoxy.noteelus

interface Platform {
    val name: String
}

expect fun getPlatform(): Platform