import AuthenticationServices
import CryptoKit
import FirebaseAuth
import FirebaseCore
import FirebaseFirestore
import GoogleSignIn
import SwiftUI

struct Person: Equatable, Sendable {
    enum Way: String, Sendable { case google = "google.com", apple = "apple.com", password }
    var uid: String
    var email: String
    var name: String
    /// Google and Apple accounts always; an email account once its link was opened. Nothing syncs before that.
    var verified: Bool
    var ways: Set<Way>
}

/// What can go wrong, in Android's words (Account.reason).
enum AccountError: Error, Equatable {
    case weakPassword, emailUsed, wrongLogin, tooMany, network, unavailable, linkExpired, cancelled, failed

    var text: LocalizedStringKey? {
        switch self {
        case .weakPassword: "err_weak_password"
        case .emailUsed: "err_email_used"
        case .wrongLogin: "err_wrong_login"
        case .tooMany: "err_too_many"
        case .network: "err_network"
        case .unavailable: "err_unavailable"
        case .linkExpired: "link_expired"
        case .cancelled: nil
        case .failed: "account_failed"
        }
    }
}

/// Apple's answer: the token for Firebase, and the code that takes the permission back when the account is deleted.
struct AppleProof: Sendable {
    var token: String
    var nonce: String
    var name: PersonNameComponents?
    var code: String?
}

/// Who signs in and what they prove; Firebase, or a stand-in for tests and pictures.
@MainActor
protocol AccountService: AnyObject {
    var store: any AccountStore { get }
    var person: Person? { get }
    /// True for an account made just now.
    func google() async throws -> Bool
    func apple(_ proof: AppleProof) async throws -> Bool
    func password(_ email: String, _ password: String) async throws
    func sendLink(_ email: String) async throws
    func isLink(_ link: String) -> Bool
    /// Opens the account behind the link; a new one gets the name and password.
    func finish(_ email: String, _ link: String, name: String, password: String) async throws -> Bool
    func reload() async throws
    func sendVerification() async throws
    func resetPassword(_ email: String) async throws
    func signOut()
    func proveWithGoogle() async throws
    func prove(password: String) async throws
    func prove(apple: AppleProof) async throws
    func revoke(appleCode: String) async throws
    func deleteIdentity() async throws
}

/// Android's Account.kt. The app works fully without an account; this starts only after the terms.
@MainActor
final class Account: ObservableObject {
    static let shared = Account()

    @Published private(set) var person: Person?
    @Published private(set) var lastSync: Date?
    /// The address waiting for its link, for a day.
    @Published private(set) var pendingEmail: String?
    /// The link that was opened; the account is made with a name and password after it.
    @Published private(set) var link: String?
    @Published private(set) var deletionPending = false
    /// False while the Firebase project doesn't know the iPhone app: there is nothing to sign in to.
    @Published private(set) var available = false

    private var service: (any AccountService)?
    private var sync: AccountSync?
    private let kept = UserDefaults.standard

    func start(state: @escaping () -> SyncedState, use: @escaping (SyncedState) -> Void) {
        guard service == nil, let s = Self.make() else { return }
        service = s
        sync = AccountSync(store: s.store, kept: kept, uid: { [weak s] in s?.person?.uid }, state: state, use: use)
        // The phone's keychain outlives a deleted app. Signed in without its settings, a new installation would write its
        // own over the account's.
        if !kept.bool(forKey: "account.installed") {
            s.signOut()
            kept.set(true, forKey: "account.installed")
        }
        available = true
        loadPending()
        refresh()
    }

    private static func make() -> (any AccountService)? {
        #if DEBUG
        if StoreDemo.on { return DemoAccount() }
        #endif
        return Services.start().map { FirebaseAccount($0.accounts) }
    }

    private func refresh() {
        person = service?.person
        deletionPending = person.map { sync?.deletionPending($0.uid) ?? false } ?? false
    }

    private func need() throws -> (any AccountService, AccountSync) {
        guard let service, let sync else { throw AccountError.unavailable }
        return (service, sync)
    }

    // MARK: Signing in

    /// Kept only on this phone: which texts were accepted when this account was made.
    private func keepReceipt(_ isNew: Bool, _ agreement: AccountAgreement) {
        guard isNew, let uid = service?.person?.uid else { return }
        kept.set(agreement.fields, forKey: "registration_" + uid)
    }

    private func signedIn() async {
        refresh()
        guard person?.verified == true else { return }
        // The account is open even if its settings can't come now; the next sync tries again.
        try? await syncNow(signingIn: true)
    }

    func google(_ agreement: AccountAgreement) async throws {
        let (service, _) = try need()
        keepReceipt(try await service.google(), agreement)
        await signedIn()
    }

    func apple(_ proof: AppleProof, _ agreement: AccountAgreement) async throws {
        let (service, _) = try need()
        keepReceipt(try await service.apple(proof), agreement)
        await signedIn()
    }

    func password(_ email: String, _ password: String) async throws {
        try await need().0.password(email.trimmingCharacters(in: .whitespacesAndNewlines), password)
        await signedIn()
    }

    func resetPassword(_ email: String) async throws {
        try await need().0.resetPassword(email.trimmingCharacters(in: .whitespacesAndNewlines))
    }

    // MARK: A new account by email: the link first, then the name and password

    private func loadPending() {
        let at = kept.object(forKey: "pending.at") as? Date ?? .distantPast
        if service?.person != nil || !(0...86_400).contains(Date().timeIntervalSince(at)) { leaveRegistration() }
        else { pendingEmail = kept.string(forKey: "pending.email") }
    }

    func leaveRegistration() {
        kept.removeObject(forKey: "pending.email")
        kept.removeObject(forKey: "pending.at")
        link = nil
        pendingEmail = nil
    }

    func sendLink(_ address: String) async throws {
        let email = address.trimmingCharacters(in: .whitespacesAndNewlines)
        try await need().0.sendLink(email)
        // Never a password or the link itself.
        kept.set(email, forKey: "pending.email")
        kept.set(Date(), forKey: "pending.at")
        link = nil
        pendingEmail = email
    }

    @discardableResult
    func receive(_ url: URL) -> Bool {
        guard pendingEmail != nil, service?.person == nil, AccountRules.isRegistration(url), service?.isLink(url.absoluteString) == true else { return false }
        link = url.absoluteString
        return true
    }

    func finish(name: String, password: String, _ agreement: AccountAgreement) async throws {
        let (service, _) = try need()
        guard let email = pendingEmail, let link, AccountRules.strong(password) else { throw AccountError.failed }
        do {
            keepReceipt(try await service.finish(email, link, name: name.trimmingCharacters(in: .whitespacesAndNewlines), password: password), agreement)
        } catch AccountError.linkExpired {
            self.link = nil
            throw AccountError.linkExpired
        } catch {
            // The link works once: an account opened by it stays open even if its name couldn't be written.
            if service.person != nil { leaveRegistration(); refresh() }
            throw error
        }
        leaveRegistration()
        await signedIn()
    }

    /// For an older email account whose address was never confirmed.
    func checkVerified() async throws -> Bool {
        try await need().0.reload()
        refresh()
        guard person?.verified == true else { return false }
        await signedIn()
        return true
    }

    func sendVerification() async throws { try await need().0.sendVerification() }

    func signOut() {
        service?.signOut()
        lastSync = nil
        refresh()
    }

    // MARK: Sync

    func syncNow(signingIn: Bool = false) async throws {
        guard let sync, let p = service?.person, p.verified else { return }
        if let at = try await sync.sync(p.uid, signingIn: signingIn) { lastSync = at }
    }

    private var waiting: Task<Void, Never>?

    /// Changes go to the account a few seconds after they're made.
    func changed() {
        guard person?.verified == true else { return }
        waiting?.cancel()
        waiting = Task {
            try? await Task.sleep(for: .seconds(8))
            if !Task.isCancelled { try? await syncNow() }
        }
    }

    /// The phone stops the app soon after it leaves the screen, so a waiting change goes now.
    func leaving() {
        guard person?.verified == true, waiting != nil else { return }
        waiting?.cancel()
        waiting = nil
        let app = UIApplication.shared
        var id = UIBackgroundTaskIdentifier.invalid
        id = app.beginBackgroundTask { app.endBackgroundTask(id) }
        Task {
            try? await syncNow()
            app.endBackgroundTask(id)
        }
    }

    // MARK: Deleting the account

    /// The owner proves who they are first; the deletion is confirmed apart, within two minutes.
    struct Owner { let proof: AccountSync.Proof; let appleCode: String? }

    func proveWithGoogle() async throws -> Owner { try await proven { try await $0.proveWithGoogle() } }
    func prove(password: String) async throws -> Owner { try await proven { try await $0.prove(password: password) } }
    func prove(apple: AppleProof) async throws -> Owner { try await proven(code: apple.code) { try await $0.prove(apple: apple) } }

    private func proven(code: String? = nil, _ work: (any AccountService) async throws -> Void) async throws -> Owner {
        let (service, _) = try need()
        guard let uid = service.person?.uid else { throw AccountError.failed }
        try await work(service)
        guard service.person?.uid == uid else { throw AccountError.failed }
        return Owner(proof: .init(uid: uid, at: Date()), appleCode: code)
    }

    func delete(_ owner: Owner) async throws {
        let (service, sync) = try need()
        waiting?.cancel()
        defer { refresh() }
        try await sync.delete(owner.proof.uid, proof: owner.proof, revoke: {
            guard let code = owner.appleCode else { return }
            // Apple asks for this. Without a connection nothing is deleted yet; if Apple itself refuses, the account still goes.
            do { try await service.revoke(appleCode: code) } catch AccountError.network { throw AccountError.network } catch {}
        }, identity: { try await service.deleteIdentity() })
        lastSync = nil
    }
}

/// Android's AccountAgreement: the terms and the age are confirmed apart. No marketing consent.
struct AccountAgreement {
    static let terms = "1.5", notice = "1.2", privacy = "1.4"
    let fields: [String: Any]

    init?(terms: Bool, adult: Bool) {
        guard terms && adult else { return nil }
        fields = ["eventId": UUID().uuidString.lowercased(), "confirmedAtMs": nowMillis(),
                  "language": Locale.current.language.languageCode?.identifier == "tr" ? "tr" : "en",
                  "termsAccepted": Self.terms, "adultDeclared": true, "noticeOffered": Self.notice, "privacyOffered": Self.privacy]
    }
}

// MARK: Firebase

@MainActor
private final class FirebaseAccount: AccountService {
    private let auth: Auth
    private let app: FirebaseApp
    let store: any AccountStore

    init(_ app: FirebaseApp) {
        self.app = app
        auth = Auth.auth(app: app)
        auth.useAppLanguage()
        store = FirestoreAccounts(db: Firestore.firestore(app: app))
    }

    var person: Person? {
        guard let u = auth.currentUser, !u.isAnonymous else { return nil }
        let ways = Set(u.providerData.compactMap { Person.Way(rawValue: $0.providerID) })
        return Person(uid: u.uid, email: u.email ?? "", name: u.displayName ?? "",
                      verified: u.isEmailVerified || ways.contains(.google) || ways.contains(.apple), ways: ways)
    }

    private func plain<T>(_ work: () async throws -> T) async throws -> T {
        do { return try await work() } catch let e as AccountError { throw e } catch { throw Self.reason(error) }
    }

    private static func reason(_ error: Error) -> AccountError {
        let e = error as NSError
        if e.domain == kGIDSignInErrorDomain { return e.code == GIDSignInError.canceled.rawValue ? .cancelled : .failed }
        if e.domain == NSURLErrorDomain { return .network }
        guard e.domain == AuthErrorDomain, let code = AuthErrorCode(rawValue: e.code) else { return .failed }
        switch code {
        case .weakPassword: return .weakPassword
        case .emailAlreadyInUse, .accountExistsWithDifferentCredential, .credentialAlreadyInUse: return .emailUsed
        case .wrongPassword, .invalidCredential, .invalidEmail, .userNotFound, .userDisabled, .userMismatch: return .wrongLogin
        case .tooManyRequests: return .tooMany
        case .networkError: return .network
        case .expiredActionCode, .invalidActionCode: return .linkExpired
        case .operationNotAllowed, .unauthorizedDomain, .invalidContinueURI, .missingContinueURI, .missingIosBundleID, .appNotAuthorized,
             .internalError: return .unavailable
        default: return .failed
        }
    }

    private func googleCredential() async throws -> AuthCredential {
        guard let id = app.options.clientID, let top = Self.top() else { throw AccountError.unavailable }
        GIDSignIn.sharedInstance.configuration = GIDConfiguration(clientID: id)
        let result = try await GIDSignIn.sharedInstance.signIn(withPresenting: top)
        // Firebase keeps the session; Google's own copy isn't needed on the phone.
        defer { GIDSignIn.sharedInstance.signOut() }
        guard let token = result.user.idToken?.tokenString else { throw AccountError.failed }
        return GoogleAuthProvider.credential(withIDToken: token, accessToken: result.user.accessToken.tokenString)
    }

    private static func top() -> UIViewController? {
        let scene = UIApplication.shared.connectedScenes.compactMap { $0 as? UIWindowScene }.first { $0.activationState == .foregroundActive }
        var top = (scene?.keyWindow ?? scene?.windows.first)?.rootViewController
        while let next = top?.presentedViewController, !next.isBeingDismissed { top = next }
        return top
    }

    private func credential(_ a: AppleProof) -> AuthCredential {
        OAuthProvider.appleCredential(withIDToken: a.token, rawNonce: a.nonce, fullName: a.name)
    }

    func google() async throws -> Bool {
        try await plain { try await auth.signIn(with: googleCredential()).additionalUserInfo?.isNewUser == true }
    }

    func apple(_ proof: AppleProof) async throws -> Bool {
        try await plain { try await auth.signIn(with: credential(proof)).additionalUserInfo?.isNewUser == true }
    }

    func password(_ email: String, _ password: String) async throws {
        try await plain { _ = try await auth.signIn(withEmail: email, password: password) }
    }

    func sendLink(_ email: String) async throws {
        let s = ActionCodeSettings()
        s.url = URL(string: "https://\(AccountRules.host)/finishSignup")
        s.handleCodeInApp = true
        if let id = Bundle.main.bundleIdentifier { s.setIOSBundleID(id) }
        try await plain { try await auth.sendSignInLink(toEmail: email, actionCodeSettings: s) }
    }

    func isLink(_ link: String) -> Bool { auth.isSignIn(withEmailLink: link) }

    func finish(_ email: String, _ link: String, name: String, password: String) async throws -> Bool {
        try await plain {
            let result: AuthDataResult
            do { result = try await auth.signIn(withEmail: email, link: link) } catch {
                let r = Self.reason(error)
                throw r == .wrongLogin ? AccountError.linkExpired : r
            }
            let isNew = result.additionalUserInfo?.isNewUser == true
            if isNew {
                try await result.user.updatePassword(to: password)
                let change = result.user.createProfileChangeRequest()
                change.displayName = name
                try await change.commitChanges()
            }
            return isNew
        }
    }

    func reload() async throws { try await plain { try await auth.currentUser?.reload() } }
    func sendVerification() async throws { try await plain { try await auth.currentUser?.sendEmailVerification() } }
    func resetPassword(_ email: String) async throws { try await plain { try await auth.sendPasswordReset(withEmail: email) } }
    func signOut() { try? auth.signOut() }

    private func prove(_ c: AuthCredential) async throws {
        guard let u = auth.currentUser else { throw AccountError.failed }
        try await u.reauthenticate(with: c)
    }

    func proveWithGoogle() async throws { try await plain { try await prove(googleCredential()) } }
    func prove(password: String) async throws { try await plain { try await prove(EmailAuthProvider.credential(withEmail: auth.currentUser?.email ?? "", password: password)) } }
    func prove(apple: AppleProof) async throws { try await plain { try await prove(credential(apple)) } }
    func revoke(appleCode: String) async throws { try await plain { try await auth.revokeToken(withAuthorizationCode: appleCode) } }
    func deleteIdentity() async throws { try await plain { try await auth.currentUser?.delete() } }
}

private struct FirestoreAccounts: AccountStore, @unchecked Sendable {
    let db: Firestore
    private func doc(_ uid: String) -> DocumentReference { db.collection("users").document(uid) }

    func load(_ uid: String) async throws -> AccountRecord? {
        let d = try await doc(uid).getDocument(source: .server)
        guard d.exists else { return nil }
        let ms = (d.get("updatedAt") as? NSNumber)?.doubleValue
        return AccountRecord(settings: d.get("settings") as? String, interests: d.get("interests") as? String,
                             updated: ms.map { Date(timeIntervalSince1970: $0 / 1000) })
    }

    func save(_ uid: String, settings: String, interests: String, at: Date) async throws {
        try await doc(uid).setData(["settings": settings, "interests": interests, "updatedAt": Int64(at.timeIntervalSince1970 * 1000)], merge: true)
    }

    func remove(_ uid: String) async throws { try await doc(uid).delete() }
}

// MARK: Sign in with Apple

/// Asks Apple's own panel. The random word ties its answer to this request.
@MainActor
final class AppleRequest: NSObject, ASAuthorizationControllerDelegate, ASAuthorizationControllerPresentationContextProviding {
    private var answer: CheckedContinuation<AppleProof, Error>?
    private let nonce = (0..<32).map { _ in String(format: "%02x", UInt8.random(in: .min ... .max)) }.joined()

    func ask() async throws -> AppleProof {
        #if DEBUG
        if StoreDemo.on { return AppleProof(token: "demo", nonce: nonce, name: nil, code: "demo") }
        #endif
        let request = ASAuthorizationAppleIDProvider().createRequest()
        request.requestedScopes = [.fullName, .email]
        request.nonce = SHA256.hash(data: Data(nonce.utf8)).map { String(format: "%02x", $0) }.joined()
        let controller = ASAuthorizationController(authorizationRequests: [request])
        controller.delegate = self
        controller.presentationContextProvider = self
        return try await withCheckedThrowingContinuation {
            answer = $0
            controller.performRequests()
        }
    }

    private func give(_ r: Result<AppleProof, Error>) {
        answer?.resume(with: r)
        answer = nil
    }

    func authorizationController(controller: ASAuthorizationController, didCompleteWithAuthorization a: ASAuthorization) {
        guard let c = a.credential as? ASAuthorizationAppleIDCredential, let token = c.identityToken.map({ String(decoding: $0, as: UTF8.self) }) else {
            return give(.failure(AccountError.failed))
        }
        give(.success(AppleProof(token: token, nonce: nonce, name: c.fullName, code: c.authorizationCode.map { String(decoding: $0, as: UTF8.self) })))
    }

    func authorizationController(controller: ASAuthorizationController, didCompleteWithError error: Error) {
        give(.failure((error as? ASAuthorizationError)?.code == .canceled ? AccountError.cancelled : AccountError.failed))
    }

    func presentationAnchor(for controller: ASAuthorizationController) -> ASPresentationAnchor {
        let scenes = UIApplication.shared.connectedScenes.compactMap { $0 as? UIWindowScene }
        return (scenes.first { $0.activationState == .foregroundActive } ?? scenes.first)?.keyWindow ?? ASPresentationAnchor()
    }
}

#if DEBUG
/// The stand-in of the tests and pictures: an account kept in memory, with an invented reader and another phone's settings.
/// -account: signed in. -relay: with Apple's hidden address. The link is the address itself; the password is "gozet2026".
@MainActor
final class DemoAccount: AccountService {
    private final class Memory: AccountStore, @unchecked Sendable {
        private let lock = NSLock()
        private var records: [String: AccountRecord] = [
            "demo": AccountRecord(settings: #"{"topics":{"t":"s","v":"TOP\nLATEST\nSPORTS\ns:culture"},"theme":{"t":"s","v":"DARK"}}"#, interests: "{}", updated: Date()),
        ]
        func load(_ uid: String) async throws -> AccountRecord? { lock.withLock { records[uid] } }
        func save(_ uid: String, settings: String, interests: String, at: Date) async throws {
            lock.withLock { records[uid] = AccountRecord(settings: settings, interests: interests, updated: at) }
        }
        func remove(_ uid: String) async throws { lock.withLock { records[uid] = nil } }
    }

    let store: any AccountStore = Memory()
    private(set) var person: Person?
    private var linked: String?

    init() {
        let args = ProcessInfo.processInfo.arguments
        if args.contains("-account") || args.contains("-relay") {
            UserDefaults.standard.set(true, forKey: "account.installed")
            person = args.contains("-relay")
                ? Person(uid: "apple", email: "k7x2m9@privaterelay.appleid.com", name: "Deniz Örnek", verified: true, ways: [.apple])
                : Person(uid: "new", email: "deniz@ornek.com", name: "Deniz Örnek", verified: true, ways: [.google])
        }
    }

    func google() async throws -> Bool {
        person = Person(uid: "demo", email: "deniz@ornek.com", name: "Deniz Örnek", verified: true, ways: [.google])
        return false
    }
    func apple(_ proof: AppleProof) async throws -> Bool {
        person = Person(uid: "apple", email: "k7x2m9@privaterelay.appleid.com", name: "Deniz Örnek", verified: true, ways: [.apple])
        return true
    }
    func password(_ email: String, _ password: String) async throws {
        if password != "gozet2026" { throw AccountError.wrongLogin }
        person = Person(uid: "demo", email: email, name: "Deniz Örnek", verified: true, ways: [.password])
    }
    func sendLink(_ email: String) async throws { linked = email }
    func isLink(_ link: String) -> Bool { linked != nil }
    func finish(_ email: String, _ link: String, name: String, password: String) async throws -> Bool {
        person = Person(uid: "mail", email: email, name: name, verified: true, ways: [.password])
        return true
    }
    func reload() async throws {}
    func sendVerification() async throws {}
    func resetPassword(_ email: String) async throws {}
    func signOut() { person = nil }
    func proveWithGoogle() async throws {}
    func prove(password: String) async throws { if password != "gozet2026" { throw AccountError.wrongLogin } }
    func prove(apple: AppleProof) async throws {}
    func revoke(appleCode: String) async throws {}
    func deleteIdentity() async throws { person = nil }
}
#endif
