package com.melanoxy.noteelus.core.filekit.core

class FileKitNotInitializedException :
    IllegalStateException("FileKit not initialized on Android. Please call FileKit.init(activity) first.")
