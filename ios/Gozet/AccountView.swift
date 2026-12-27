import AuthenticationServices
import SwiftUI

/// Android's AccountPage: ways to sign in, a new account by email, and the open account with its deletion.
struct AccountPage: View {
    @EnvironmentObject private var model: AppModel
    @ObservedObject private var account = Account.shared
    @State private var step = Step.ways
    @State private var busy = false
    @State private var note: Text?

    enum Step: Equatable { case ways, google, apple, email, create }

    private var finishing: Bool { account.pendingEmail != nil && account.link != nil }

    var body: some View {
        GroupsPage(title: "account.title") {
            Group {
                if let p = account.person, p.verified {
                    Profile(person: p, busy: $busy, note: $note)
                } else if let p = account.person {
                    Waiting(email: p.email, older: true, busy: $busy, note: $note)
                } else if finishing {
                    Finish(email: account.pendingEmail ?? "", busy: $busy, note: $note)
                } else if let email = account.pendingEmail {
                    Waiting(email: email, older: false, busy: $busy, note: $note)
                } else {
                    switch step {
                    case .ways: Ways(step: $step)
                    case .google, .apple: Confirm(step: $step, busy: $busy, note: $note)
                    case .email, .create: Email(step: $step, busy: $busy, note: $note)
                    }
                }
            }
            .disabled(busy)
            if busy { ProgressView().tint(Color("AccentColor")).frame(maxWidth: .infinity).padding(.top, 18) }
            if let note { NoteText(note) }
        }
        .onChange(of: step) { _, _ in
            note = nil
            // The next step's boxes shouldn't start behind the keyboard.
            UIApplication.shared.sendAction(#selector(UIResponder.resignFirstResponder), to: nil, from: nil, for: nil)
        }
        #if DEBUG
        .task {
            // -step opens one of the pages, for a picture.
            let args = ProcessInfo.processInfo.arguments
            switch args.firstIndex(of: "-step").flatMap({ $0 + 1 < args.count ? args[$0 + 1] : nil }) {
            case "create": step = .create
            case "apple": step = .apple
            case "waiting": try? await account.sendLink("deniz@ornek.com")
            case "finish":
                try? await account.sendLink("deniz@ornek.com")
                account.receive(URL(string: "https://\(AccountRules.host)/__/auth/links?link=demo")!)
            default: break
            }
        }
        #endif
        .onChange(of: account.person) { old, now in
            if old == nil, now != nil { step = .ways }
        }
    }
}

/// Runs one step at a time and says in plain words why it failed. Closing Google's or Apple's own panel isn't an error.
@MainActor
private func run(_ busy: Binding<Bool>, _ note: Binding<Text?>, failed: ((AccountError) -> Void)? = nil, _ work: @escaping @MainActor () async throws -> Void) {
    guard !busy.wrappedValue else { return }
    busy.wrappedValue = true
    note.wrappedValue = nil
    Task {
        do { try await work() } catch {
            let e = error as? AccountError ?? .failed
            if let failed { failed(e) }
            if let key = e.text { note.wrappedValue = Text(key) }
        }
        busy.wrappedValue = false
    }
}

private struct NoteText: View {
    let text: Text
    init(_ text: Text) { self.text = text }

    var body: some View {
        text.typo(14.5, 21).foregroundStyle(Color("Muted")).fixedSize(horizontal: false, vertical: true)
            .frame(maxWidth: .infinity, alignment: .leading)
            .padding(.horizontal, 18).padding(.top, 14)
            .accessibilityIdentifier("account-note")
    }
}

/// Text and buttons on one panel.
private struct Panel<Content: View>: View {
    @ViewBuilder let content: Content
    var body: some View { RowGroup { VStack(alignment: .leading, spacing: 12) { content }.frame(maxWidth: .infinity, alignment: .leading).padding(16) } }
}

private struct Heading: View {
    let title: LocalizedStringKey
    var body: some View { Text(title).typo(19, 26, .bold).foregroundStyle(Color("Ink")).accessibilityAddTraits(.isHeader) }
}

private struct Back: View {
    @Binding var step: AccountPage.Step
    var body: some View {
        Button { step = .ways } label: { Text("account_methods").typo(14.5, 20, .semibold).frame(minHeight: 44).contentShape(Rectangle()) }
            .buttonStyle(.plain).foregroundStyle(Color("AccentColor")).padding(.horizontal, 18).padding(.top, 8)
    }
}

/// A line of text that is a button, in the accent.
private struct TextLink: View {
    let title: Text
    var tone = Color("AccentColor")
    var underlined = false
    let action: () -> Void
    var body: some View {
        Button(action: action) { title.underline(underlined).typo(15.5, 22, .semibold).multilineTextAlignment(.center).frame(maxWidth: .infinity, minHeight: 48).contentShape(Rectangle()) }
            .buttonStyle(.plain).foregroundStyle(tone)
    }
}

private struct Field: View {
    let title: LocalizedStringKey
    @Binding var text: String
    var secret = false
    var kind: UITextContentType?
    var id = ""

    var body: some View {
        Group {
            if secret { SecureField(text: $text, prompt: Text(title).foregroundColor(Color("Muted"))) { Text(title) } }
            else { TextField(text: $text, prompt: Text(title).foregroundColor(Color("Muted"))) { Text(title) } }
        }
        .font(.inter(16))
        .foregroundStyle(Color("Ink"))
        .textContentType(kind)
        .keyboardType(kind == .username ? .emailAddress : .default)
        .textInputAutocapitalization(kind == .name ? .words : .never)
        .autocorrectionDisabled()
        .padding(.horizontal, 14)
        .frame(minHeight: 50)
        .background(PageFill(), in: RoundedRectangle(cornerRadius: 14))
        .accessibilityIdentifier(id)
    }
}

/// Google's supplied neutral pill and mark, without tint, in both themes.
private struct GoogleButton: View {
    var title: LocalizedStringKey = "sign_in_google"
    let action: () -> Void
    @Environment(\.isEnabled) private var enabled

    var body: some View {
        Button(action: action) {
            HStack(spacing: 10) {
                Image("GoogleMark").resizable().frame(width: 20, height: 20).accessibilityHidden(true)
                Text(title).font(.inter(16, .semibold)).lineLimit(1).minimumScaleFactor(0.8)
            }
            .foregroundStyle(Color(red: 0.122, green: 0.122, blue: 0.122))
            .frame(maxWidth: .infinity, minHeight: 52)
            .background(Color(red: 0.949, green: 0.949, blue: 0.949), in: Capsule())
            .contentShape(Capsule())
            .opacity(enabled ? 1 : 0.45)
        }
        .buttonStyle(.plain)
        .accessibilityIdentifier("google")
    }
}

/// Apple's own button; the page behind it asks for the terms first, so its tap is taken here.
private struct AppleButton: View {
    var goes = false
    let action: () -> Void
    @Environment(\.colorScheme) private var scheme
    @Environment(\.isEnabled) private var enabled

    var body: some View {
        SignInWithAppleButton(goes ? .continue : .signIn) { _ in } onCompletion: { _ in }
            .signInWithAppleButtonStyle(scheme == .dark ? .white : .black)
            .id(scheme)
            .frame(height: 52)
            .clipShape(Capsule())
            .allowsHitTesting(false)
            .overlay { Button(action: action) { Color.clear.contentShape(Capsule()) }.accessibilityHidden(true) }
            .opacity(enabled ? 1 : 0.45)
            .accessibilityElement(children: .ignore)
            .accessibilityLabel(Text(goes ? LocalizedStringKey("apple_continue") : LocalizedStringKey("sign_in_apple")))
            .accessibilityAddTraits(.isButton)
            .accessibilityAction { action() }
            .accessibilityIdentifier("apple")
    }
}

private struct Ways: View {
    @Binding var step: AccountPage.Step

    var body: some View {
        Panel {
            VStack(spacing: 10) {
                Image("Wordmark").resizable().scaledToFit().frame(height: 44).padding(.top, 6)
                Text("account_sign_in_sub").typo(14.5, 21).foregroundStyle(Color("Muted")).multilineTextAlignment(.center).padding(.bottom, 10)
                AppleButton { step = .apple }
                GoogleButton { step = .google }
                Button { step = .email } label: {
                    HStack(spacing: 10) { Ico("mail_verify", 20); Text("email_login").font(.inter(16, .semibold)) }
                        .foregroundStyle(Color("Ink"))
                        .frame(maxWidth: .infinity, minHeight: 52)
                        .overlay(Capsule().strokeBorder(Color("Muted"), lineWidth: 1))
                        .contentShape(Capsule())
                }
                .buttonStyle(.plain)
                .accessibilityIdentifier("email-login")
                TextLink(title: Text("create_account")) { step = .create }.accessibilityIdentifier("create")
            }
            .frame(maxWidth: .infinity)
        }
    }
}

/// The three texts, and the two boxes that are never ticked beforehand (Android's AccountConfirmation).
private struct Agreement: View {
    @EnvironmentObject private var model: AppModel
    @Binding var terms: Bool
    @Binding var adult: Bool
    var boxes = true

    var body: some View {
        VStack(alignment: .leading, spacing: 10) {
            ForEach([LegalDoc.terms, .notice, .privacy]) { doc in
                Button { model.path.append(.settings(.legal(doc.id))) } label: { Text(doc.title).typo(14.5, 20, .semibold).frame(minHeight: 34).contentShape(Rectangle()) }
                    .buttonStyle(.plain).foregroundStyle(Color("AccentColor"))
            }
            if boxes {
                CheckRow(on: $terms, text: Text("welcome.terms")).accessibilityIdentifier("terms")
                CheckRow(on: $adult, text: Text("welcome.age")).accessibilityIdentifier("adult")
            }
        }
    }
}

private struct Confirm: View {
    @Binding var step: AccountPage.Step
    @Binding var busy: Bool
    @Binding var note: Text?
    @State private var terms = false
    @State private var adult = false

    private var apple: Bool { step == .apple }

    var body: some View {
        Back(step: $step)
        Panel {
            Heading(title: apple ? "apple_continue" : "google_continue")
            Text(apple ? LocalizedStringKey("apple_first_signin") : LocalizedStringKey("google_first_signin")).typo(14.5, 21).foregroundStyle(Color("Muted"))
            Agreement(terms: $terms, adult: $adult)
            Group {
                if apple { AppleButton(goes: true, action: go) } else { GoogleButton(title: "google_continue", action: go) }
            }
            .disabled(!(terms && adult))
        }
    }

    private func go() {
        guard let agreement = AccountAgreement(terms: terms, adult: adult) else { return }
        let apple = apple
        run($busy, $note) {
            if apple { try await Account.shared.apple(AppleRequest().ask(), agreement) } else { try await Account.shared.google(agreement) }
        }
    }
}

/// Signing in with a password, or asking for the link that starts a new account.
private struct Email: View {
    @Binding var step: AccountPage.Step
    @Binding var busy: Bool
    @Binding var note: Text?
    @State private var email = ""
    @State private var password = ""
    @State private var tries = AttemptWindow()
    @State private var until = Date.distantPast
    @State private var now = Date()

    private var creating: Bool { step == .create }
    private var left: Int { max(0, Int(until.timeIntervalSince(now).rounded(.up))) }
    private var ready: Bool { left == 0 && AccountRules.isEmail(email) && (creating || !password.isEmpty) }

    var body: some View {
        Back(step: $step)
        Panel {
            Heading(title: creating ? "create_account" : "email_login")
            if creating {
                AppleButton { step = .apple }
                GoogleButton { step = .google }
                Text("or_email").typo(13.5, 20, .semibold).foregroundStyle(Color("Muted")).padding(.top, 4)
            }
            Field(title: "email", text: $email, kind: .username, id: "email")
            if creating {
                Agreement(terms: .constant(false), adult: .constant(false), boxes: false)
            } else {
                Field(title: "password", text: $password, secret: true, kind: .password, id: "password")
            }
            Button { creating ? send() : signIn() } label: {
                Text(creating ? LocalizedStringKey("send_link") : LocalizedStringKey("sign_in")).frame(maxWidth: .infinity)
            }
            .buttonStyle(InkButton()).disabled(!ready).accessibilityIdentifier("go").padding(.top, 4)
            if left > 0 && !busy {
                Text(String(format: NSLocalizedString("wait_seconds", comment: ""), left)).typo(13, 18).foregroundStyle(Color("Muted"))
            }
            if !creating {
                TextLink(title: Text("forgot_password")) {
                    let to = email.trimmingCharacters(in: .whitespacesAndNewlines)
                    pause()
                    run($busy, $note) { try await Account.shared.resetPassword(to); note = Text(String(format: NSLocalizedString("reset_sent", comment: ""), to)) }
                }
                .disabled(!AccountRules.isEmail(email) || left > 0)
                .opacity(AccountRules.isEmail(email) && left == 0 ? 1 : 0.45)
            }
            TextLink(title: Text(creating ? LocalizedStringKey("have_account") : LocalizedStringKey("no_account")), tone: Color("Ink")) {
                password = ""
                step = creating ? .email : .create
            }
        }
        .task(id: until) {
            while Date() < until, !Task.isCancelled { now = Date(); try? await Task.sleep(for: .seconds(1)) }
            now = Date()
        }
    }

    /// A short wait between mails, so the button can't be used to flood an address.
    private func pause() { now = Date(); until = now.addingTimeInterval(30) }

    private func send() {
        let to = email
        pause()
        run($busy, $note) { try await Account.shared.sendLink(to) }
    }

    private func signIn() {
        let (to, word) = (email, password)
        // Only failed tries count, so a correct password never shows a wait.
        run($busy, $note, failed: { _ in
            now = Date()
            tries.record(now)
            until = now.addingTimeInterval(tries.wait(now))
        }) { try await Account.shared.password(to, word) }
    }
}

/// The link was sent: opened from the mail on this phone, or copied and pasted.
private struct Waiting: View {
    let email: String
    /// An account that exists and was never confirmed.
    let older: Bool
    @Binding var busy: Bool
    @Binding var note: Text?
    @State private var left = 30

    var body: some View {
        Panel {
            VStack(spacing: 12) {
                Ico("mail_verify", 44).foregroundStyle(Color("AccentColor"))
                Heading(title: "verify_needed")
                Text(verbatim: email).typo(16, 22, .semibold).foregroundStyle(Color("Ink"))
                Text("verify_open").typo(14.5, 21).foregroundStyle(Color("Muted"))
            }
            .multilineTextAlignment(.center)
            .frame(maxWidth: .infinity)
        }
        VStack(spacing: 10) {
            if older {
                Button { run($busy, $note) { if try await !Account.shared.checkVerified() { note = Text("verify_not_yet") } } } label: { Text("verify_done").frame(maxWidth: .infinity) }
                    .buttonStyle(InkButton())
            } else {
                // The system's own paste button reads what was copied without another question.
                PasteButton(payloadType: String.self) { text in
                    let link = text.first.flatMap { URL(string: $0.trimmingCharacters(in: .whitespacesAndNewlines)) }
                    Task { @MainActor in note = link.map(Account.shared.receive) == true ? nil : Text("link_invalid") }
                }
                .buttonBorderShape(.capsule)
                .tint(Color("AccentColor"))
                .accessibilityHint(Text("paste_link"))
                Text("paste_link").typo(13, 18).foregroundStyle(Color("Muted"))
            }
            TextLink(title: Text("verify_resend") + Text(verbatim: left > 0 ? " (\(left))" : "")) {
                left = 30
                run($busy, $note) {
                    if older { try await Account.shared.sendVerification() } else { try await Account.shared.sendLink(email) }
                    note = Text(String(format: NSLocalizedString("verify_sent", comment: ""), email))
                }
            }
            .disabled(left > 0).opacity(left > 0 ? 0.45 : 1)
            TextLink(title: Text("guest_continue"), tone: Color("Ink")) {
                if older { Account.shared.signOut() }
                Account.shared.leaveRegistration()
            }
        }
        .padding(.horizontal, 16).padding(.top, 16)
        .task(id: left == 30) { while left > 0, !Task.isCancelled { try? await Task.sleep(for: .seconds(1)); left = max(0, left - 1) } }
    }
}

/// After the link: the name, the password and the terms.
private struct Finish: View {
    let email: String
    @Binding var busy: Bool
    @Binding var note: Text?
    @State private var name = ""
    @State private var password = ""
    @State private var again = ""
    @State private var terms = false
    @State private var adult = false

    private var problem: LocalizedStringKey? {
        if !password.isEmpty && !AccountRules.strong(password) { return "err_weak_password" }
        return !again.isEmpty && again != password ? "err_mismatch" : nil
    }
    private var ready: Bool { !name.allSatisfy(\.isWhitespace) && AccountRules.strong(password) && again == password && terms && adult }

    var body: some View {
        Panel {
            Heading(title: "create_account")
            Text(verbatim: email).typo(15.5, 22, .medium).foregroundStyle(Color("Ink"))
            Field(title: "name", text: $name, kind: .name, id: "name")
            Field(title: "password_new", text: $password, secret: true, kind: .newPassword, id: "password")
            Field(title: "password_again", text: $again, secret: true, kind: .newPassword, id: "password-again")
            if let problem { Text(problem).typo(13, 18).foregroundStyle(Color("AccentColor")) }
            Agreement(terms: $terms, adult: $adult)
            Button {
                guard let agreement = AccountAgreement(terms: terms, adult: adult) else { return }
                let (n, p) = (String(name.prefix(60)), password)
                run($busy, $note) { try await Account.shared.finish(name: n, password: p, agreement) }
            } label: { Text("complete_registration").frame(maxWidth: .infinity) }
                .buttonStyle(InkButton()).disabled(!ready).accessibilityIdentifier("finish")
            TextLink(title: Text("guest_continue"), tone: Color("Ink")) { Account.shared.leaveRegistration() }
        }
    }
}

private struct Profile: View {
    @ObservedObject private var account = Account.shared
    let person: Person
    @Binding var busy: Bool
    @Binding var note: Text?
    @State private var deleting = false
    @State private var owner: Account.Owner?
    @State private var password = ""

    private var hidden: Bool { person.email.hasSuffix("@privaterelay.appleid.com") }

    var body: some View {
        Panel {
            HStack(spacing: 14) {
                Ico("person", 24).foregroundStyle(Color("OnSelected")).frame(width: 48, height: 48).background(Color("Selected"), in: RoundedRectangle(cornerRadius: 16))
                VStack(alignment: .leading, spacing: 2) {
                    Text(verbatim: person.name.isEmpty ? person.email : person.name).typo(17, 23, .semibold).foregroundStyle(Color("Ink"))
                    if !person.name.isEmpty, person.name != person.email {
                        Text(verbatim: person.email).typo(14.5, 20).foregroundStyle(Color("Muted")).textSelection(.enabled)
                    }
                    if let at = account.lastSync {
                        Text(String(format: NSLocalizedString("last_synced", comment: ""), at.formatted(date: .omitted, time: .shortened)))
                            .typo(13, 18).foregroundStyle(Color("Muted")).accessibilityIdentifier("synced")
                    }
                }
            }
        }
        // Android has no Apple button, but the same account opens there with this address and a password.
        if person.ways == [.apple] {
            RowGroup(note: "account.android_note") {
                PageRow(title: Text("account.android"), opens: false) {
                    run($busy, $note) {
                        try await Account.shared.resetPassword(person.email)
                        note = Text(String(format: NSLocalizedString("reset_sent", comment: ""), person.email))
                    }
                }
            }
        }
        RowGroup {
            PageRow(title: Text("sign_out"), opens: false) { account.signOut() }
        }
        // Under the card and underlined, as on Android (Ege, Dec 27).
        if !deleting {
            TextLink(title: Text("delete_account"), underlined: true) { withAnimation { deleting = true }; owner = nil; password = ""; note = nil }
                .padding(.horizontal, 16).padding(.top, 14)
                .accessibilityIdentifier("delete-account")
        }
        if account.deletionPending { NoteText(Text("delete_pending")) }
        if deleting {
            Panel {
                Heading(title: owner == nil ? "verify_owner" : "delete_account")
                Text(verbatim: person.email).typo(14.5, 20, .medium).foregroundStyle(Color("Ink"))
                if let owner {
                    Text("delete_without_plan").typo(14.5, 21).foregroundStyle(Color("Muted"))
                    Button { run($busy, $note, failed: { _ in deleting = false }) { try await account.delete(owner) } } label: { Text("delete").frame(maxWidth: .infinity) }
                        .buttonStyle(InkButton()).accessibilityIdentifier("delete-now")
                } else if person.ways.contains(.google) {
                    Text("delete_google_info").typo(14.5, 21).foregroundStyle(Color("Muted"))
                    GoogleButton(title: "verify_google") { prove { try await account.proveWithGoogle() } }
                } else if person.ways.contains(.apple) {
                    Text("delete_apple_info").typo(14.5, 21).foregroundStyle(Color("Muted"))
                    AppleButton(goes: true) { prove { try await account.prove(apple: AppleRequest().ask()) } }
                } else {
                    Text("delete_password_info").typo(14.5, 21).foregroundStyle(Color("Muted"))
                    Field(title: "current_password", text: $password, secret: true, kind: .password, id: "password")
                    Button { let p = password; password = ""; prove { try await account.prove(password: p) } } label: { Text("verify_owner").frame(maxWidth: .infinity) }
                        .buttonStyle(InkButton()).disabled(password.isEmpty).accessibilityIdentifier("prove")
                }
                TextLink(title: Text("cancel"), tone: Color("Ink")) { deleting = false }
            }
        }
    }

    private func prove(_ work: @escaping @MainActor () async throws -> Account.Owner) {
        busy = true
        note = nil
        Task {
            do { owner = try await work() }
            catch AccountError.cancelled {}
            catch { note = Text("verify_owner_error") }
            busy = false
        }
    }
}

/// The account at the top of Settings: who is signed in and when it last synced, or a way to sign in.
struct AccountRow: View {
    @EnvironmentObject private var model: AppModel
    @ObservedObject private var account = Account.shared

    var body: some View {
        if account.available {
            RowGroup {
                Button { model.path.append(.settings(.account)) } label: {
                    HStack(spacing: 14) {
                        Ico("person", 22).foregroundStyle(Color("OnSelected")).frame(width: 42, height: 42).background(Color("Selected"), in: RoundedRectangle(cornerRadius: 14))
                        VStack(alignment: .leading, spacing: 1) {
                            Text(verbatim: name).typo(16, 22, .semibold).foregroundStyle(Color("Ink")).lineLimit(1)
                            Text(verbatim: detail).typo(13, 18).foregroundStyle(Color("Muted"))
                        }
                        .multilineTextAlignment(.leading)
                        Spacer(minLength: 0)
                        Chevron()
                    }
                    .padding(.horizontal, 16).padding(.vertical, 13)
                    .contentShape(Rectangle())
                }
                .buttonStyle(.plain)
                .accessibilityIdentifier("account")
            }
        }
    }

    private var name: String {
        guard let p = account.person else { return NSLocalizedString("account_sign_in_title", comment: "") }
        return p.name.isEmpty ? p.email : p.name
    }

    private var detail: String {
        if account.person == nil { return NSLocalizedString("account_sign_in_sub", comment: "") }
        guard let at = account.lastSync else { return NSLocalizedString("account_manage", comment: "") }
        return String(format: NSLocalizedString("last_synced", comment: ""), at.formatted(date: .omitted, time: .shortened))
    }
}
