package com.melanoxy.noteelus.ui.icons

import androidx.compose.ui.graphics.vector.ImageVector
import com.melanoxy.noteelus.data.local.domain.model.NoteIcon
import com.melanoxy.noteelus.data.local.domain.model.NoteIconCategory
import com.melanoxy.noteelus.data.local.domain.model.noteIconOf
import com.melanoxy.noteelus.ui.icons.actionbariconpack.FileDescription
import com.melanoxy.noteelus.ui.icons.actionbariconpack.tablerOutline
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.whiteboard_label
import noteelus.composeapp.generated.resources.note_icon_alert
import noteelus.composeapp.generated.resources.note_icon_anchor
import noteelus.composeapp.generated.resources.note_icon_archive
import noteelus.composeapp.generated.resources.note_icon_at
import noteelus.composeapp.generated.resources.note_icon_atom
import noteelus.composeapp.generated.resources.note_icon_award
import noteelus.composeapp.generated.resources.note_icon_baby
import noteelus.composeapp.generated.resources.note_icon_bed
import noteelus.composeapp.generated.resources.note_icon_bell
import noteelus.composeapp.generated.resources.note_icon_bike
import noteelus.composeapp.generated.resources.note_icon_bolt
import noteelus.composeapp.generated.resources.note_icon_book
import noteelus.composeapp.generated.resources.note_icon_bookmark
import noteelus.composeapp.generated.resources.note_icon_box
import noteelus.composeapp.generated.resources.note_icon_briefcase
import noteelus.composeapp.generated.resources.note_icon_broom
import noteelus.composeapp.generated.resources.note_icon_bug
import noteelus.composeapp.generated.resources.note_icon_building
import noteelus.composeapp.generated.resources.note_icon_bulb
import noteelus.composeapp.generated.resources.note_icon_cake
import noteelus.composeapp.generated.resources.note_icon_calculator
import noteelus.composeapp.generated.resources.note_icon_calendar
import noteelus.composeapp.generated.resources.note_icon_camera
import noteelus.composeapp.generated.resources.note_icon_car
import noteelus.composeapp.generated.resources.note_icon_category_creative
import noteelus.composeapp.generated.resources.note_icon_category_general
import noteelus.composeapp.generated.resources.note_icon_category_life
import noteelus.composeapp.generated.resources.note_icon_category_people
import noteelus.composeapp.generated.resources.note_icon_category_symbols
import noteelus.composeapp.generated.resources.note_icon_category_tech
import noteelus.composeapp.generated.resources.note_icon_category_travel
import noteelus.composeapp.generated.resources.note_icon_category_work
import noteelus.composeapp.generated.resources.note_icon_chart
import noteelus.composeapp.generated.resources.note_icon_checklist
import noteelus.composeapp.generated.resources.note_icon_clipboard
import noteelus.composeapp.generated.resources.note_icon_clock
import noteelus.composeapp.generated.resources.note_icon_cloud
import noteelus.composeapp.generated.resources.note_icon_code
import noteelus.composeapp.generated.resources.note_icon_coffee
import noteelus.composeapp.generated.resources.note_icon_compass
import noteelus.composeapp.generated.resources.note_icon_cpu
import noteelus.composeapp.generated.resources.note_icon_credit_card
import noteelus.composeapp.generated.resources.note_icon_crown
import noteelus.composeapp.generated.resources.note_icon_database
import noteelus.composeapp.generated.resources.note_icon_default
import noteelus.composeapp.generated.resources.note_icon_design
import noteelus.composeapp.generated.resources.note_icon_diamond
import noteelus.composeapp.generated.resources.note_icon_done
import noteelus.composeapp.generated.resources.note_icon_eye
import noteelus.composeapp.generated.resources.note_icon_feather
import noteelus.composeapp.generated.resources.note_icon_fitness
import noteelus.composeapp.generated.resources.note_icon_flag
import noteelus.composeapp.generated.resources.note_icon_flame
import noteelus.composeapp.generated.resources.note_icon_flask
import noteelus.composeapp.generated.resources.note_icon_folder
import noteelus.composeapp.generated.resources.note_icon_gaming
import noteelus.composeapp.generated.resources.note_icon_gift
import noteelus.composeapp.generated.resources.note_icon_git_branch
import noteelus.composeapp.generated.resources.note_icon_globe
import noteelus.composeapp.generated.resources.note_icon_hammer
import noteelus.composeapp.generated.resources.note_icon_headphones
import noteelus.composeapp.generated.resources.note_icon_health
import noteelus.composeapp.generated.resources.note_icon_heart
import noteelus.composeapp.generated.resources.note_icon_home
import noteelus.composeapp.generated.resources.note_icon_hourglass
import noteelus.composeapp.generated.resources.note_icon_id_card
import noteelus.composeapp.generated.resources.note_icon_inbox
import noteelus.composeapp.generated.resources.note_icon_infinity
import noteelus.composeapp.generated.resources.note_icon_info
import noteelus.composeapp.generated.resources.note_icon_key
import noteelus.composeapp.generated.resources.note_icon_language
import noteelus.composeapp.generated.resources.note_icon_laptop
import noteelus.composeapp.generated.resources.note_icon_laundry
import noteelus.composeapp.generated.resources.note_icon_leaf
import noteelus.composeapp.generated.resources.note_icon_library
import noteelus.composeapp.generated.resources.note_icon_link
import noteelus.composeapp.generated.resources.note_icon_lock
import noteelus.composeapp.generated.resources.note_icon_luggage
import noteelus.composeapp.generated.resources.note_icon_magnet
import noteelus.composeapp.generated.resources.note_icon_mail
import noteelus.composeapp.generated.resources.note_icon_map
import noteelus.composeapp.generated.resources.note_icon_map_pin
import noteelus.composeapp.generated.resources.note_icon_megaphone
import noteelus.composeapp.generated.resources.note_icon_message
import noteelus.composeapp.generated.resources.note_icon_microphone
import noteelus.composeapp.generated.resources.note_icon_mood_smile
import noteelus.composeapp.generated.resources.note_icon_moon
import noteelus.composeapp.generated.resources.note_icon_mountain
import noteelus.composeapp.generated.resources.note_icon_movie
import noteelus.composeapp.generated.resources.note_icon_music
import noteelus.composeapp.generated.resources.note_icon_newspaper
import noteelus.composeapp.generated.resources.note_icon_notebook
import noteelus.composeapp.generated.resources.note_icon_palette
import noteelus.composeapp.generated.resources.note_icon_paperclip
import noteelus.composeapp.generated.resources.note_icon_paw
import noteelus.composeapp.generated.resources.note_icon_pencil
import noteelus.composeapp.generated.resources.note_icon_phone
import noteelus.composeapp.generated.resources.note_icon_pill
import noteelus.composeapp.generated.resources.note_icon_pin
import noteelus.composeapp.generated.resources.note_icon_plane
import noteelus.composeapp.generated.resources.note_icon_plant
import noteelus.composeapp.generated.resources.note_icon_presentation
import noteelus.composeapp.generated.resources.note_icon_puzzle
import noteelus.composeapp.generated.resources.note_icon_question
import noteelus.composeapp.generated.resources.note_icon_quote
import noteelus.composeapp.generated.resources.note_icon_receipt
import noteelus.composeapp.generated.resources.note_icon_recipe
import noteelus.composeapp.generated.resources.note_icon_repeat
import noteelus.composeapp.generated.resources.note_icon_robot
import noteelus.composeapp.generated.resources.note_icon_rocket
import noteelus.composeapp.generated.resources.note_icon_ruler
import noteelus.composeapp.generated.resources.note_icon_run
import noteelus.composeapp.generated.resources.note_icon_scale
import noteelus.composeapp.generated.resources.note_icon_school
import noteelus.composeapp.generated.resources.note_icon_scissors
import noteelus.composeapp.generated.resources.note_icon_send
import noteelus.composeapp.generated.resources.note_icon_server
import noteelus.composeapp.generated.resources.note_icon_share
import noteelus.composeapp.generated.resources.note_icon_shield
import noteelus.composeapp.generated.resources.note_icon_shopping_bag
import noteelus.composeapp.generated.resources.note_icon_shopping_cart
import noteelus.composeapp.generated.resources.note_icon_smartphone
import noteelus.composeapp.generated.resources.note_icon_sparkles
import noteelus.composeapp.generated.resources.note_icon_star
import noteelus.composeapp.generated.resources.note_icon_stethoscope
import noteelus.composeapp.generated.resources.note_icon_sun
import noteelus.composeapp.generated.resources.note_icon_tag
import noteelus.composeapp.generated.resources.note_icon_target
import noteelus.composeapp.generated.resources.note_icon_tent
import noteelus.composeapp.generated.resources.note_icon_terminal
import noteelus.composeapp.generated.resources.note_icon_thumb_up
import noteelus.composeapp.generated.resources.note_icon_train
import noteelus.composeapp.generated.resources.note_icon_tree
import noteelus.composeapp.generated.resources.note_icon_trending_up
import noteelus.composeapp.generated.resources.note_icon_trophy
import noteelus.composeapp.generated.resources.note_icon_umbrella
import noteelus.composeapp.generated.resources.note_icon_user
import noteelus.composeapp.generated.resources.note_icon_users
import noteelus.composeapp.generated.resources.note_icon_utensils
import noteelus.composeapp.generated.resources.note_icon_video_call
import noteelus.composeapp.generated.resources.note_icon_wallet
import noteelus.composeapp.generated.resources.note_icon_wifi
import noteelus.composeapp.generated.resources.note_icon_wine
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

    val Clock: ImageVector by lazy {
        tablerOutline(
            "NoteIconClock",
            "M3 12a9 9 0 1 0 18 0a9 9 0 0 0 -18 0",
            "M12 7v5l3 3",
        )
    }

    val Bell: ImageVector by lazy {
        tablerOutline(
            "NoteIconBell",
            "M10 5a2 2 0 1 1 4 0a7 7 0 0 1 4 6v3a4 4 0 0 0 2 3h-16a4 4 0 0 0 2 -3v-3a7 7 0 0 1 4 -6",
            "M9 17v1a3 3 0 0 0 6 0v-1",
        )
    }

    val Mail: ImageVector by lazy {
        tablerOutline(
            "NoteIconMail",
            "M3 7a2 2 0 0 1 2 -2h14a2 2 0 0 1 2 2v10a2 2 0 0 1 -2 2h-14a2 2 0 0 1 -2 -2v-10z",
            "M3 7l9 6l9 -6",
        )
    }

    val Message: ImageVector by lazy {
        tablerOutline(
            "NoteIconMessage",
            "M8 9h8",
            "M8 13h6",
            "M18 4a3 3 0 0 1 3 3v8a3 3 0 0 1 -3 3h-5l-5 3v-3h-2a3 3 0 0 1 -3 -3v-8a3 3 0 0 1 3 -3h12z",
        )
    }

    val Phone: ImageVector by lazy {
        tablerOutline(
            "NoteIconPhone",
            "M5 4h4l2 5l-2.5 1.5a11 11 0 0 0 5 5l1.5 -2.5l5 2v4a2 2 0 0 1 -2 2a16 16 0 0 1 -15 -15a2 2 0 0 1 2 -2",
        )
    }

    val Plane: ImageVector by lazy {
        tablerOutline(
            "NoteIconPlane",
            "M16 10h4a2 2 0 0 1 0 4h-4l-4 7h-3l2 -7h-4l-2 2h-3l2 -4l-2 -4h3l2 2h4l-2 -7h3z",
        )
    }

    val Car: ImageVector by lazy {
        tablerOutline(
            "NoteIconCar",
            "M7 17m-2 0a2 2 0 1 0 4 0a2 2 0 1 0 -4 0",
            "M17 17m-2 0a2 2 0 1 0 4 0a2 2 0 1 0 -4 0",
            "M5 17h-2v-6l2 -5h9l4 5h1a2 2 0 0 1 2 2v4h-2m-4 0h-6m-6 -6h15m-6 0v-5",
        )
    }

    val Coffee: ImageVector by lazy {
        tablerOutline(
            "NoteIconCoffee",
            "M3 14c.83 .642 2.077 1.017 3.5 1c1.423 .017 2.67 -.358 3.5 -1c.83 -.642 2.077 -1.017 3.5 -1c1.423 -.017 2.67 .358 3.5 1",
            "M8 3a2.4 2.4 0 0 0 -1 2a2.4 2.4 0 0 0 1 2",
            "M12 3a2.4 2.4 0 0 0 -1 2a2.4 2.4 0 0 0 1 2",
            "M3 10h14v5a6 6 0 0 1 -6 6h-2a6 6 0 0 1 -6 -6v-5z",
            "M16.746 16.726a3 3 0 1 0 .252 -5.555",
        )
    }

    val Gift: ImageVector by lazy {
        tablerOutline(
            "NoteIconGift",
            "M3 8m0 1a1 1 0 0 1 1 -1h16a1 1 0 0 1 1 1v2a1 1 0 0 1 -1 1h-16a1 1 0 0 1 -1 -1z",
            "M12 8l0 13",
            "M19 12v7a2 2 0 0 1 -2 2h-10a2 2 0 0 1 -2 -2v-7",
            "M7.5 8a2.5 2.5 0 0 1 0 -5a4.8 8 0 0 1 4.5 5a4.8 8 0 0 1 4.5 -5a2.5 2.5 0 0 1 0 5",
        )
    }

    val Trophy: ImageVector by lazy {
        tablerOutline(
            "NoteIconTrophy",
            "M8 21l8 0",
            "M12 17l0 4",
            "M7 4l10 0",
            "M17 4v8a5 5 0 0 1 -10 0v-8",
            "M5 9m-2 0a2 2 0 1 0 4 0a2 2 0 1 0 -4 0",
            "M19 9m-2 0a2 2 0 1 0 4 0a2 2 0 1 0 -4 0",
        )
    }

    val Fitness: ImageVector by lazy {
        tablerOutline(
            "NoteIconFitness",
            "M2 12h1",
            "M6 8h-2a1 1 0 0 0 -1 1v6a1 1 0 0 0 1 1h2",
            "M6 7v10a1 1 0 0 0 1 1h1a1 1 0 0 0 1 -1v-10a1 1 0 0 0 -1 -1h-1a1 1 0 0 0 -1 1z",
            "M9 12h6",
            "M15 7v10a1 1 0 0 0 1 1h1a1 1 0 0 0 1 -1v-10a1 1 0 0 0 -1 -1h-1a1 1 0 0 0 -1 1z",
            "M18 8h2a1 1 0 0 1 1 1v6a1 1 0 0 1 -1 1h-2",
            "M22 12h-1",
        )
    }

    val Health: ImageVector by lazy {
        tablerOutline(
            "NoteIconHealth",
            "M8 8v-2a2 2 0 0 1 2 -2h4a2 2 0 0 1 2 2v2",
            "M4 8m0 2a2 2 0 0 1 2 -2h12a2 2 0 0 1 2 2v8a2 2 0 0 1 -2 2h-12a2 2 0 0 1 -2 -2z",
            "M10 14h4",
            "M12 12v4",
        )
    }

    val Brush: ImageVector by lazy {
        tablerOutline(
            "NoteIconBrush",
            "M3 21v-4a4 4 0 1 1 4 4h-4",
            "M21 3a16 16 0 0 0 -12.8 10.2",
            "M21 3a16 16 0 0 1 -10.2 12.8",
            "M10.6 9a9 9 0 0 1 4.4 4.4",
        )
    }

    val Sun: ImageVector by lazy {
        tablerOutline(
            "NoteIconSun",
            "M12 12m-4 0a4 4 0 1 0 8 0a4 4 0 1 0 -8 0",
            "M3 12h1m8 -9v1m8 8h1m-9 8v1m-6.4 -15.4l.7 .7m12.1 -.7l-.7 .7m0 11.4l.7 .7m-12.1 -.7l-.7 .7",
        )
    }

    val Moon: ImageVector by lazy {
        tablerOutline(
            "NoteIconMoon",
            "M12 3c.132 0 .263 0 .393 0a7.5 7.5 0 0 0 7.92 12.446a9 9 0 1 1 -8.313 -12.454z",
        )
    }

    val Bolt: ImageVector by lazy {
        tablerOutline(
            "NoteIconBolt",
            "M13 3l0 7l6 0l-8 11l0 -7l-6 0l8 -11",
        )
    }

    val ChartBar: ImageVector by lazy {
        tablerOutline(
            "NoteIconChartBar",
            "M3 13a1 1 0 0 1 1 -1h4a1 1 0 0 1 1 1v6a1 1 0 0 1 -1 1h-4a1 1 0 0 1 -1 -1z",
            "M15 9a1 1 0 0 1 1 -1h4a1 1 0 0 1 1 1v10a1 1 0 0 1 -1 1h-4a1 1 0 0 1 -1 -1z",
            "M9 5a1 1 0 0 1 1 -1h4a1 1 0 0 1 1 1v14a1 1 0 0 1 -1 1h-4a1 1 0 0 1 -1 -1z",
            "M4 20h14",
        )
    }

    val Database: ImageVector by lazy {
        tablerOutline(
            "NoteIconDatabase",
            "M12 6m-8 0a8 3 0 1 0 16 0a8 3 0 1 0 -16 0",
            "M4 6v6a8 3 0 0 0 16 0v-6",
            "M4 12v6a8 3 0 0 0 16 0v-6",
        )
    }

    val Terminal: ImageVector by lazy {
        tablerOutline(
            "NoteIconTerminal",
            "M5 7l5 5l-5 5",
            "M12 19l7 0",
        )
    }

    val Bug: ImageVector by lazy {
        tablerOutline(
            "NoteIconBug",
            "M9 9v-1a3 3 0 0 1 6 0v1",
            "M8 9h8a6 6 0 0 1 1 3v3a5 5 0 0 1 -10 0v-3a6 6 0 0 1 1 -3",
            "M3 13l4 0",
            "M17 13l4 0",
            "M12 20l0 -6",
            "M4 19l3.35 -2",
            "M20 19l-3.35 -2",
            "M4 7l3.75 2.4",
            "M20 7l-3.75 2.4",
        )
    }

    val Compass: ImageVector by lazy {
        tablerOutline(
            "NoteIconCompass",
            "M8 16l2 -6l6 -2l-2 6l-6 2",
            "M12 12m-9 0a9 9 0 1 0 18 0a9 9 0 1 0 -18 0",
            "M12 3l0 2",
            "M12 19l0 2",
            "M3 12l2 0",
            "M19 12l2 0",
        )
    }

    val Gaming: ImageVector by lazy {
        tablerOutline(
            "NoteIconGaming",
            "M12 5h3.5a5 5 0 0 1 0 10h-5.5l-4.015 4.227a2.3 2.3 0 0 1 -3.923 -2.035l1.634 -8.173a5 5 0 0 1 4.904 -4.019h3.4z",
            "M14 15l4.07 4.284a2.3 2.3 0 0 0 3.925 -2.023l-1.6 -8.232",
            "M8 9v2",
            "M7 10h2",
            "M14 10h2",
        )
    }

    val Archive: ImageVector by lazy {
        tablerOutline(
            "NoteIconArchive",
            "M3 4m0 2a2 2 0 0 1 2 -2h14a2 2 0 0 1 2 2v0a2 2 0 0 1 -2 2h-14a2 2 0 0 1 -2 -2z",
            "M5 8v10a2 2 0 0 0 2 2h10a2 2 0 0 0 2 -2v-10",
            "M10 12l4 0",
        )
    }

    val Pin: ImageVector by lazy {
        tablerOutline(
            "NoteIconPin",
            "M15 4.5l-4 4l-4 1.5l-1.5 1.5l7 7l1.5 -1.5l1.5 -4l4 -4",
            "M9 15l-4.5 4.5",
            "M14.5 4l5.5 5.5",
        )
    }

    val Bookmark: ImageVector by lazy {
        tablerOutline(
            "NoteIconBookmark",
            "M18 7v14l-6 -4l-6 4v-14a4 4 0 0 1 4 -4h4a4 4 0 0 1 4 4z",
        )
    }

    val Sparkles: ImageVector by lazy {
        tablerOutline(
            "NoteIconSparkles",
            "M16 18a2 2 0 0 1 2 2a2 2 0 0 1 2 -2a2 2 0 0 1 -2 -2a2 2 0 0 1 -2 2zm0 -12a2 2 0 0 1 2 2a2 2 0 0 1 2 -2a2 2 0 0 1 -2 -2a2 2 0 0 1 -2 2zm-7 12a6 6 0 0 1 6 -6a6 6 0 0 1 -6 -6a6 6 0 0 1 -6 6a6 6 0 0 1 6 6z",
        )
    }

    val Crown: ImageVector by lazy {
        tablerOutline(
            "NoteIconCrown",
            "M12 6l4 6l5 -4l-2 10h-14l-2 -10l5 4z",
        )
    }

    val Diamond: ImageVector by lazy {
        tablerOutline(
            "NoteIconDiamond",
            "M6 5h12l3 5l-8.5 9.5a.7 .7 0 0 1 -1 0l-8.5 -9.5l3 -5",
            "M10 12l-2 -2.2l.6 -1",
        )
    }

    val Award: ImageVector by lazy {
        tablerOutline(
            "NoteIconAward",
            "M12 9m-6 0a6 6 0 1 0 12 0a6 6 0 1 0 -12 0",
            "M12 15l3.4 5.89l1.598 -3.233l3.598 .232l-3.4 -5.889",
            "M6.802 12l-3.4 5.89l3.598 -.233l1.598 3.232l3.4 -5.889",
        )
    }

    val Hourglass: ImageVector by lazy {
        tablerOutline(
            "NoteIconHourglass",
            "M6.5 7h11",
            "M6.5 17h11",
            "M6 20v-2a6 6 0 1 1 12 0v2a1 1 0 0 1 -1 1h-10a1 1 0 0 1 -1 -1z",
            "M6 4v2a6 6 0 1 0 12 0v-2a1 1 0 0 0 -1 -1h-10a1 1 0 0 0 -1 1z",
        )
    }

    val Target: ImageVector by lazy {
        tablerOutline(
            "NoteIconTarget",
            "M12 12m-1 0a1 1 0 1 0 2 0a1 1 0 1 0 -2 0",
            "M12 12m-5 0a5 5 0 1 0 10 0a5 5 0 1 0 -10 0",
            "M12 12m-9 0a9 9 0 1 0 18 0a9 9 0 1 0 -18 0",
        )
    }

    val TrendingUp: ImageVector by lazy {
        tablerOutline(
            "NoteIconTrendingUp",
            "M3 17l6 -6l4 4l8 -8",
            "M14 7l7 0l0 7",
        )
    }

    val Presentation: ImageVector by lazy {
        tablerOutline(
            "NoteIconPresentation",
            "M3 4l18 0",
            "M4 4v10a2 2 0 0 0 2 2h12a2 2 0 0 0 2 -2v-10",
            "M12 16l0 4",
            "M9 20l6 0",
            "M8 12l3 -3l2 2l3 -3",
        )
    }

    val Clipboard: ImageVector by lazy {
        tablerOutline(
            "NoteIconClipboard",
            "M9 5h-2a2 2 0 0 0 -2 2v12a2 2 0 0 0 2 2h10a2 2 0 0 0 2 -2v-12a2 2 0 0 0 -2 -2h-2",
            "M9 3m0 2a2 2 0 0 1 2 -2h2a2 2 0 0 1 2 2v0a2 2 0 0 1 -2 2h-2a2 2 0 0 1 -2 -2z",
            "M9 12h6",
            "M9 16h6",
        )
    }

    val Inbox: ImageVector by lazy {
        tablerOutline(
            "NoteIconInbox",
            "M4 4m0 2a2 2 0 0 1 2 -2h12a2 2 0 0 1 2 2v12a2 2 0 0 1 -2 2h-12a2 2 0 0 1 -2 -2z",
            "M4 13h3l3 3h4l3 -3h3",
        )
    }

    val Folder: ImageVector by lazy {
        tablerOutline(
            "NoteIconFolder",
            "M5 4h4l3 3h7a2 2 0 0 1 2 2v8a2 2 0 0 1 -2 2h-14a2 2 0 0 1 -2 -2v-11a2 2 0 0 1 2 -2",
        )
    }

    val Notebook: ImageVector by lazy {
        tablerOutline(
            "NoteIconNotebook",
            "M6 4h11a2 2 0 0 1 2 2v12a2 2 0 0 1 -2 2h-11a1 1 0 0 1 -1 -1v-14a1 1 0 0 1 1 -1m3 0v18",
            "M13 8l2 0",
            "M13 12l2 0",
        )
    }

    val Pencil: ImageVector by lazy {
        tablerOutline(
            "NoteIconPencil",
            "M4 20h4l10.5 -10.5a2.828 2.828 0 1 0 -4 -4l-10.5 10.5v4",
            "M13.5 6.5l4 4",
        )
    }

    val Scale: ImageVector by lazy {
        tablerOutline(
            "NoteIconScale",
            "M7 20l10 0",
            "M6 6l6 -1l6 1",
            "M12 3l0 17",
            "M9 12l-3 -6l-3 6a3 3 0 0 0 6 0",
            "M21 12l-3 -6l-3 6a3 3 0 0 0 6 0",
        )
    }

    val Server: ImageVector by lazy {
        tablerOutline(
            "NoteIconServer",
            "M3 4m0 3a3 3 0 0 1 3 -3h12a3 3 0 0 1 3 3v2a3 3 0 0 1 -3 3h-12a3 3 0 0 1 -3 -3z",
            "M3 12m0 3a3 3 0 0 1 3 -3h12a3 3 0 0 1 3 3v2a3 3 0 0 1 -3 3h-12a3 3 0 0 1 -3 -3z",
            "M7 8l0 .01",
            "M7 16l0 .01",
        )
    }

    val Cloud: ImageVector by lazy {
        tablerOutline(
            "NoteIconCloud",
            "M6.657 18c-2.572 0 -4.657 -2.007 -4.657 -4.483c0 -2.475 2.085 -4.482 4.657 -4.482c.393 -1.762 1.794 -3.2 3.675 -3.773c1.88 -.572 3.956 -.193 5.444 1c1.488 1.19 2.162 3.007 1.77 4.769h.99c1.913 0 3.464 1.56 3.464 3.486c0 1.927 -1.551 3.487 -3.465 3.487h-11.878",
        )
    }

    val Cpu: ImageVector by lazy {
        tablerOutline(
            "NoteIconCpu",
            "M5 5m0 1a1 1 0 0 1 1 -1h12a1 1 0 0 1 1 1v12a1 1 0 0 1 -1 1h-12a1 1 0 0 1 -1 -1z",
            "M9 9h6v6h-6z",
            "M3 10h2",
            "M3 14h2",
            "M10 3v2",
            "M14 3v2",
            "M21 10h-2",
            "M21 14h-2",
            "M14 21v-2",
            "M10 21v-2",
        )
    }

    val Laptop: ImageVector by lazy {
        tablerOutline(
            "NoteIconLaptop",
            "M3 19l18 0",
            "M5 6m0 1a1 1 0 0 1 1 -1h12a1 1 0 0 1 1 1v8a1 1 0 0 1 -1 1h-12a1 1 0 0 1 -1 -1z",
        )
    }

    val Smartphone: ImageVector by lazy {
        tablerOutline(
            "NoteIconSmartphone",
            "M6 5a2 2 0 0 1 2 -2h8a2 2 0 0 1 2 2v14a2 2 0 0 1 -2 2h-8a2 2 0 0 1 -2 -2v-14z",
            "M11 4h2",
            "M12 17v.01",
        )
    }

    val Wifi: ImageVector by lazy {
        tablerOutline(
            "NoteIconWifi",
            "M12 18l.01 0",
            "M9.172 15.172a4 4 0 0 1 5.656 0",
            "M6.343 12.343a8 8 0 0 1 11.314 0",
            "M3.515 9.515c4.686 -4.687 12.284 -4.687 17 0",
        )
    }

    val Globe: ImageVector by lazy {
        tablerOutline(
            "NoteIconGlobe",
            "M3 12a9 9 0 1 0 18 0a9 9 0 0 0 -18 0",
            "M3.6 9h16.8",
            "M3.6 15h16.8",
            "M11.5 3a17 17 0 0 0 0 18",
            "M12.5 3a17 17 0 0 1 0 18",
        )
    }

    val GitBranch: ImageVector by lazy {
        tablerOutline(
            "NoteIconGitBranch",
            "M7 18m-2 0a2 2 0 1 0 4 0a2 2 0 1 0 -4 0",
            "M7 6m-2 0a2 2 0 1 0 4 0a2 2 0 1 0 -4 0",
            "M17 6m-2 0a2 2 0 1 0 4 0a2 2 0 1 0 -4 0",
            "M7 8l0 8",
            "M9 18h6a2 2 0 0 0 2 -2v-5",
            "M14 14l3 -3l3 3",
        )
    }

    val Robot: ImageVector by lazy {
        tablerOutline(
            "NoteIconRobot",
            "M6 4m0 2a2 2 0 0 1 2 -2h8a2 2 0 0 1 2 2v4a2 2 0 0 1 -2 2h-8a2 2 0 0 1 -2 -2z",
            "M12 2v2",
            "M9 12v9",
            "M15 12v9",
            "M5 16l4 -2",
            "M15 14l4 2",
            "M9 18h6",
            "M10 8v.01",
            "M14 8v.01",
        )
    }

    val Shield: ImageVector by lazy {
        tablerOutline(
            "NoteIconShield",
            "M12 3a12 12 0 0 0 8.5 3a12 12 0 0 1 -8.5 15a12 12 0 0 1 -8.5 -15a12 12 0 0 0 8.5 -3",
        )
    }

    val Key: ImageVector by lazy {
        tablerOutline(
            "NoteIconKey",
            "M16.555 3.843l3.602 3.602a2.877 2.877 0 0 1 0 4.069l-2.643 2.643a2.877 2.877 0 0 1 -4.069 0l-.301 -.301l-6.558 6.558a2 2 0 0 1 -1.239 .578l-.175 .008h-1.172a1 1 0 0 1 -.993 -.883l-.007 -.117v-1.172a2 2 0 0 1 .467 -1.284l.119 -.13l.414 -.414h2v-2h2v-2l2.144 -2.144l-.301 -.301a2.877 2.877 0 0 1 0 -4.069l2.643 -2.643a2.877 2.877 0 0 1 4.069 0z",
            "M15 9h.01",
        )
    }

    val Lock: ImageVector by lazy {
        tablerOutline(
            "NoteIconLock",
            "M5 13a2 2 0 0 1 2 -2h10a2 2 0 0 1 2 2v6a2 2 0 0 1 -2 2h-10a2 2 0 0 1 -2 -2v-6z",
            "M11 16a1 1 0 1 0 2 0a1 1 0 0 0 -2 0",
            "M8 11v-4a4 4 0 1 1 8 0v4",
        )
    }

    val User: ImageVector by lazy {
        tablerOutline(
            "NoteIconUser",
            "M8 7a4 4 0 1 0 8 0a4 4 0 0 0 -8 0",
            "M6 21v-2a4 4 0 0 1 4 -4h4a4 4 0 0 1 4 4v2",
        )
    }

    val IdCard: ImageVector by lazy {
        tablerOutline(
            "NoteIconIdCard",
            "M3 4m0 3a3 3 0 0 1 3 -3h12a3 3 0 0 1 3 3v10a3 3 0 0 1 -3 3h-12a3 3 0 0 1 -3 -3z",
            "M9 10m-2 0a2 2 0 1 0 4 0a2 2 0 1 0 -4 0",
            "M15 8l2 0",
            "M15 12l2 0",
            "M7 16l10 0",
        )
    }

    val Building: ImageVector by lazy {
        tablerOutline(
            "NoteIconBuilding",
            "M3 21l18 0",
            "M9 8l1 0",
            "M9 12l1 0",
            "M9 16l1 0",
            "M14 8l1 0",
            "M14 12l1 0",
            "M14 16l1 0",
            "M5 21v-16a2 2 0 0 1 2 -2h10a2 2 0 0 1 2 2v16",
        )
    }

    val VideoCall: ImageVector by lazy {
        tablerOutline(
            "NoteIconVideoCall",
            "M15 10l4.553 -2.276a1 1 0 0 1 1.447 .894v6.764a1 1 0 0 1 -1.447 .894l-4.553 -2.276v-4z",
            "M3 6m0 2a2 2 0 0 1 2 -2h8a2 2 0 0 1 2 2v8a2 2 0 0 1 -2 2h-8a2 2 0 0 1 -2 -2z",
        )
    }

    val Megaphone: ImageVector by lazy {
        tablerOutline(
            "NoteIconMegaphone",
            "M18 8a3 3 0 0 1 0 6",
            "M10 8v11a1 1 0 0 1 -1 1h-1a1 1 0 0 1 -1 -1v-5",
            "M12 8h0l4.524 -3.77a.9 .9 0 0 1 1.476 .692v12.156a.9 .9 0 0 1 -1.476 .692l-4.524 -3.77h-8a1 1 0 0 1 -1 -1v-4a1 1 0 0 1 1 -1h8",
        )
    }

    val Send: ImageVector by lazy {
        tablerOutline(
            "NoteIconSend",
            "M10 14l11 -11",
            "M21 3l-6.5 18a.55 .55 0 0 1 -1 0l-3.5 -7l-7 -3.5a.55 .55 0 0 1 0 -1l18 -6.5",
        )
    }

    val Share: ImageVector by lazy {
        tablerOutline(
            "NoteIconShare",
            "M6 12m-3 0a3 3 0 1 0 6 0a3 3 0 1 0 -6 0",
            "M18 6m-3 0a3 3 0 1 0 6 0a3 3 0 1 0 -6 0",
            "M18 18m-3 0a3 3 0 1 0 6 0a3 3 0 1 0 -6 0",
            "M8.7 10.7l6.6 -3.4",
            "M8.7 13.3l6.6 3.4",
        )
    }

    val At: ImageVector by lazy {
        tablerOutline(
            "NoteIconAt",
            "M12 12m-4 0a4 4 0 1 0 8 0a4 4 0 1 0 -8 0",
            "M16 12v1.5a2.5 2.5 0 0 0 5 0v-1.5a9 9 0 1 0 -5.5 8.28",
        )
    }

    val MoodSmile: ImageVector by lazy {
        tablerOutline(
            "NoteIconMoodSmile",
            "M12 12m-9 0a9 9 0 1 0 18 0a9 9 0 1 0 -18 0",
            "M9 10l.01 0",
            "M15 10l.01 0",
            "M9.5 15a3.5 3.5 0 0 0 5 0",
        )
    }

    val ThumbUp: ImageVector by lazy {
        tablerOutline(
            "NoteIconThumbUp",
            "M7 11v8a1 1 0 0 1 -1 1h-2a1 1 0 0 1 -1 -1v-7a1 1 0 0 1 1 -1h3a4 4 0 0 0 4 -4v-1a2 2 0 0 1 4 0v5h3a2 2 0 0 1 2 2l-1 5a2 3 0 0 1 -2 2h-7a3 3 0 0 1 -3 -3",
        )
    }

    val Newspaper: ImageVector by lazy {
        tablerOutline(
            "NoteIconNewspaper",
            "M16 6h3a1 1 0 0 1 1 1v11a2 2 0 0 1 -4 0v-13a1 1 0 0 0 -1 -1h-10a1 1 0 0 0 -1 1v12a3 3 0 0 0 3 3h11",
            "M8 8l4 0",
            "M8 12l4 0",
            "M8 16l4 0",
        )
    }

    val CreditCard: ImageVector by lazy {
        tablerOutline(
            "NoteIconCreditCard",
            "M3 5m0 3a3 3 0 0 1 3 -3h12a3 3 0 0 1 3 3v8a3 3 0 0 1 -3 3h-12a3 3 0 0 1 -3 -3z",
            "M3 10l18 0",
            "M7 15l.01 0",
            "M11 15l2 0",
        )
    }

    val Receipt: ImageVector by lazy {
        tablerOutline(
            "NoteIconReceipt",
            "M5 21v-16a2 2 0 0 1 2 -2h10a2 2 0 0 1 2 2v16l-3 -2l-2 2l-2 -2l-2 2l-2 -2l-3 2m4 -14h6m-6 4h6m-2 4h2",
        )
    }

    val ShoppingBag: ImageVector by lazy {
        tablerOutline(
            "NoteIconShoppingBag",
            "M6.331 8h11.339a2 2 0 0 1 1.977 2.304l-1.255 8.152a3 3 0 0 1 -2.966 2.544h-6.852a3 3 0 0 1 -2.965 -2.544l-1.255 -8.152a2 2 0 0 1 1.977 -2.304z",
            "M9 11v-5a3 3 0 0 1 6 0v5",
        )
    }

    val Cake: ImageVector by lazy {
        tablerOutline(
            "NoteIconCake",
            "M3 20h18v-8a3 3 0 0 0 -3 -3h-12a3 3 0 0 0 -3 3v8z",
            "M3 14.803c.312 .135 .654 .204 1 .197a2.4 2.4 0 0 0 2 -1a2.4 2.4 0 0 1 2 -1a2.4 2.4 0 0 1 2 1a2.4 2.4 0 0 0 2 1a2.4 2.4 0 0 0 2 -1a2.4 2.4 0 0 1 2 -1a2.4 2.4 0 0 1 2 1a2.4 2.4 0 0 0 2 1c.35 .007 .692 -.062 1 -.197",
            "M12 4l1.465 1.638a2 2 0 1 1 -3.015 .099l1.55 -1.737z",
        )
    }

    val Pill: ImageVector by lazy {
        tablerOutline(
            "NoteIconPill",
            "M4.5 12.5l8 -8a4.94 4.94 0 0 1 7 7l-8 8a4.94 4.94 0 0 1 -7 -7",
            "M8.5 8.5l7 7",
        )
    }

    val Paw: ImageVector by lazy {
        tablerOutline(
            "NoteIconPaw",
            "M14.7 13.5c-1.1 -2 -1.441 -2.5 -2.7 -2.5c-1.259 0 -1.736 .755 -2.836 2.747c-.942 1.703 -2.846 1.845 -3.321 3.291c-.097 .265 -.145 .677 -.143 .962c0 1.176 .787 2 1.8 2c1.259 0 3 -1 4.5 -1s3.241 1 4.5 1c1.013 0 1.8 -.823 1.8 -2c0 -.285 -.049 -.697 -.146 -.962c-.475 -1.451 -2.512 -1.835 -3.454 -3.538z",
            "M20.188 8.082a1.039 1.039 0 0 0 -.406 -.082h-.015c-.735 .012 -1.56 .75 -1.993 1.866c-.519 1.335 -.28 2.7 .538 3.052c.129 .055 .267 .082 .406 .082c.739 0 1.575 -.742 2.011 -1.866c.516 -1.335 .273 -2.7 -.54 -3.052z",
            "M9.474 9c.055 0 .109 0 .163 -.011c.944 -.128 1.533 -1.346 1.32 -2.722c-.203 -1.297 -1.097 -2.267 -1.993 -2.267c-.055 0 -.109 0 -.163 .011c-.944 .128 -1.533 1.346 -1.32 2.722c.203 1.297 1.097 2.267 1.993 2.267z",
            "M16.456 6.733c.214 -1.376 -.375 -2.594 -1.32 -2.722a1.164 1.164 0 0 0 -.162 -.011c-.896 0 -1.79 .97 -1.993 2.267c-.213 1.376 .376 2.594 1.32 2.722c.054 .007 .108 .011 .162 .011c.896 0 1.79 -.97 1.993 -2.267z",
            "M5.69 12.918c.816 -.352 1.054 -1.719 .536 -3.052c-.436 -1.124 -1.271 -1.866 -2.009 -1.866c-.14 0 -.277 .027 -.407 .082c-.816 .352 -1.054 1.719 -.536 3.052c.436 1.124 1.271 1.866 2.009 1.866c.14 0 .277 -.027 .407 -.082z",
        )
    }

    val Hammer: ImageVector by lazy {
        tablerOutline(
            "NoteIconHammer",
            "M11.414 10l-7.383 7.418a2.091 2.091 0 0 0 0 2.967a2.11 2.11 0 0 0 2.976 0l7.407 -7.385",
            "M18.121 15.293l2.586 -2.586a1 1 0 0 0 0 -1.414l-7.586 -7.586a1 1 0 0 0 -1.414 0l-2.586 2.586a1 1 0 0 0 0 1.414l7.586 7.586a1 1 0 0 0 1.414 0z",
        )
    }

    val Run: ImageVector by lazy {
        tablerOutline(
            "NoteIconRun",
            "M13 4m-1 0a1 1 0 1 0 2 0a1 1 0 1 0 -2 0",
            "M4 17l5 1l.75 -1.5",
            "M15 21l0 -4l-4 -3l1 -6",
            "M7 12l0 -3l5 -1l3 3l3 1",
        )
    }

    val Utensils: ImageVector by lazy {
        tablerOutline(
            "NoteIconUtensils",
            "M7 4v17",
            "M4 4v5a3 3 0 0 0 6 0v-5",
            "M17 4v17",
            "M17 4a3 3 0 0 1 3 3v4a2 2 0 0 1 -2 2h-1",
        )
    }

    val Laundry: ImageVector by lazy {
        tablerOutline(
            "NoteIconLaundry",
            "M5 3m0 2a2 2 0 0 1 2 -2h10a2 2 0 0 1 2 2v14a2 2 0 0 1 -2 2h-10a2 2 0 0 1 -2 -2z",
            "M12 14m-4 0a4 4 0 1 0 8 0a4 4 0 1 0 -8 0",
            "M8 6h.01",
            "M11 6h.01",
        )
    }

    val Broom: ImageVector by lazy {
        tablerOutline(
            "NoteIconBroom",
            "M19 4l-7.5 7.5",
            "M12 11l-3.5 -1.5l-5.5 5.5l6 6l5.5 -5.5l-1.5 -3.5z",
            "M6 16l2 2",
        )
    }

    val Stethoscope: ImageVector by lazy {
        tablerOutline(
            "NoteIconStethoscope",
            "M6 4h-1a2 2 0 0 0 -2 2v3.5a5.5 5.5 0 0 0 11 0v-3.5a2 2 0 0 0 -2 -2h-1",
            "M8 15a6 6 0 1 0 12 0v-3",
            "M11 3v2",
            "M6 3v2",
            "M20 10m-2 0a2 2 0 1 0 4 0a2 2 0 1 0 -4 0",
        )
    }

    val Bed: ImageVector by lazy {
        tablerOutline(
            "NoteIconBed",
            "M3 7v11m0 -4h18m0 4v-8a2 2 0 0 0 -2 -2h-8v6",
            "M7 10m-1 0a1 1 0 1 0 2 0a1 1 0 1 0 -2 0",
        )
    }

    val Baby: ImageVector by lazy {
        tablerOutline(
            "NoteIconBaby",
            "M4 8h11.5a3.5 3.5 0 0 1 3.5 3.5v.5a5 5 0 0 1 -5 5h-5a5 5 0 0 1 -5 -5v-4z",
            "M8 17v2",
            "M16 17v2",
            "M8 19m-1 0a1 1 0 1 0 2 0a1 1 0 1 0 -2 0",
            "M16 19m-1 0a1 1 0 1 0 2 0a1 1 0 1 0 -2 0",
            "M11 8v-4h5",
        )
    }

    val Wine: ImageVector by lazy {
        tablerOutline(
            "NoteIconWine",
            "M8 21h8",
            "M12 15v6",
            "M17 3l1 7c0 3.012 -2.686 5 -6 5s-6 -1.988 -6 -5l1 -7h10z",
        )
    }

    val Map: ImageVector by lazy {
        tablerOutline(
            "NoteIconMap",
            "M3 7l6 -3l6 3l6 -3v13l-6 3l-6 -3l-6 3v-13",
            "M9 4v13",
            "M15 7v13",
        )
    }

    val Train: ImageVector by lazy {
        tablerOutline(
            "NoteIconTrain",
            "M21 13c0 -3.87 -3.37 -7 -10 -7h-8",
            "M3 15h16a2 2 0 0 0 2 -2",
            "M3 6v5h17.5",
            "M3 10l0 4",
            "M8 11l0 -5",
            "M13 11l0 -4.5",
            "M3 19l18 0",
        )
    }

    val Bike: ImageVector by lazy {
        tablerOutline(
            "NoteIconBike",
            "M5 18m-3 0a3 3 0 1 0 6 0a3 3 0 1 0 -6 0",
            "M19 18m-3 0a3 3 0 1 0 6 0a3 3 0 1 0 -6 0",
            "M12 19l0 -4l-3 -3l5 -4l2 3l3 0",
            "M17 5m-1 0a1 1 0 1 0 2 0a1 1 0 1 0 -2 0",
        )
    }

    val Luggage: ImageVector by lazy {
        tablerOutline(
            "NoteIconLuggage",
            "M6 6m0 2a2 2 0 0 1 2 -2h8a2 2 0 0 1 2 2v10a2 2 0 0 1 -2 2h-8a2 2 0 0 1 -2 -2z",
            "M9 6v-1a2 2 0 0 1 2 -2h2a2 2 0 0 1 2 2v1",
            "M6 10h12",
            "M6 16h12",
            "M9 20v1",
            "M15 20v1",
        )
    }

    val Tent: ImageVector by lazy {
        tablerOutline(
            "NoteIconTent",
            "M11 14l4 6h6l-9 -16l-9 16h6l4 -6",
        )
    }

    val Mountain: ImageVector by lazy {
        tablerOutline(
            "NoteIconMountain",
            "M3 20h18l-6.921 -14.612a2.3 2.3 0 0 0 -4.158 0l-6.921 14.612z",
            "M7.5 11l2 2.5l2.5 -2.5l2 3l2.5 -2",
        )
    }

    val Tree: ImageVector by lazy {
        tablerOutline(
            "NoteIconTree",
            "M12 13l-2 -2",
            "M12 12l2 -2",
            "M12 21v-13",
            "M9.824 15.995a3 3 0 0 1 -2.743 -3.69a2.998 2.998 0 0 1 .304 -4.833a3 3 0 0 1 4.615 -3.707a3 3 0 0 1 4.614 3.707a2.997 2.997 0 0 1 .305 4.833a3 3 0 0 1 -2.919 3.695h.001h-4z",
        )
    }

    val Plant: ImageVector by lazy {
        tablerOutline(
            "NoteIconPlant",
            "M7 15h10v4a2 2 0 0 1 -2 2h-6a2 2 0 0 1 -2 -2v-4z",
            "M12 9a6 6 0 0 0 -6 -6h-3v2a6 6 0 0 0 6 6h3",
            "M12 11a6 6 0 0 1 6 -6h3v1a6 6 0 0 1 -6 6h-3",
            "M12 15l0 -6",
        )
    }

    val Umbrella: ImageVector by lazy {
        tablerOutline(
            "NoteIconUmbrella",
            "M4 12a8 8 0 0 1 16 0z",
            "M12 12v6a2 2 0 0 0 4 0",
        )
    }

    val Library: ImageVector by lazy {
        tablerOutline(
            "NoteIconLibrary",
            "M5 4m0 1a1 1 0 0 1 1 -1h2a1 1 0 0 1 1 1v14a1 1 0 0 1 -1 1h-2a1 1 0 0 1 -1 -1z",
            "M9 4m0 1a1 1 0 0 1 1 -1h2a1 1 0 0 1 1 1v14a1 1 0 0 1 -1 1h-2a1 1 0 0 1 -1 -1z",
            "M5 8h4",
            "M9 16h4",
            "M13.803 4.56l2.184 -.53c.562 -.135 1.133 .19 1.282 .732l3.695 13.418a1.02 1.02 0 0 1 -.634 1.219l-.133 .041l-2.184 .53c-.562 .135 -1.133 -.19 -1.282 -.732l-3.695 -13.418a1.02 1.02 0 0 1 .634 -1.219l.133 -.041z",
            "M14 9l4 -1",
            "M16 16l3.923 -.98",
        )
    }

    val Flask: ImageVector by lazy {
        tablerOutline(
            "NoteIconFlask",
            "M9 3l6 0",
            "M10 9l4 0",
            "M10 3v6l-4 11a.7 .7 0 0 0 .5 1h11a.7 .7 0 0 0 .5 -1l-4 -11v-6",
        )
    }

    val Atom: ImageVector by lazy {
        tablerOutline(
            "NoteIconAtom",
            "M12 12v.01",
            "M19.071 4.929c-1.562 -1.562 -6 .337 -9.9 4.243c-3.905 3.905 -5.804 8.337 -4.242 9.9c1.562 1.561 6 -.338 9.9 -4.244c3.905 -3.905 5.804 -8.337 4.242 -9.9",
            "M4.929 4.929c-1.562 1.562 .337 6 4.243 9.9c3.905 3.905 8.337 5.804 9.9 4.242c1.561 -1.562 -.338 -6 -4.244 -9.9c-3.905 -3.905 -8.337 -5.804 -9.9 -4.242",
        )
    }

    val Calculator: ImageVector by lazy {
        tablerOutline(
            "NoteIconCalculator",
            "M4 3m0 2a2 2 0 0 1 2 -2h12a2 2 0 0 1 2 2v14a2 2 0 0 1 -2 2h-12a2 2 0 0 1 -2 -2z",
            "M8 7m0 1a1 1 0 0 1 1 -1h6a1 1 0 0 1 1 1v1a1 1 0 0 1 -1 1h-6a1 1 0 0 1 -1 -1z",
            "M8 14l0 .01",
            "M12 14l0 .01",
            "M16 14l0 .01",
            "M8 17l0 .01",
            "M12 17l0 .01",
            "M16 17l0 .01",
        )
    }

    val Language: ImageVector by lazy {
        tablerOutline(
            "NoteIconLanguage",
            "M4 5h7",
            "M9 3v2c0 4.418 -2.239 8 -5 8",
            "M5 9c0 2.144 2.952 3.908 6.7 4",
            "M12 20l4 -9l4 9",
            "M19.1 18h-6.2",
        )
    }

    val Palette: ImageVector by lazy {
        tablerOutline(
            "NoteIconPalette",
            "M12 21a9 9 0 0 1 0 -18c4.97 0 9 3.582 9 8c0 1.06 -.474 2.078 -1.318 2.828c-.844 .75 -1.989 1.172 -3.182 1.172h-2.5a2 2 0 0 0 -1 3.75a1.3 1.3 0 0 1 -1 2.25",
            "M7.5 10.5a1 1 0 1 0 2 0a1 1 0 1 0 -2 0",
            "M11.5 7.5a1 1 0 1 0 2 0a1 1 0 1 0 -2 0",
            "M15.5 10.5a1 1 0 1 0 2 0a1 1 0 1 0 -2 0",
        )
    }

    val Feather: ImageVector by lazy {
        tablerOutline(
            "NoteIconFeather",
            "M4 20l10 -10m0 -5v5h5m-9 -1v5h5m-9 -1v5h5m-5 -5l4 -4l4 -4",
            "M19 10c.638 -.636 1 -1.515 1 -2.486a3.515 3.515 0 0 0 -3.517 -3.514c-.97 0 -1.847 .367 -2.483 1m-3 13l4 -4l4 -4",
        )
    }

    val Headphones: ImageVector by lazy {
        tablerOutline(
            "NoteIconHeadphones",
            "M4 13m0 2a2 2 0 0 1 2 -2h1a2 2 0 0 1 2 2v3a2 2 0 0 1 -2 2h-1a2 2 0 0 1 -2 -2z",
            "M15 13m0 2a2 2 0 0 1 2 -2h1a2 2 0 0 1 2 2v3a2 2 0 0 1 -2 2h-1a2 2 0 0 1 -2 -2z",
            "M4 15v-3a8 8 0 0 1 16 0v3",
        )
    }

    val Microphone: ImageVector by lazy {
        tablerOutline(
            "NoteIconMicrophone",
            "M9 2m0 3a3 3 0 0 1 3 -3h0a3 3 0 0 1 3 3v5a3 3 0 0 1 -3 3h0a3 3 0 0 1 -3 -3z",
            "M5 10a7 7 0 0 0 14 0",
            "M8 21l8 0",
            "M12 17l0 4",
        )
    }

    val Link: ImageVector by lazy {
        tablerOutline(
            "NoteIconLink",
            "M9 15l6 -6",
            "M11 6l.463 -.536a5 5 0 0 1 7.071 7.072l-.534 .464",
            "M13 18l-.397 .534a5.068 5.068 0 0 1 -7.127 0a4.972 4.972 0 0 1 0 -7.071l.524 -.463",
        )
    }

    val Paperclip: ImageVector by lazy {
        tablerOutline(
            "NoteIconPaperclip",
            "M15 7l-6.5 6.5a1.5 1.5 0 0 0 3 3l6.5 -6.5a3 3 0 0 0 -6 -6l-6.5 6.5a4.5 4.5 0 0 0 9 9l6.5 -6.5",
        )
    }

    val Box: ImageVector by lazy {
        tablerOutline(
            "NoteIconBox",
            "M12 3l8 4.5l0 9l-8 4.5l-8 -4.5l0 -9l8 -4.5",
            "M12 12l8 -4.5",
            "M12 12l0 9",
            "M12 12l-8 -4.5",
        )
    }

    val Puzzle: ImageVector by lazy {
        tablerOutline(
            "NoteIconPuzzle",
            "M4 7h3a1 1 0 0 0 1 -1v-1a2 2 0 0 1 4 0v1a1 1 0 0 0 1 1h3a1 1 0 0 1 1 1v3a1 1 0 0 0 1 1h1a2 2 0 0 1 0 4h-1a1 1 0 0 0 -1 1v3a1 1 0 0 1 -1 1h-3a1 1 0 0 1 -1 -1v-1a2 2 0 0 0 -4 0v1a1 1 0 0 1 -1 1h-3a1 1 0 0 1 -1 -1v-3a1 1 0 0 1 1 -1h1a2 2 0 0 0 0 -4h-1a1 1 0 0 1 -1 -1v-3a1 1 0 0 1 1 -1",
        )
    }

    val Magnet: ImageVector by lazy {
        tablerOutline(
            "NoteIconMagnet",
            "M4 13v-8a2 2 0 0 1 2 -2h1a2 2 0 0 1 2 2v8a2 2 0 0 0 6 0v-8a2 2 0 0 1 2 -2h1a2 2 0 0 1 2 2v8a8 8 0 0 1 -16 0",
            "M4 8l5 0",
            "M15 8l4 0",
        )
    }

    val Eye: ImageVector by lazy {
        tablerOutline(
            "NoteIconEye",
            "M10 12a2 2 0 1 0 4 0a2 2 0 0 0 -4 0",
            "M21 12c-2.4 4 -5.4 6 -9 6c-3.6 0 -6.6 -2 -9 -6c2.4 -4 5.4 -6 9 -6c3.6 0 6.6 2 9 6",
        )
    }

    val AlertTriangle: ImageVector by lazy {
        tablerOutline(
            "NoteIconAlertTriangle",
            "M12 9v4",
            "M10.363 3.591l-8.106 13.534a1.914 1.914 0 0 0 1.636 2.871h16.214a1.914 1.914 0 0 0 1.636 -2.87l-8.106 -13.536a1.914 1.914 0 0 0 -3.274 0z",
            "M12 16h.01",
        )
    }

    val HelpCircle: ImageVector by lazy {
        tablerOutline(
            "NoteIconHelpCircle",
            "M3 12a9 9 0 1 0 18 0a9 9 0 0 0 -18 0",
            "M12 16v.01",
            "M12 13a2 2 0 0 0 .914 -3.782a1.98 1.98 0 0 0 -2.414 .483",
        )
    }

    val InfoCircle: ImageVector by lazy {
        tablerOutline(
            "NoteIconInfoCircle",
            "M3 12a9 9 0 1 0 18 0a9 9 0 0 0 -18 0",
            "M12 9h.01",
            "M11 12h1v4h1",
        )
    }

    val CheckCircle: ImageVector by lazy {
        tablerOutline(
            "NoteIconCheckCircle",
            "M12 12m-9 0a9 9 0 1 0 18 0a9 9 0 1 0 -18 0",
            "M9 12l2 2l4 -4",
        )
    }

    val Quote: ImageVector by lazy {
        tablerOutline(
            "NoteIconQuote",
            "M10 11h-4a1 1 0 0 1 -1 -1v-3a1 1 0 0 1 1 -1h3a1 1 0 0 1 1 1v6c0 2.667 -1.333 4.333 -4 5",
            "M19 11h-4a1 1 0 0 1 -1 -1v-3a1 1 0 0 1 1 -1h3a1 1 0 0 1 1 1v6c0 2.667 -1.333 4.333 -4 5",
        )
    }

    val Repeat: ImageVector by lazy {
        tablerOutline(
            "NoteIconRepeat",
            "M4 12v-3a3 3 0 0 1 3 -3h13m-3 -3l3 3l-3 3",
            "M20 12v3a3 3 0 0 1 -3 3h-13m3 3l-3 -3l3 -3",
        )
    }

    val Scissors: ImageVector by lazy {
        tablerOutline(
            "NoteIconScissors",
            "M6 7m-3 0a3 3 0 1 0 6 0a3 3 0 1 0 -6 0",
            "M6 17m-3 0a3 3 0 1 0 6 0a3 3 0 1 0 -6 0",
            "M8.6 8.6l10.4 10.4",
            "M8.6 15.4l10.4 -10.4",
        )
    }

    val Ruler: ImageVector by lazy {
        tablerOutline(
            "NoteIconRuler",
            "M17 3l4 4l-14 14l-4 -4z",
            "M16 7l-1.5 -1.5",
            "M13 10l-1.5 -1.5",
            "M10 13l-1.5 -1.5",
            "M7 16l-1.5 -1.5",
        )
    }

    val Anchor: ImageVector by lazy {
        tablerOutline(
            "NoteIconAnchor",
            "M12 9v12m-8 -8a8 8 0 0 0 16 0m1 0h-2m-14 0h-2",
            "M12 6m-3 0a3 3 0 1 0 6 0a3 3 0 1 0 -6 0",
        )
    }

    val Infinity: ImageVector by lazy {
        tablerOutline(
            "NoteIconInfinity",
            "M9.828 9.172a4 4 0 1 0 0 5.656a10 10 0 0 0 2.172 -2.828a10 10 0 0 1 2.172 -2.828a4 4 0 1 1 0 5.656a10 10 0 0 1 -2.172 -2.828a10 10 0 0 0 -2.172 -2.828",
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
    NoteIcon.Clock -> NoteIcons.Clock
    NoteIcon.Bell -> NoteIcons.Bell
    NoteIcon.Mail -> NoteIcons.Mail
    NoteIcon.Message -> NoteIcons.Message
    NoteIcon.Phone -> NoteIcons.Phone
    NoteIcon.Plane -> NoteIcons.Plane
    NoteIcon.Car -> NoteIcons.Car
    NoteIcon.Coffee -> NoteIcons.Coffee
    NoteIcon.Gift -> NoteIcons.Gift
    NoteIcon.Trophy -> NoteIcons.Trophy
    NoteIcon.Fitness -> NoteIcons.Fitness
    NoteIcon.Health -> NoteIcons.Health
    NoteIcon.Brush -> NoteIcons.Brush
    NoteIcon.Sun -> NoteIcons.Sun
    NoteIcon.Moon -> NoteIcons.Moon
    NoteIcon.Bolt -> NoteIcons.Bolt
    NoteIcon.ChartBar -> NoteIcons.ChartBar
    NoteIcon.Database -> NoteIcons.Database
    NoteIcon.Terminal -> NoteIcons.Terminal
    NoteIcon.Bug -> NoteIcons.Bug
    NoteIcon.Compass -> NoteIcons.Compass
    NoteIcon.Gaming -> NoteIcons.Gaming
    NoteIcon.Archive -> NoteIcons.Archive
    NoteIcon.Pin -> NoteIcons.Pin
    NoteIcon.Bookmark -> NoteIcons.Bookmark
    NoteIcon.Sparkles -> NoteIcons.Sparkles
    NoteIcon.Crown -> NoteIcons.Crown
    NoteIcon.Diamond -> NoteIcons.Diamond
    NoteIcon.Award -> NoteIcons.Award
    NoteIcon.Hourglass -> NoteIcons.Hourglass
    NoteIcon.Target -> NoteIcons.Target
    NoteIcon.TrendingUp -> NoteIcons.TrendingUp
    NoteIcon.Presentation -> NoteIcons.Presentation
    NoteIcon.Clipboard -> NoteIcons.Clipboard
    NoteIcon.Inbox -> NoteIcons.Inbox
    NoteIcon.Folder -> NoteIcons.Folder
    NoteIcon.Notebook -> NoteIcons.Notebook
    NoteIcon.Pencil -> NoteIcons.Pencil
    NoteIcon.Scale -> NoteIcons.Scale
    NoteIcon.Server -> NoteIcons.Server
    NoteIcon.Cloud -> NoteIcons.Cloud
    NoteIcon.Cpu -> NoteIcons.Cpu
    NoteIcon.Laptop -> NoteIcons.Laptop
    NoteIcon.Smartphone -> NoteIcons.Smartphone
    NoteIcon.Wifi -> NoteIcons.Wifi
    NoteIcon.Globe -> NoteIcons.Globe
    NoteIcon.GitBranch -> NoteIcons.GitBranch
    NoteIcon.Robot -> NoteIcons.Robot
    NoteIcon.Shield -> NoteIcons.Shield
    NoteIcon.Key -> NoteIcons.Key
    NoteIcon.Lock -> NoteIcons.Lock
    NoteIcon.User -> NoteIcons.User
    NoteIcon.IdCard -> NoteIcons.IdCard
    NoteIcon.Building -> NoteIcons.Building
    NoteIcon.VideoCall -> NoteIcons.VideoCall
    NoteIcon.Megaphone -> NoteIcons.Megaphone
    NoteIcon.Send -> NoteIcons.Send
    NoteIcon.Share -> NoteIcons.Share
    NoteIcon.At -> NoteIcons.At
    NoteIcon.MoodSmile -> NoteIcons.MoodSmile
    NoteIcon.ThumbUp -> NoteIcons.ThumbUp
    NoteIcon.Newspaper -> NoteIcons.Newspaper
    NoteIcon.CreditCard -> NoteIcons.CreditCard
    NoteIcon.Receipt -> NoteIcons.Receipt
    NoteIcon.ShoppingBag -> NoteIcons.ShoppingBag
    NoteIcon.Cake -> NoteIcons.Cake
    NoteIcon.Pill -> NoteIcons.Pill
    NoteIcon.Paw -> NoteIcons.Paw
    NoteIcon.Hammer -> NoteIcons.Hammer
    NoteIcon.Run -> NoteIcons.Run
    NoteIcon.Utensils -> NoteIcons.Utensils
    NoteIcon.Laundry -> NoteIcons.Laundry
    NoteIcon.Broom -> NoteIcons.Broom
    NoteIcon.Stethoscope -> NoteIcons.Stethoscope
    NoteIcon.Bed -> NoteIcons.Bed
    NoteIcon.Baby -> NoteIcons.Baby
    NoteIcon.Wine -> NoteIcons.Wine
    NoteIcon.Map -> NoteIcons.Map
    NoteIcon.Train -> NoteIcons.Train
    NoteIcon.Bike -> NoteIcons.Bike
    NoteIcon.Luggage -> NoteIcons.Luggage
    NoteIcon.Tent -> NoteIcons.Tent
    NoteIcon.Mountain -> NoteIcons.Mountain
    NoteIcon.Tree -> NoteIcons.Tree
    NoteIcon.Plant -> NoteIcons.Plant
    NoteIcon.Umbrella -> NoteIcons.Umbrella
    NoteIcon.Library -> NoteIcons.Library
    NoteIcon.Flask -> NoteIcons.Flask
    NoteIcon.Atom -> NoteIcons.Atom
    NoteIcon.Calculator -> NoteIcons.Calculator
    NoteIcon.Language -> NoteIcons.Language
    NoteIcon.Palette -> NoteIcons.Palette
    NoteIcon.Whiteboard -> WhiteboardIcons.Whiteboard
    NoteIcon.Feather -> NoteIcons.Feather
    NoteIcon.Headphones -> NoteIcons.Headphones
    NoteIcon.Microphone -> NoteIcons.Microphone
    NoteIcon.Link -> NoteIcons.Link
    NoteIcon.Paperclip -> NoteIcons.Paperclip
    NoteIcon.Box -> NoteIcons.Box
    NoteIcon.Puzzle -> NoteIcons.Puzzle
    NoteIcon.Magnet -> NoteIcons.Magnet
    NoteIcon.Eye -> NoteIcons.Eye
    NoteIcon.AlertTriangle -> NoteIcons.AlertTriangle
    NoteIcon.HelpCircle -> NoteIcons.HelpCircle
    NoteIcon.InfoCircle -> NoteIcons.InfoCircle
    NoteIcon.CheckCircle -> NoteIcons.CheckCircle
    NoteIcon.Quote -> NoteIcons.Quote
    NoteIcon.Repeat -> NoteIcons.Repeat
    NoteIcon.Scissors -> NoteIcons.Scissors
    NoteIcon.Ruler -> NoteIcons.Ruler
    NoteIcon.Anchor -> NoteIcons.Anchor
    NoteIcon.Infinity -> NoteIcons.Infinity
}

fun noteIconVector(rawIcon: String?): ImageVector = noteIconVector(noteIconOf(rawIcon))

fun noteIconCategoryLabelResource(category: NoteIconCategory): StringResource = when (category) {
    NoteIconCategory.General -> Res.string.note_icon_category_general
    NoteIconCategory.Work -> Res.string.note_icon_category_work
    NoteIconCategory.Tech -> Res.string.note_icon_category_tech
    NoteIconCategory.People -> Res.string.note_icon_category_people
    NoteIconCategory.Life -> Res.string.note_icon_category_life
    NoteIconCategory.Travel -> Res.string.note_icon_category_travel
    NoteIconCategory.Creative -> Res.string.note_icon_category_creative
    NoteIconCategory.Symbols -> Res.string.note_icon_category_symbols
}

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
    NoteIcon.Clock -> Res.string.note_icon_clock
    NoteIcon.Bell -> Res.string.note_icon_bell
    NoteIcon.Mail -> Res.string.note_icon_mail
    NoteIcon.Message -> Res.string.note_icon_message
    NoteIcon.Phone -> Res.string.note_icon_phone
    NoteIcon.Plane -> Res.string.note_icon_plane
    NoteIcon.Car -> Res.string.note_icon_car
    NoteIcon.Coffee -> Res.string.note_icon_coffee
    NoteIcon.Gift -> Res.string.note_icon_gift
    NoteIcon.Trophy -> Res.string.note_icon_trophy
    NoteIcon.Fitness -> Res.string.note_icon_fitness
    NoteIcon.Health -> Res.string.note_icon_health
    NoteIcon.Brush -> Res.string.note_icon_design
    NoteIcon.Sun -> Res.string.note_icon_sun
    NoteIcon.Moon -> Res.string.note_icon_moon
    NoteIcon.Bolt -> Res.string.note_icon_bolt
    NoteIcon.ChartBar -> Res.string.note_icon_chart
    NoteIcon.Database -> Res.string.note_icon_database
    NoteIcon.Terminal -> Res.string.note_icon_terminal
    NoteIcon.Bug -> Res.string.note_icon_bug
    NoteIcon.Compass -> Res.string.note_icon_compass
    NoteIcon.Gaming -> Res.string.note_icon_gaming
    NoteIcon.Archive -> Res.string.note_icon_archive
    NoteIcon.Pin -> Res.string.note_icon_pin
    NoteIcon.Bookmark -> Res.string.note_icon_bookmark
    NoteIcon.Sparkles -> Res.string.note_icon_sparkles
    NoteIcon.Crown -> Res.string.note_icon_crown
    NoteIcon.Diamond -> Res.string.note_icon_diamond
    NoteIcon.Award -> Res.string.note_icon_award
    NoteIcon.Hourglass -> Res.string.note_icon_hourglass
    NoteIcon.Target -> Res.string.note_icon_target
    NoteIcon.TrendingUp -> Res.string.note_icon_trending_up
    NoteIcon.Presentation -> Res.string.note_icon_presentation
    NoteIcon.Clipboard -> Res.string.note_icon_clipboard
    NoteIcon.Inbox -> Res.string.note_icon_inbox
    NoteIcon.Folder -> Res.string.note_icon_folder
    NoteIcon.Notebook -> Res.string.note_icon_notebook
    NoteIcon.Pencil -> Res.string.note_icon_pencil
    NoteIcon.Scale -> Res.string.note_icon_scale
    NoteIcon.Server -> Res.string.note_icon_server
    NoteIcon.Cloud -> Res.string.note_icon_cloud
    NoteIcon.Cpu -> Res.string.note_icon_cpu
    NoteIcon.Laptop -> Res.string.note_icon_laptop
    NoteIcon.Smartphone -> Res.string.note_icon_smartphone
    NoteIcon.Wifi -> Res.string.note_icon_wifi
    NoteIcon.Globe -> Res.string.note_icon_globe
    NoteIcon.GitBranch -> Res.string.note_icon_git_branch
    NoteIcon.Robot -> Res.string.note_icon_robot
    NoteIcon.Shield -> Res.string.note_icon_shield
    NoteIcon.Key -> Res.string.note_icon_key
    NoteIcon.Lock -> Res.string.note_icon_lock
    NoteIcon.User -> Res.string.note_icon_user
    NoteIcon.IdCard -> Res.string.note_icon_id_card
    NoteIcon.Building -> Res.string.note_icon_building
    NoteIcon.VideoCall -> Res.string.note_icon_video_call
    NoteIcon.Megaphone -> Res.string.note_icon_megaphone
    NoteIcon.Send -> Res.string.note_icon_send
    NoteIcon.Share -> Res.string.note_icon_share
    NoteIcon.At -> Res.string.note_icon_at
    NoteIcon.MoodSmile -> Res.string.note_icon_mood_smile
    NoteIcon.ThumbUp -> Res.string.note_icon_thumb_up
    NoteIcon.Newspaper -> Res.string.note_icon_newspaper
    NoteIcon.CreditCard -> Res.string.note_icon_credit_card
    NoteIcon.Receipt -> Res.string.note_icon_receipt
    NoteIcon.ShoppingBag -> Res.string.note_icon_shopping_bag
    NoteIcon.Cake -> Res.string.note_icon_cake
    NoteIcon.Pill -> Res.string.note_icon_pill
    NoteIcon.Paw -> Res.string.note_icon_paw
    NoteIcon.Hammer -> Res.string.note_icon_hammer
    NoteIcon.Run -> Res.string.note_icon_run
    NoteIcon.Utensils -> Res.string.note_icon_utensils
    NoteIcon.Laundry -> Res.string.note_icon_laundry
    NoteIcon.Broom -> Res.string.note_icon_broom
    NoteIcon.Stethoscope -> Res.string.note_icon_stethoscope
    NoteIcon.Bed -> Res.string.note_icon_bed
    NoteIcon.Baby -> Res.string.note_icon_baby
    NoteIcon.Wine -> Res.string.note_icon_wine
    NoteIcon.Map -> Res.string.note_icon_map
    NoteIcon.Train -> Res.string.note_icon_train
    NoteIcon.Bike -> Res.string.note_icon_bike
    NoteIcon.Luggage -> Res.string.note_icon_luggage
    NoteIcon.Tent -> Res.string.note_icon_tent
    NoteIcon.Mountain -> Res.string.note_icon_mountain
    NoteIcon.Tree -> Res.string.note_icon_tree
    NoteIcon.Plant -> Res.string.note_icon_plant
    NoteIcon.Umbrella -> Res.string.note_icon_umbrella
    NoteIcon.Library -> Res.string.note_icon_library
    NoteIcon.Flask -> Res.string.note_icon_flask
    NoteIcon.Atom -> Res.string.note_icon_atom
    NoteIcon.Calculator -> Res.string.note_icon_calculator
    NoteIcon.Language -> Res.string.note_icon_language
    NoteIcon.Palette -> Res.string.note_icon_palette
    NoteIcon.Whiteboard -> Res.string.whiteboard_label
    NoteIcon.Feather -> Res.string.note_icon_feather
    NoteIcon.Headphones -> Res.string.note_icon_headphones
    NoteIcon.Microphone -> Res.string.note_icon_microphone
    NoteIcon.Link -> Res.string.note_icon_link
    NoteIcon.Paperclip -> Res.string.note_icon_paperclip
    NoteIcon.Box -> Res.string.note_icon_box
    NoteIcon.Puzzle -> Res.string.note_icon_puzzle
    NoteIcon.Magnet -> Res.string.note_icon_magnet
    NoteIcon.Eye -> Res.string.note_icon_eye
    NoteIcon.AlertTriangle -> Res.string.note_icon_alert
    NoteIcon.HelpCircle -> Res.string.note_icon_question
    NoteIcon.InfoCircle -> Res.string.note_icon_info
    NoteIcon.CheckCircle -> Res.string.note_icon_done
    NoteIcon.Quote -> Res.string.note_icon_quote
    NoteIcon.Repeat -> Res.string.note_icon_repeat
    NoteIcon.Scissors -> Res.string.note_icon_scissors
    NoteIcon.Ruler -> Res.string.note_icon_ruler
    NoteIcon.Anchor -> Res.string.note_icon_anchor
    NoteIcon.Infinity -> Res.string.note_icon_infinity
}
