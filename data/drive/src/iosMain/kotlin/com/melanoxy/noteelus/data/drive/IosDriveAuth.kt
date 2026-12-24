package com.melanoxy.noteelus.data.drive

import com.melanoxy.noteelus.core.drive.DriveAuth
import com.melanoxy.noteelus.core.platform.KeychainNoteeKeyStore
import com.melanoxy.noteelus.core.platform.NoteeKeyStore
import io.ktor.client.HttpClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import platform.AuthenticationServices.ASPresentationAnchor
import platform.AuthenticationServices.ASWebAuthenticationPresentationContextProvidingProtocol
import platform.AuthenticationServices.ASWebAuthenticationSession
import platform.Foundation.NSURL
import platform.UIKit.UIApplication
import platform.UIKit.UISceneActivationStateForegroundActive
import platform.UIKit.UIWindow
import platform.UIKit.UIWindowScene
import platform.darwin.NSObject
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue
import kotlin.coroutines.resume

// The iOS client of the Noteelus Google project (docs/design/google-oauth-ids.md). Google gives such
// a client no secret, and answers only on the scheme its id makes when reversed
private const val GOOGLE_IOS_CLIENT = "242726323767-pnjjs7ei5td1j39hq6bpc2ovbjjme35q"
private const val GOOGLE_IOS_CLIENT_ID = "$GOOGLE_IOS_CLIENT.apps.googleusercontent.com"
private const val GOOGLE_IOS_SCHEME = "com.googleusercontent.apps.$GOOGLE_IOS_CLIENT"

// The Keychain service of the Drive sign-in, named as on the desktop, apart from the api keys': the
// list of keys never shows its token, and no note can ask for it
private const val IOS_DRIVE_KEYCHAIN_SERVICE = "com.melanoxy.noteelus.drive"

// The Drive sign-in of the iPad and the iPhone: Google's page in the system's sign-in sheet, the
// refresh token in the Keychain
class IosDriveAuth(
    http: HttpClient,
    store: NoteeKeyStore = KeychainNoteeKeyStore(service = IOS_DRIVE_KEYCHAIN_SERVICE),
) : DriveAuth by PkceDriveAuth(
    clientId = GOOGLE_IOS_CLIENT_ID,
    redirectUri = "$GOOGLE_IOS_SCHEME:/oauth2redirect",
    http = http,
    store = store,
    browser = WebAuthenticationBrowser(GOOGLE_IOS_SCHEME),
)

// The system's sign-in sheet. It takes the redirect to callbackScheme itself, so that Info.plist
// declares no scheme and no other app can receive it
private class WebAuthenticationBrowser(private val callbackScheme: String) : SignInBrowser {

    // The sheet closes when its session is released, and the session holds its anchor weakly: both
    // are kept here while the sheet is shown
    private var session: ASWebAuthenticationSession? = null
    private var anchor: WindowAnchor? = null

    override suspend fun open(url: String): String? = withContext(Dispatchers.Main) {
        val page = NSURL.URLWithString(url) ?: return@withContext null
        val window = keyWindow() ?: return@withContext null
        try {
            suspendCancellableCoroutine { waiting ->
                // An error here is the owner closing the sheet, or a sheet that could not be shown
                val shown = ASWebAuthenticationSession(page, callbackURLScheme = callbackScheme) { redirect, _ ->
                    if (waiting.isActive) waiting.resume(redirect?.absoluteString)
                }
                anchor = WindowAnchor(window)
                shown.presentationContextProvider = anchor
                session = shown
                waiting.invokeOnCancellation { dispatch_async(dispatch_get_main_queue()) { shown.cancel() } }
                if (!shown.start() && waiting.isActive) waiting.resume(null)
            }
        } finally {
            session = null
            anchor = null
        }
    }

    private fun keyWindow(): UIWindow? {
        val scenes = UIApplication.sharedApplication.connectedScenes.filterIsInstance<UIWindowScene>()
        return scenes.firstOrNull { it.activationState == UISceneActivationStateForegroundActive }?.keyWindow
            ?: scenes.firstNotNullOfOrNull { it.keyWindow }
    }
}

private class WindowAnchor(private val window: UIWindow) : NSObject(), ASWebAuthenticationPresentationContextProvidingProtocol {
    override fun presentationAnchorForWebAuthenticationSession(session: ASWebAuthenticationSession): ASPresentationAnchor = window
}
