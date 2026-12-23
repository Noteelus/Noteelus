package com.melanoxy.noteelus.ui.components.items.animatedIcon

import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.a11y_icon_alert
import com.melanoxy.noteelus.core.resources.a11y_icon_maximize_minimize
import com.melanoxy.noteelus.core.resources.a11y_icon_menu
import com.melanoxy.noteelus.core.resources.a11y_icon_settings
import org.jetbrains.compose.resources.StringResource

private const val animationFileRootFolder = "files/jsonAnimations/"

// label: what a screen reader says of the icon, in the language of the app
enum class AnimatedIconAnimation(val path: String, val label: StringResource) {
    MENU(path = "${animationFileRootFolder}menu_v2.json", label = Res.string.a11y_icon_menu),
    SETTINGS(path = "${animationFileRootFolder}settings.json", label = Res.string.a11y_icon_settings),
    ALERT(path = "${animationFileRootFolder}alert_circle.json", label = Res.string.a11y_icon_alert),
    MAXIMIZE_MINIMIZE(path = "${animationFileRootFolder}maximize_minimize_v2.json", label = Res.string.a11y_icon_maximize_minimize)
}
