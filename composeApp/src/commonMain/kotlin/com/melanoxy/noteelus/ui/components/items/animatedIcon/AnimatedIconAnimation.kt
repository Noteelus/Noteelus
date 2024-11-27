package com.melanoxy.noteelus.ui.components.items.animatedIcon

private const val animationFileRootFolder = "files/jsonAnimations/"

enum class AnimatedIconAnimation(val path: String) {
    MENU(path = "${animationFileRootFolder}menu_v2.json"),
    SETTINGS(path = "${animationFileRootFolder}settings.json"),
    ALERT(path = "${animationFileRootFolder}alert_circle.json"),
    MAXIMIZE_MINIMIZE(path = "${animationFileRootFolder}maximize_minimize_v2.json")
}