package com.melanoxy.noteelus.ui.components.fileKit.core

class FileKitNotInitializedException :
    IllegalStateException("FileKit not initialized on Android. Please call FileKit.init(activity) first.")
