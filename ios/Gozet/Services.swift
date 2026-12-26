import FirebaseAppCheck
import FirebaseCore
import Foundation

/// Android's PulseApp.kt: the two Firebase projects. Gemini runs in its own project without billing (gozet-ai), so it stays
/// on the free tier; the shared summaries are in pulse-9353c. Started after the first screen's terms, never by itself.
enum Services {
    /// What an app sends with every request. Public values, as in Android's code: the projects are kept by App Check and rules.
    struct Project {
        let app: String
        let sender: String
        let project: String
        let key: String
        /// For Google's own sign-in; its reverse is a URL scheme in project.yml.
        var client: String? = nil
    }

    // From the GoogleService-Info.plist of each project (docs/IOS.md).
    static let accounts: Project? = Project(
        app: "1:60260775416:ios:22cdfb792ed4337a6a920d", sender: "60260775416",
        project: "pulse-9353c", key: "AIzaSyDp_dhGp0pF-WgdNjVP_43wW0jThOhvc4A",
        client: "60260775416-2a8s7cshj9m4gm3eh60i1frsrj2rs8qd.apps.googleusercontent.com")
    static let gemini: Project? = Project(
        app: "1:781777314023:ios:d77d7c6a10376e08b68242", sender: "781777314023",
        project: "gozet-ai", key: "AIzaSyAu2BPh9eG5LbdIn0QNtzMmc9-fua3cADM")

    private static let geminiName = "gozet-ai"
    private static let lock = NSLock()
    nonisolated(unsafe) private static var started = false

    /// Both apps, or nil in the simulator.
    static func start() -> (accounts: FirebaseApp, gemini: FirebaseApp)? {
        guard let accounts, let gemini else { return nil }
        #if targetEnvironment(simulator)
        // App Attest needs a real iPhone, and a debug token would have to be allowed in the console.
        return nil
        #else
        lock.withLock {
            guard !started else { return }
            started = true
            AppCheck.setAppCheckProviderFactory(Attest())
            FirebaseApp.configure(options: options(accounts))
            FirebaseApp.configure(name: geminiName, options: options(gemini))
        }
        guard let a = FirebaseApp.app(), let g = FirebaseApp.app(name: geminiName) else { return nil }
        return (a, g)
        #endif
    }

    private static func options(_ p: Project) -> FirebaseOptions {
        let o = FirebaseOptions(googleAppID: p.app, gcmSenderID: p.sender)
        o.projectID = p.project
        o.apiKey = p.key
        o.clientID = p.client
        o.bundleID = Bundle.main.bundleIdentifier ?? ""
        return o
    }

    private final class Attest: NSObject, AppCheckProviderFactory {
        func createProvider(with app: FirebaseApp) -> (any AppCheckProvider)? { AppAttestProvider(app: app) }
    }
}
