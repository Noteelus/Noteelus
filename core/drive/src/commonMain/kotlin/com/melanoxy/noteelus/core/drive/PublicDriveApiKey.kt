package com.melanoxy.noteelus.core.drive

/**
 * Optional referrer-restricted Google Drive API key used only on Web (`wasmJs`) so public
 * "anyone with the link" Shared-with-me downloads go through the CORS-enabled Drive v3 API
 * instead of `drive.google.com/uc` (which lacks CORS headers in browsers).
 */
internal expect fun platformPublicDriveApiKey(): String
