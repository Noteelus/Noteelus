import SwiftUI
import ComposeApp

@main
struct iOSApp: App {
    init() {
        MainViewControllerKt.registerIosNativeCryptoBridge(bridge: IosCryptoBridge())
        MainViewControllerKt.registerIosNativeComicArchiveBridge(bridge: IosComicArchiveBridge())
    }

    var body: some Scene {
        WindowGroup {
            ContentView()
                .onOpenURL { url in
                    MainViewControllerKt.handleIncomingFileUrl(url: url)
                }
        }
    }
}