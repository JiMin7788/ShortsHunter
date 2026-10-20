import Combine
import ShortsHunterCore
import SwiftUI
import UserNotifications

@main
struct ShortsHunterApp: App {
    @StateObject private var model = AppModel()

    init() {
        UNUserNotificationCenter.current().delegate = NotificationRouter.shared
    }

    var body: some Scene {
        WindowGroup {
            RootView().environmentObject(model)
        }
    }
}

/// Onboarding until setup is done, then Home with Stats / Settings / Walk on a navigation stack.
struct RootView: View {
    @EnvironmentObject private var model: AppModel
    @ObservedObject private var router = NotificationRouter.shared
    @Environment(\.scenePhase) private var scenePhase

    var body: some View {
        Group {
            if model.settings.onboardingDone {
                NavigationStack(path: $model.path) {
                    HomeView()
                        .navigationDestination(for: Route.self) { route in
                            switch route {
                            case .walk: WalkView()
                            case .stats: StatsView()
                            case .settings: SettingsView()
                            }
                        }
                }
            } else {
                OnboardingView()
            }
        }
        .shortsHunterTheme()
        .onAppear { model.onForeground() }
        .onChange(of: scenePhase) { _, phase in
            if phase == .active { model.onForeground() }
        }
        .onReceive(router.$walkRequested) { requested in
            guard requested else { return }
            router.walkRequested = false
            model.openWalk()
        }
    }
}

/// Opens the walking screen when the "Walk to unlock" or siren notification is tapped; shows banners in-app.
final class NotificationRouter: NSObject, ObservableObject, UNUserNotificationCenterDelegate {
    static let shared = NotificationRouter()

    @Published var walkRequested = false

    func userNotificationCenter(_ center: UNUserNotificationCenter, didReceive response: UNNotificationResponse,
                                withCompletionHandler completionHandler: @escaping () -> Void) {
        let route = response.notification.request.content.userInfo[Notifier.routeKey] as? String
        if route == NotificationKind.walk.rawValue || route == NotificationKind.siren.rawValue {
            DispatchQueue.main.async { self.walkRequested = true }
        }
        completionHandler()
    }

    func userNotificationCenter(_ center: UNUserNotificationCenter, willPresent notification: UNNotification,
                                withCompletionHandler completionHandler: @escaping (UNNotificationPresentationOptions) -> Void) {
        completionHandler([.banner, .list, .sound])
    }
}
