package com.melanoxy.noteelus.data.local.domain.model

// Sections in the note icon picker, ordered for quick scanning.
enum class NoteIconCategory {
    General,
    Work,
    Tech,
    People,
    Life,
    Travel,
    Creative,
    Symbols,
}

// Curated icon choices for a note, stored and synced to Drive by wireValue.
// null on NoteEntity means the default page icon (FileDescription).
enum class NoteIcon(val wireValue: String, val category: NoteIconCategory) {
    // General (15 + default = 16)
    Star("star", NoteIconCategory.General),
    Heart("heart", NoteIconCategory.General),
    Flame("flame", NoteIconCategory.General),
    Bolt("bolt", NoteIconCategory.General),
    Pin("pin", NoteIconCategory.General),
    Bookmark("bookmark", NoteIconCategory.General),
    Flag("flag", NoteIconCategory.General),
    Tag("tag", NoteIconCategory.General),
    Bulb("bulb", NoteIconCategory.General),
    Sparkles("sparkles", NoteIconCategory.General),
    Crown("crown", NoteIconCategory.General),
    Diamond("diamond", NoteIconCategory.General),
    Award("award", NoteIconCategory.General),
    Trophy("trophy", NoteIconCategory.General),
    Archive("archive", NoteIconCategory.General),

    // Work & Projects (16)
    Checklist("checklist", NoteIconCategory.Work),
    Calendar("calendar", NoteIconCategory.Work),
    Clock("clock", NoteIconCategory.Work),
    Hourglass("hourglass", NoteIconCategory.Work),
    Briefcase("briefcase", NoteIconCategory.Work),
    Rocket("rocket", NoteIconCategory.Work),
    Target("target", NoteIconCategory.Work),
    ChartBar("chart", NoteIconCategory.Work),
    TrendingUp("trending_up", NoteIconCategory.Work),
    Presentation("presentation", NoteIconCategory.Work),
    Clipboard("clipboard", NoteIconCategory.Work),
    Inbox("inbox", NoteIconCategory.Work),
    Folder("folder", NoteIconCategory.Work),
    Notebook("notebook", NoteIconCategory.Work),
    Pencil("pencil", NoteIconCategory.Work),
    Scale("scale", NoteIconCategory.Work),

    // Tech & Code (16)
    Code("code", NoteIconCategory.Tech),
    Terminal("terminal", NoteIconCategory.Tech),
    Bug("bug", NoteIconCategory.Tech),
    Database("database", NoteIconCategory.Tech),
    Server("server", NoteIconCategory.Tech),
    Cloud("cloud", NoteIconCategory.Tech),
    Cpu("cpu", NoteIconCategory.Tech),
    Laptop("laptop", NoteIconCategory.Tech),
    Smartphone("smartphone", NoteIconCategory.Tech),
    Wifi("wifi", NoteIconCategory.Tech),
    Globe("globe", NoteIconCategory.Tech),
    GitBranch("git_branch", NoteIconCategory.Tech),
    Robot("robot", NoteIconCategory.Tech),
    Shield("shield", NoteIconCategory.Tech),
    Key("key", NoteIconCategory.Tech),
    Lock("lock", NoteIconCategory.Tech),

    // People & Communication (16)
    Users("users", NoteIconCategory.People),
    User("user", NoteIconCategory.People),
    IdCard("id_card", NoteIconCategory.People),
    Building("building", NoteIconCategory.People),
    Mail("mail", NoteIconCategory.People),
    Message("message", NoteIconCategory.People),
    Phone("phone", NoteIconCategory.People),
    VideoCall("video_call", NoteIconCategory.People),
    Bell("bell", NoteIconCategory.People),
    Megaphone("megaphone", NoteIconCategory.People),
    Send("send", NoteIconCategory.People),
    Share("share", NoteIconCategory.People),
    At("at", NoteIconCategory.People),
    MoodSmile("mood_smile", NoteIconCategory.People),
    ThumbUp("thumb_up", NoteIconCategory.People),
    Newspaper("newspaper", NoteIconCategory.People),

    // Everyday & Finance (16)
    Home("home", NoteIconCategory.Life),
    Wallet("wallet", NoteIconCategory.Life),
    CreditCard("credit_card", NoteIconCategory.Life),
    Receipt("receipt", NoteIconCategory.Life),
    ShoppingCart("shopping_cart", NoteIconCategory.Life),
    ShoppingBag("shopping_bag", NoteIconCategory.Life),
    Gift("gift", NoteIconCategory.Life),
    Recipe("recipe", NoteIconCategory.Life),
    Coffee("coffee", NoteIconCategory.Life),
    Cake("cake", NoteIconCategory.Life),
    Fitness("fitness", NoteIconCategory.Life),
    Health("health", NoteIconCategory.Life),
    Pill("pill", NoteIconCategory.Life),
    Paw("paw", NoteIconCategory.Life),
    Wrench("wrench", NoteIconCategory.Life),
    Hammer("hammer", NoteIconCategory.Life),

    // Travel & Nature (16)
    MapPin("map_pin", NoteIconCategory.Travel),
    Map("map", NoteIconCategory.Travel),
    Compass("compass", NoteIconCategory.Travel),
    Plane("plane", NoteIconCategory.Travel),
    Car("car", NoteIconCategory.Travel),
    Train("train", NoteIconCategory.Travel),
    Bike("bike", NoteIconCategory.Travel),
    Luggage("luggage", NoteIconCategory.Travel),
    Tent("tent", NoteIconCategory.Travel),
    Mountain("mountain", NoteIconCategory.Travel),
    Leaf("leaf", NoteIconCategory.Travel),
    Tree("tree", NoteIconCategory.Travel),
    Plant("plant", NoteIconCategory.Travel),
    Sun("sun", NoteIconCategory.Travel),
    Moon("moon", NoteIconCategory.Travel),
    Umbrella("umbrella", NoteIconCategory.Travel),

    // Learning & Creative (16)
    Book("book", NoteIconCategory.Creative),
    School("school", NoteIconCategory.Creative),
    Library("library", NoteIconCategory.Creative),
    Flask("flask", NoteIconCategory.Creative),
    Atom("atom", NoteIconCategory.Creative),
    Calculator("calculator", NoteIconCategory.Creative),
    Language("language", NoteIconCategory.Creative),
    Brush("design", NoteIconCategory.Creative),
    Palette("palette", NoteIconCategory.Creative),
    Feather("feather", NoteIconCategory.Creative),
    Camera("camera", NoteIconCategory.Creative),
    Movie("movie", NoteIconCategory.Creative),
    Music("music", NoteIconCategory.Creative),
    Headphones("headphones", NoteIconCategory.Creative),
    Microphone("microphone", NoteIconCategory.Creative),
    Gaming("gaming", NoteIconCategory.Creative),

    // Objects & Markers (16)
    Link("link", NoteIconCategory.Symbols),
    Paperclip("paperclip", NoteIconCategory.Symbols),
    Box("box", NoteIconCategory.Symbols),
    Puzzle("puzzle", NoteIconCategory.Symbols),
    Magnet("magnet", NoteIconCategory.Symbols),
    Eye("eye", NoteIconCategory.Symbols),
    AlertTriangle("alert", NoteIconCategory.Symbols),
    HelpCircle("question", NoteIconCategory.Symbols),
    InfoCircle("info", NoteIconCategory.Symbols),
    CheckCircle("done", NoteIconCategory.Symbols),
    Quote("quote", NoteIconCategory.Symbols),
    Repeat("repeat", NoteIconCategory.Symbols),
    Scissors("scissors", NoteIconCategory.Symbols),
    Ruler("ruler", NoteIconCategory.Symbols),
    Anchor("anchor", NoteIconCategory.Symbols),
    Infinity("infinity", NoteIconCategory.Symbols),
}

// A wire value read from SQLite, Drive, or a sealed head. Unknown values fall back to default (null).
fun noteIconOf(raw: String?): NoteIcon? =
    if (raw.isNullOrEmpty()) null else NoteIcon.entries.firstOrNull { it.wireValue == raw }

// Legacy accent colour helper kept for reading older synced/database values safely.
fun noteIconColorOf(raw: String?): AccentColor? =
    if (raw.isNullOrEmpty()) null else AccentColor.entries.firstOrNull { it.name == raw }
