package com.melanoxy.noteelus.data.local.domain.model

// Curated icon choices for a note, stored and synced to Drive by wireValue.
// null on NoteEntity means the default page icon (FileDescription).
enum class NoteIcon(val wireValue: String) {
    Star("star"),
    Bulb("bulb"),
    Checklist("checklist"),
    Calendar("calendar"),
    Book("book"),
    Code("code"),
    Heart("heart"),
    Flame("flame"),
    Briefcase("briefcase"),
    Home("home"),
    Wallet("wallet"),
    ShoppingCart("shopping_cart"),
    MapPin("map_pin"),
    Recipe("recipe"),
    Music("music"),
    Camera("camera"),
    Movie("movie"),
    Users("users"),
    Tag("tag"),
    Flag("flag"),
    Wrench("wrench"),
    School("school"),
    Leaf("leaf"),
    Rocket("rocket"),
    Clock("clock"),
    Bell("bell"),
    Mail("mail"),
    Message("message"),
    Phone("phone"),
    Plane("plane"),
    Car("car"),
    Coffee("coffee"),
    Gift("gift"),
    Trophy("trophy"),
    Fitness("fitness"),
    Health("health"),
    Brush("design"),
    Sun("sun"),
    Moon("moon"),
    Bolt("bolt"),
    ChartBar("chart"),
    Database("database"),
    Terminal("terminal"),
    Bug("bug"),
    Compass("compass"),
    Gaming("gaming"),
    Archive("archive"),
}

// A wire value read from SQLite, Drive, or a sealed head. Unknown values fall back to default (null).
fun noteIconOf(raw: String?): NoteIcon? =
    if (raw.isNullOrEmpty()) null else NoteIcon.entries.firstOrNull { it.wireValue == raw }

// Legacy accent colour helper kept for reading older synced/database values safely.
fun noteIconColorOf(raw: String?): AccentColor? =
    if (raw.isNullOrEmpty()) null else AccentColor.entries.firstOrNull { it.name == raw }
