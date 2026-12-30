import UIKit
import SwiftUI
import ComposeApp

private final class StatusBarControllingViewController: UIViewController {
    private let embedded = MainViewControllerKt.MainViewController()
    private var isStatusBarHiddenFlag = false

    override func viewDidLoad() {
        super.viewDidLoad()
        addChild(embedded)
        embedded.view.translatesAutoresizingMaskIntoConstraints = false
        view.addSubview(embedded.view)
        NSLayoutConstraint.activate([
            embedded.view.topAnchor.constraint(equalTo: view.topAnchor),
            embedded.view.bottomAnchor.constraint(equalTo: view.bottomAnchor),
            embedded.view.leadingAnchor.constraint(equalTo: view.leadingAnchor),
            embedded.view.trailingAnchor.constraint(equalTo: view.trailingAnchor),
        ])
        embedded.didMove(toParent: self)
    }

    override var childForStatusBarHidden: UIViewController? { nil }
    override var prefersStatusBarHidden: Bool { isStatusBarHiddenFlag }
    override var preferredStatusBarUpdateAnimation: UIStatusBarAnimation { .fade }
    override var prefersHomeIndicatorAutoHidden: Bool { isStatusBarHiddenFlag }

    func setStatusBarHidden(_ hidden: Bool) {
        guard isStatusBarHiddenFlag != hidden else { return }
        isStatusBarHiddenFlag = hidden
        UIView.animate(withDuration: 0.2) {
            self.setNeedsStatusBarAppearanceUpdate()
        }
        setNeedsUpdateOfHomeIndicatorAutoHidden()
    }
}

struct ComposeView: UIViewControllerRepresentable {
    let statusBarHidden: Bool

    func makeUIViewController(context: Context) -> StatusBarControllingViewController {
        let controller = StatusBarControllingViewController()
        controller.setStatusBarHidden(statusBarHidden)
        return controller
    }

    func updateUIViewController(_ uiViewController: StatusBarControllingViewController, context: Context) {
        uiViewController.setStatusBarHidden(statusBarHidden)
    }
}

struct ContentView: View {
    @State private var statusBarHidden = false

    var body: some View {
        baseView
            .onReceive(NotificationCenter.default.publisher(for: Notification.Name("NoteelusSystemBarsHiddenChanged"))) { note in
                let hidden = (note.userInfo?["hidden"] as? Bool) ?? false
                withAnimation(.easeInOut(duration: 0.2)) {
                    statusBarHidden = hidden
                }
            }
    }

    @ViewBuilder
    private var baseView: some View {
        if #available(iOS 16.0, *) {
            ComposeView(statusBarHidden: statusBarHidden)
                // Compose gets the whole window, as on Android: it draws behind the bars and
                // the keyboard, and pads its own content with the insets
                .ignoresSafeArea()
                .statusBarHidden(statusBarHidden)
                .persistentSystemOverlays(statusBarHidden ? .hidden : .automatic)
        } else {
            ComposeView(statusBarHidden: statusBarHidden)
                .ignoresSafeArea()
                .statusBarHidden(statusBarHidden)
        }
    }
}
