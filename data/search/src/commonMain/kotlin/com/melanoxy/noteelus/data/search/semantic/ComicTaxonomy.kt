package com.melanoxy.noteelus.data.search.semantic

import com.melanoxy.noteelus.core.crypto.sha256Hex

enum class ComicTaxonomyKind {
    GENRE,
    VISUAL_STYLE,
}

data class ComicTaxonomyBucket(
    val id: String,
    val kind: ComicTaxonomyKind,
    val anchorPrompt: String,
    val metadataAliases: Set<String> = emptySet(),
    val accentColorHex: Long,
)

/**
 * Curated bilingual (FR + EN) taxonomy of narrative genres/moods and visual art styles used to
 * classify comic series locally with EmbeddingGemma 2. Anchor vectors are stored once in Room
 * (`SEMANTIC_OWNER_COMIC_TAXONOMY`) and synced over Drive/LAN so mobile works 100% offline.
 */
object ComicTaxonomy {

    const val ITEM_KEY_GENRE_PREFIX = "comic_tax_genre:"
    const val ITEM_KEY_VISUAL_PREFIX = "comic_tax_visual:"
    const val TAXONOMY_HASH_TAG = "tax1"

    val GENRES: List<ComicTaxonomyBucket> = listOf(
        ComicTaxonomyBucket(
            id = "adventure",
            kind = ComicTaxonomyKind.GENRE,
            anchorPrompt = "aventure exploration voyage expédition trésor pirates quête périple action / adventure exploration journey quest treasure pirates expedition",
            metadataAliases = setOf("aventure", "aventures", "adventure", "exploration", "pirate", "pirates", "action", "cape et epee", "swashbuckler"),
            accentColorHex = 0xFFD97706L,
        ),
        ComicTaxonomyBucket(
            id = "scifi",
            kind = ComicTaxonomyKind.GENRE,
            anchorPrompt = "science-fiction espace vaisseau futur cyberpunk dystopie robot alien anticipation / science fiction space spaceship future cyberpunk dystopia robot alien",
            metadataAliases = setOf("sf", "sci fi", "scifi", "science fiction", "anticipation", "cyberpunk", "dystopie", "dystopia", "space opera", "post apocalyptique", "post apocalyptic", "steampunk", "mecha"),
            accentColorHex = 0xFF0EA5E9L,
        ),
        ComicTaxonomyBucket(
            id = "fantasy",
            kind = ComicTaxonomyKind.GENRE,
            anchorPrompt = "fantasy heroic-fantasy magie dragon elfe sorcier royaume médiéval épée / fantasy magic dragon elf wizard kingdom medieval sword sorcery",
            metadataAliases = setOf("fantasy", "heroic fantasy", "high fantasy", "dark fantasy", "fantastique", "magie", "magic", "medieval", "medievale", "sorcellerie", "isekai"),
            accentColorHex = 0xFF8B5CF6L,
        ),
        ComicTaxonomyBucket(
            id = "thriller_noir",
            kind = ComicTaxonomyKind.GENRE,
            anchorPrompt = "polar noir détective enquête meurtre crime mafia thriller suspense espionnage / noir detective crime mystery murder thriller espionage mafia",
            metadataAliases = setOf("polar", "noir", "policier", "crime", "thriller", "suspense", "detective", "enquete", "espionnage", "spy", "mafia", "mystery", "mystere"),
            accentColorHex = 0xFF64748BL,
        ),
        ComicTaxonomyBucket(
            id = "history_war",
            kind = ComicTaxonomyKind.GENRE,
            anchorPrompt = "histoire historique guerre bataille soldat révolution moyen-âge antiquité biographie / historical history war battle soldier revolution antiquity biography",
            metadataAliases = setOf("histoire", "historique", "history", "historical", "guerre", "war", "biographie", "biography", "documentaire", "documentary", "seconde guerre", "wwii", "peplum"),
            accentColorHex = 0xFFB45309L,
        ),
        ComicTaxonomyBucket(
            id = "humor",
            kind = ComicTaxonomyKind.GENRE,
            anchorPrompt = "humour comédie gag drôle satire parodie absurde rigolo caricature / humor comedy gag funny satire parody absurd sitcom",
            metadataAliases = setOf("humour", "humor", "comedie", "comedy", "gag", "satire", "parodie", "parody", "drole", "funny", "absurde"),
            accentColorHex = 0xFFEAB308L,
        ),
        ComicTaxonomyBucket(
            id = "slice_of_life",
            kind = ComicTaxonomyKind.GENRE,
            anchorPrompt = "tranche de vie quotidien intimiste romance famille amitié drame humain émotion / slice of life everyday romance family friendship drama human emotion",
            metadataAliases = setOf("tranche de vie", "slice of life", "quotidien", "chronique", "romance", "amour", "love", "drame", "drama", "social", "autofiction", "roman graphique", "graphic novel"),
            accentColorHex = 0xFFEC4899L,
        ),
        ComicTaxonomyBucket(
            id = "horror_mystery",
            kind = ComicTaxonomyKind.GENRE,
            anchorPrompt = "horreur épouvante monstre vampire zombie fantôme occulte étrange angoisse / horror terror monster vampire zombie ghost occult creepy suspense",
            metadataAliases = setOf("horreur", "horror", "epouvante", "gore", "zombie", "vampire", "occulte", "surnaturel", "supernatural", "angoisse", "lovecraft"),
            accentColorHex = 0xFFDC2626L,
        ),
        ComicTaxonomyBucket(
            id = "western",
            kind = ComicTaxonomyKind.GENRE,
            anchorPrompt = "western cow-boy shérif désert far-west cheval revolver saloon / western cowboy sheriff desert frontier horse saloon",
            metadataAliases = setOf("western", "cowboy", "cow boy", "far west"),
            accentColorHex = 0xFFC2410CL,
        ),
        ComicTaxonomyBucket(
            id = "superhero",
            kind = ComicTaxonomyKind.GENRE,
            anchorPrompt = "super-héros justicier super-pouvoirs vilain masque cape métropole / superhero vigilante superpowers villain cape mask comic book",
            metadataAliases = setOf("super heros", "super hero", "superhero", "superheroes", "comics", "marvel", "dc"),
            accentColorHex = 0xFF2563EBL,
        ),
        ComicTaxonomyBucket(
            id = "mythology_epic",
            kind = ComicTaxonomyKind.GENRE,
            anchorPrompt = "mythologie légende dieux antique épopée héros grec nordique / mythology legend gods ancient epic greek norse",
            metadataAliases = setOf("mythologie", "mythology", "epopee", "epic", "legende", "legend", "antique", "nordique"),
            accentColorHex = 0xFF7C3AEDL,
        ),
        ComicTaxonomyBucket(
            id = "animals_fable",
            kind = ComicTaxonomyKind.GENRE,
            anchorPrompt = "animalier anthropomorphe fable nature animaux forêt / animal anthropomorphic fable wildlife forest creatures",
            metadataAliases = setOf("animalier", "animal", "animals", "anthropomorphe", "fable", "nature", "fauna"),
            accentColorHex = 0xFF16A34AL,
        ),
        ComicTaxonomyBucket(
            id = "youth_family",
            kind = ComicTaxonomyKind.GENRE,
            anchorPrompt = "jeunesse enfance école amitié conte tous publics famille / youth kids children school all ages family tale",
            metadataAliases = setOf("jeunesse", "youth", "kids", "enfant", "enfants", "children", "tous publics", "all ages", "conte", "shonen"),
            accentColorHex = 0xFF14B8A6L,
        ),
        ComicTaxonomyBucket(
            id = "sports",
            kind = ComicTaxonomyKind.GENRE,
            anchorPrompt = "sport compétition match équipe entraînement football basket course boxe / sports competition match team training soccer basketball racing boxing",
            metadataAliases = setOf("sport", "sports", "football", "basket", "basketball", "boxe", "boxing", "course", "racing", "arts martiaux", "martial arts"),
            accentColorHex = 0xFF059669L,
        ),
        ComicTaxonomyBucket(
            id = "poetic_dream",
            kind = ComicTaxonomyKind.GENRE,
            anchorPrompt = "poétique onirique rêve surréaliste contemplation voyage intérieur mélancolie / poetic dreamlike surreal contemplative lyrical melancholy",
            metadataAliases = setOf("poetique", "poetic", "onirique", "dream", "surrealiste", "surreal", "philosophique", "contemplatif"),
            accentColorHex = 0xFF6366F1L,
        ),
    )

    val VISUAL_STYLES: List<ComicTaxonomyBucket> = listOf(
        ComicTaxonomyBucket(
            id = "ligne_claire",
            kind = ComicTaxonomyKind.VISUAL_STYLE,
            anchorPrompt = "clean line comic art clear ink outlines flat crisp colors franco-belgian ligne claire / bande dessinée ligne claire trait net aplats de couleurs",
            accentColorHex = 0xFF0284C7L,
        ),
        ComicTaxonomyBucket(
            id = "painted_watercolor",
            kind = ComicTaxonomyKind.VISUAL_STYLE,
            anchorPrompt = "painted comic illustration direct color watercolor gouache textured brushstrokes / couleur directe peinture aquarelle gouache pinceau illustré",
            accentColorHex = 0xFFD946EFL,
        ),
        ComicTaxonomyBucket(
            id = "black_and_white",
            kind = ComicTaxonomyKind.VISUAL_STYLE,
            anchorPrompt = "black and white monochrome ink comic high contrast screentone hatching / noir et blanc encre de chine monochrome trame hachures",
            accentColorHex = 0xFF52525BL,
        ),
        ComicTaxonomyBucket(
            id = "dark_gothic",
            kind = ComicTaxonomyKind.VISUAL_STYLE,
            anchorPrompt = "dark moody atmospheric shadows chiaroscuro gritty gothic horror comic art / dessin sombre ombres profondes clair-obscur gothique inquiétant",
            accentColorHex = 0xFF991B1BL,
        ),
        ComicTaxonomyBucket(
            id = "dynamic_manga",
            kind = ComicTaxonomyKind.VISUAL_STYLE,
            anchorPrompt = "japanese manga drawing expressive eyes speed lines dynamic action panels / style manga japonais lignes de vitesse cadrage dynamique",
            accentColorHex = 0xFFE11D48L,
        ),
        ComicTaxonomyBucket(
            id = "vibrant_comics",
            kind = ComicTaxonomyKind.VISUAL_STYLE,
            anchorPrompt = "bold american comic book art saturated vibrant colors muscular dynamic shading / dessin comics américain couleurs vives saturées ombrages marqués",
            accentColorHex = 0xFF2563EBL,
        ),
        ComicTaxonomyBucket(
            id = "realistic_detailed",
            kind = ComicTaxonomyKind.VISUAL_STYLE,
            anchorPrompt = "detailed realistic comic painting accurate anatomy fine crosshatching cinematic framing / dessin réaliste très détaillé anatomie précise cadrage cinématographique",
            accentColorHex = 0xFF0F766EL,
        ),
        ComicTaxonomyBucket(
            id = "cartoon_expressive",
            kind = ComicTaxonomyKind.VISUAL_STYLE,
            anchorPrompt = "cartoon caricature playful round shapes exaggerated funny expressive comic art / dessin humoristique caricature formes rondes expressif coloré",
            accentColorHex = 0xFFCA8A04L,
        ),
    )

    val ALL: List<ComicTaxonomyBucket> = GENRES + VISUAL_STYLES
    val GENRES_BY_ID: Map<String, ComicTaxonomyBucket> = GENRES.associateBy { it.id }
    val VISUAL_STYLES_BY_ID: Map<String, ComicTaxonomyBucket> = VISUAL_STYLES.associateBy { it.id }

    fun itemKeyFor(bucket: ComicTaxonomyBucket): String = when (bucket.kind) {
        ComicTaxonomyKind.GENRE -> "$ITEM_KEY_GENRE_PREFIX${bucket.id}"
        ComicTaxonomyKind.VISUAL_STYLE -> "$ITEM_KEY_VISUAL_PREFIX${bucket.id}"
    }

    fun modalityFor(bucket: ComicTaxonomyBucket): SemanticModality = when (bucket.kind) {
        ComicTaxonomyKind.GENRE -> SemanticModality.TEXT
        ComicTaxonomyKind.VISUAL_STYLE -> SemanticModality.IMAGE
    }

    fun contentHashFor(bucket: ComicTaxonomyBucket, modelVersion: String): String =
        "$modelVersion|$TAXONOMY_HASH_TAG|${sha256Hex(bucket.anchorPrompt)}"
}
