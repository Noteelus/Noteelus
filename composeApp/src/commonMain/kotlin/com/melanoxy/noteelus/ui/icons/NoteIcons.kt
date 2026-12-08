package com.melanoxy.noteelus.ui.icons

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import com.melanoxy.noteelus.data.local.domain.model.NoteIcon
import com.melanoxy.noteelus.data.local.domain.model.noteIconColorOf
import com.melanoxy.noteelus.data.local.domain.model.noteIconOf
import com.melanoxy.noteelus.ui.icons.actionbariconpack.FileDescription
import com.melanoxy.noteelus.ui.icons.actionbariconpack.tablerOutline
import com.melanoxy.noteelus.ui.theme.accentColorOf
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.note_icon_book
import noteelus.composeapp.generated.resources.note_icon_briefcase
import noteelus.composeapp.generated.resources.note_icon_bulb
import noteelus.composeapp.generated.resources.note_icon_calendar
import noteelus.composeapp.generated.resources.note_icon_camera
import noteelus.composeapp.generated.resources.note_icon_checklist
import noteelus.composeapp.generated.resources.note_icon_code
import noteelus.composeapp.generated.resources.note_icon_default
import noteelus.composeapp.generated.resources.note_icon_flag
import noteelus.composeapp.generated.resources.note_icon_flame
import noteelus.composeapp.generated.resources.note_icon_heart
import noteelus.composeapp.generated.resources.note_icon_home
import noteelus.composeapp.generated.resources.note_icon_leaf
import noteelus.composeapp.generated.resources.note_icon_map_pin
import noteelus.composeapp.generated.resources.note_icon_movie
import noteelus.composeapp.generated.resources.note_icon_music
import noteelus.composeapp.generated.resources.note_icon_recipe
import noteelus.composeapp.generated.resources.note_icon_rocket
import noteelus.composeapp.generated.resources.note_icon_school
import noteelus.composeapp.generated.resources.note_icon_shopping_cart
import noteelus.composeapp.generated.resources.note_icon_star
import noteelus.composeapp.generated.resources.note_icon_tag
import noteelus.composeapp.generated.resources.note_icon_users
import noteelus.composeapp.generated.resources.note_icon_wallet
import noteelus.composeapp.generated.resources.note_icon_wrench
import org.jetbrains.compose.resources.StringResource

object NoteIcons {
    val Star: ImageVector by lazy {
        tablerOutline(
            "NoteIconStar",
            "M12 17.75l-6.172 3.245l1.179 -6.873l-5 -4.867l6.9 -1l3.086 -6.253l3.086 6.253l6.9 1l-5 4.867l1.179 6.873z",
        )
    }

    val Bulb: ImageVector by lazy {
        tablerOutline(
            "NoteIconBulb",
            "M3 12h1m8 -9v1m8 8h1m-15.4 -6.4l.7 .7m12.1 -.7l-.7 .7",
            "M9 16a5 5 0 1 1 6 0a3.5 3.5 0 0 0 -1 3a2 2 0 0 1 -4 0a3.5 3.5 0 0 0 -1 -3",
            "M9.7 17l4.6 0",
        )
    }

    val Checklist: ImageVector by lazy {
        tablerOutline(
            "NoteIconChecklist",
            "M9.615 20h-2.615a2 2 0 0 1 -2 -2v-12a2 2 0 0 1 2 -2h8a2 2 0 0 1 2 2v8",
            "M14 19l2 2l4 -4",
            "M9 8h4",
            "M9 12h2",
        )
    }

    val Calendar: ImageVector by lazy {
        tablerOutline(
            "NoteIconCalendar",
            "M4 7a2 2 0 0 1 2 -2h12a2 2 0 0 1 2 2v12a2 2 0 0 1 -2 2h-12a2 2 0 0 1 -2 -2v-12z",
            "M16 3v4",
            "M8 3v4",
            "M4 11h16",
            "M11 15h1",
            "M12 15v3",
        )
    }

    val Book: ImageVector by lazy {
        tablerOutline(
            "NoteIconBook",
            "M3 19a9 9 0 0 1 9 0a9 9 0 0 1 9 0",
            "M3 6a9 9 0 0 1 9 0a9 9 0 0 1 9 0",
            "M3 6l0 13",
            "M12 6l0 13",
            "M21 6l0 13",
        )
    }

    val Code: ImageVector by lazy {
        tablerOutline(
            "NoteIconCode",
            "M7 8l-4 4l4 4",
            "M17 8l4 4l-4 4",
            "M14 4l-4 16",
        )
    }

    val Heart: ImageVector by lazy {
        tablerOutline(
            "NoteIconHeart",
            "M19.5 12.572l-7.5 7.428l-7.5 -7.428a5 5 0 1 1 7.5 -6.566a5 5 0 1 1 7.5 6.572",
        )
    }

    val Flame: ImageVector by lazy {
        tablerOutline(
            "NoteIconFlame",
            "M12 12c2 -2.96 0 -7 -1 -8c0 3.038 -1.773 4.741 -3 6c-1.226 1.26 -2 3.24 -2 5a6 6 0 1 0 12 0c0 -1.532 -1.056 -3.94 -2 -5c-1.786 3 -2.791 3 -4 2z",
        )
    }

    val Briefcase: ImageVector by lazy {
        tablerOutline(
            "NoteIconBriefcase",
            "M3 7m0 2a2 2 0 0 1 2 -2h14a2 2 0 0 1 2 2v9a2 2 0 0 1 -2 2h-14a2 2 0 0 1 -2 -2z",
            "M8 7v-2a2 2 0 0 1 2 -2h4a2 2 0 0 1 2 2v2",
            "M12 12l0 .01",
            "M3 13a20 20 0 0 0 18 0",
        )
    }

    val Home: ImageVector by lazy {
        tablerOutline(
            "NoteIconHome",
            "M5 12l-2 0l9 -9l9 9l-2 0",
            "M5 12v7a2 2 0 0 0 2 2h10a2 2 0 0 0 2 -2v-7",
            "M9 21v-6a2 2 0 0 1 2 -2h2a2 2 0 0 1 2 2v6",
        )
    }

    val Wallet: ImageVector by lazy {
        tablerOutline(
            "NoteIconWallet",
            "M17 8v-3a1 1 0 0 0 -1 -1h-10a2 2 0 0 0 0 4h12a1 1 0 0 1 1 1v3m0 4v3a1 1 0 0 1 -1 1h-12a2 2 0 0 1 -2 -2v-12",
            "M20 12v4h-4a2 2 0 0 1 0 -4h4",
        )
    }

    val ShoppingCart: ImageVector by lazy {
        tablerOutline(
            "NoteIconShoppingCart",
            "M6 19m-2 0a2 2 0 1 0 4 0a2 2 0 1 0 -4 0",
            "M17 19m-2 0a2 2 0 1 0 4 0a2 2 0 1 0 -4 0",
            "M17 17h-11v-14h-2",
            "M6 5l14 1l-1 7h-13",
        )
    }

    val MapPin: ImageVector by lazy {
        tablerOutline(
            "NoteIconMapPin",
            "M9 11a3 3 0 1 0 6 0a3 3 0 0 0 -6 0",
            "M17.657 16.657l-4.243 4.243a2 2 0 0 1 -2.827 0l-4.244 -4.243a8 8 0 1 1 11.314 0z",
        )
    }

    val Recipe: ImageVector by lazy {
        tablerOutline(
            "NoteIconRecipe",
            "M19 3v12h-5c-.023 -3.681 .184 -7.406 5 -12zm0 12v6h-1v-3m-10 -14v17m-3 -17v3a3 3 0 1 0 6 0v-3",
        )
    }

    val Music: ImageVector by lazy {
        tablerOutline(
            "NoteIconMusic",
            "M3 17a3 3 0 1 0 6 0a3 3 0 0 0 -6 0",
            "M13 17a3 3 0 1 0 6 0a3 3 0 0 0 -6 0",
            "M9 17v-13h10v13",
            "M9 8h10",
        )
    }

    val Camera: ImageVector by lazy {
        tablerOutline(
            "NoteIconCamera",
            "M5 7h1a2 2 0 0 0 2 -2a1 1 0 0 1 1 -1h6a1 1 0 0 1 1 1a2 2 0 0 0 2 2h1a2 2 0 0 1 2 2v9a2 2 0 0 1 -2 2h-14a2 2 0 0 1 -2 -2v-9a2 2 0 0 1 2 -2",
            "M9 13a3 3 0 1 0 6 0a3 3 0 0 0 -6 0",
        )
    }

    val Movie: ImageVector by lazy {
        tablerOutline(
            "NoteIconMovie",
            "M4 4m0 2a2 2 0 0 1 2 -2h12a2 2 0 0 1 2 2v12a2 2 0 0 1 -2 2h-12a2 2 0 0 1 -2 -2z",
            "M8 4l0 16",
            "M16 4l0 16",
            "M4 8l4 0",
            "M4 16l4 0",
            "M4 12l16 0",
            "M16 8l4 0",
            "M16 16l4 0",
        )
    }

    val Users: ImageVector by lazy {
        tablerOutline(
            "NoteIconUsers",
            "M9 7m-4 0a4 4 0 1 0 8 0a4 4 0 1 0 -8 0",
            "M3 21v-2a4 4 0 0 1 4 -4h4a4 4 0 0 1 4 4v2",
            "M16 3.13a4 4 0 0 1 0 7.75",
            "M21 21v-2a4 4 0 0 0 -3 -3.85",
        )
    }

    val Tag: ImageVector by lazy {
        tablerOutline(
            "NoteIconTag",
            "M7.5 7.5m-1 0a1 1 0 1 0 2 0a1 1 0 1 0 -2 0",
            "M3 6v5.172a2 2 0 0 0 .586 1.414l7.71 7.71a2.41 2.41 0 0 0 3.408 0l5.592 -5.592a2.41 2.41 0 0 0 0 -3.408l-7.71 -7.71a2 2 0 0 0 -1.414 -.586h-5.172a3 3 0 0 0 -3 3z",
        )
    }

    val Flag: ImageVector by lazy {
        tablerOutline(
            "NoteIconFlag",
            "M5 5a5 5 0 0 1 7 0a5 5 0 0 0 7 0v9a5 5 0 0 1 -7 0a5 5 0 0 0 -7 0v-9z",
            "M5 21v-7",
        )
    }

    val Wrench: ImageVector by lazy {
        tablerOutline(
            "NoteIconWrench",
            "M7 10h3v-3l-3.5 -3.5a6 6 0 0 1 8 8l6 6a2 2 0 0 1 -3 3l-6 -6a6 6 0 0 1 -8 -8l3.5 3.5",
        )
    }

    val School: ImageVector by lazy {
        tablerOutline(
            "NoteIconSchool",
            "M22 9l-10 -4l-10 4l10 4l10 -4v6",
            "M6 10.6v5.4a6 3 0 0 0 12 0v-5.4",
        )
    }

    val Leaf: ImageVector by lazy {
        tablerOutline(
            "NoteIconLeaf",
            "M5 21c.5 -4.5 2.5 -8 7 -10",
            "M9 18c6.218 0 10.5 -3.288 11 -12v-2h-4.014c-9 0 -11.986 4 -12 9c0 1 0 3 2 5h3z",
        )
    }

    val Rocket: ImageVector by lazy {
        tablerOutline(
            "NoteIconRocket",
            "M4 13a8 8 0 0 1 7 7a6 6 0 0 0 3 -5a9 9 0 0 0 6 -8a3 3 0 0 0 -3 -3a9 9 0 0 0 -8 6a6 6 0 0 0 -5 3",
            "M7 14a6 6 0 0 0 -3 6a6 6 0 0 0 6 -3",
            "M15 9m-1 0a1 1 0 1 0 2 0a1 1 0 1 0 -2 0",
        )
    }
}

fun noteIconVector(icon: NoteIcon?): ImageVector = when (icon) {
    null -> ActionbarIconPack.FileDescription
    NoteIcon.Star -> NoteIcons.Star
    NoteIcon.Bulb -> NoteIcons.Bulb
    NoteIcon.Checklist -> NoteIcons.Checklist
    NoteIcon.Calendar -> NoteIcons.Calendar
    NoteIcon.Book -> NoteIcons.Book
    NoteIcon.Code -> NoteIcons.Code
    NoteIcon.Heart -> NoteIcons.Heart
    NoteIcon.Flame -> NoteIcons.Flame
    NoteIcon.Briefcase -> NoteIcons.Briefcase
    NoteIcon.Home -> NoteIcons.Home
    NoteIcon.Wallet -> NoteIcons.Wallet
    NoteIcon.ShoppingCart -> NoteIcons.ShoppingCart
    NoteIcon.MapPin -> NoteIcons.MapPin
    NoteIcon.Recipe -> NoteIcons.Recipe
    NoteIcon.Music -> NoteIcons.Music
    NoteIcon.Camera -> NoteIcons.Camera
    NoteIcon.Movie -> NoteIcons.Movie
    NoteIcon.Users -> NoteIcons.Users
    NoteIcon.Tag -> NoteIcons.Tag
    NoteIcon.Flag -> NoteIcons.Flag
    NoteIcon.Wrench -> NoteIcons.Wrench
    NoteIcon.School -> NoteIcons.School
    NoteIcon.Leaf -> NoteIcons.Leaf
    NoteIcon.Rocket -> NoteIcons.Rocket
}

fun noteIconVector(rawIcon: String?): ImageVector = noteIconVector(noteIconOf(rawIcon))

fun noteIconTint(rawColor: String?, fallback: Color): Color =
    noteIconColorOf(rawColor)?.let(::accentColorOf) ?: fallback

fun noteIconLabelResource(icon: NoteIcon?): StringResource = when (icon) {
    null -> Res.string.note_icon_default
    NoteIcon.Star -> Res.string.note_icon_star
    NoteIcon.Bulb -> Res.string.note_icon_bulb
    NoteIcon.Checklist -> Res.string.note_icon_checklist
    NoteIcon.Calendar -> Res.string.note_icon_calendar
    NoteIcon.Book -> Res.string.note_icon_book
    NoteIcon.Code -> Res.string.note_icon_code
    NoteIcon.Heart -> Res.string.note_icon_heart
    NoteIcon.Flame -> Res.string.note_icon_flame
    NoteIcon.Briefcase -> Res.string.note_icon_briefcase
    NoteIcon.Home -> Res.string.note_icon_home
    NoteIcon.Wallet -> Res.string.note_icon_wallet
    NoteIcon.ShoppingCart -> Res.string.note_icon_shopping_cart
    NoteIcon.MapPin -> Res.string.note_icon_map_pin
    NoteIcon.Recipe -> Res.string.note_icon_recipe
    NoteIcon.Music -> Res.string.note_icon_music
    NoteIcon.Camera -> Res.string.note_icon_camera
    NoteIcon.Movie -> Res.string.note_icon_movie
    NoteIcon.Users -> Res.string.note_icon_users
    NoteIcon.Tag -> Res.string.note_icon_tag
    NoteIcon.Flag -> Res.string.note_icon_flag
    NoteIcon.Wrench -> Res.string.note_icon_wrench
    NoteIcon.School -> Res.string.note_icon_school
    NoteIcon.Leaf -> Res.string.note_icon_leaf
    NoteIcon.Rocket -> Res.string.note_icon_rocket
}
