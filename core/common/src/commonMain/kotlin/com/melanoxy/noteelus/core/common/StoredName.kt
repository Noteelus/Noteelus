package com.melanoxy.noteelus.core.common

// The names the app gives the files it keeps (storageFileName): a random uuid and a plain
// extension. Nothing else of the data folder, as its crash log or its key files, is ever sent or
// written by a note that names it
val STORED_NAME = Regex("[0-9a-fA-F]{8}(-[0-9a-fA-F]{4}){3}-[0-9a-fA-F]{12}(\\.[A-Za-z0-9]{1,16})?")
