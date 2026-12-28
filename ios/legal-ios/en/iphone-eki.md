# Gözet iPhone Addendum

Version 1.0 · 28 December 2026

This Addendum explains how the Gözet Terms of Use, Privacy Policy and KVKK Information Notice apply to the iPhone version. Where they differ, this Addendum applies to the iPhone version. The Turkish text prevails.

## 1. Distribution

The iPhone version is distributed through the Apple App Store. For the iPhone version, "Google Play" and "Android" in those texts read as "App Store" and "iOS".

## 2. Features the iPhone version doesn't have

The iPhone version has no ads or subscription. The parts of the texts about these features don't apply to it.

## 3. Personal data

- The iPhone version has no analytics or tracking software. Unless you open a Gözet Account, it sends no personal data to the Developer by itself apart from the app integrity check in section 6.
- The following stay on the device. When you sign in to a Gözet Account, those listed in section 5 are also synced with it. Settings and the summary language, followed and muted words, hidden and added outlets, saved stories, the outlet, category and word scores For you learned from what you read, your More and Less choices, the addresses of the stories you opened lately (up to 600), a history of the alerts sent with their headlines (up to 50), the last headlines shown in the widget, and the record of your age statement and acceptance. If device backup is on, they may be part of your own backup with Apple.
- Article texts are kept on the device for offline reading: a saved story's text until you remove it, and other stories you open in the Gözet reader for about three days. Texts past that time are deleted the next time Gözet opens. These texts are left out of device backup.
- You can delete saved stories, words and outlets one by one in the app. Delete what For you learned, your More and Less choices and the list of opened stories in Settings > Categories and words > Clear reading history, where learning can also be turned off. Delete the alert history on the Notifications page. Delete the rest on the device by removing Gözet. Removing Gözet doesn't delete your account.
- If you email the Developer, your message is processed as the Privacy Policy describes.
- A message sent from the "Send feedback" page is kept in Google LLC's Cloud Firestore with its kind (idea or problem) and the time it was sent, and only the Developer reads it. Your name, email address, account or a device identifier is never added, so please don't write personal information in the message. Until it is known to have arrived, a draft stays on your phone and can be deleted on the same page.

## 4. Services the device connects to directly

News doesn't pass through a server of the Developer. The service you connect to receives your IP address and standard connection details:

- Google News (Google LLC): headline lists and resolving story links. The topics you choose, the words you follow and what you search for on the Search screen are sent as search terms. Gözet keeps no search history. Followed words and the news of the sections you chose are also searched in the background to prepare alerts, so we suggest not searching for or following words that reveal something sensitive about you, such as your health.
- Outlets' sites: the story's own page, headline lists, pictures and article text. Some pictures can be downloaded before you move to a section, so that lists open quickly. When a story in a list has no picture, it is taken from the story's own page. When you add an outlet, the app connects to the site you typed; if the site offers no feed, its domain is searched on Google News.
- Google (Google LLC): the outlet's icon shown beside a story. Only the outlet's domain is sent.

- easylist.to and AdGuard (filters.adtidy.org): the in-app browser's lists of ads and trackers, downloaded at most once a week and only when that browser is used with ad blocking on. The pages you visit are not sent to these services; blocking happens on your phone.
- GitHub (GitHub, Inc.): the voice packs, when you choose or download the voices Duru or Ekin.

At first, stories open on the publisher's own site, in the in-app browser. In Settings > Look and reading > Open stories in you can choose the Gözet reader or your phone's browser instead. When you open a publisher's site, that site's own privacy and cookie rules apply, and your IP address and standard connection details reach the site and the other services it works with. The in-app browser uses Apple's WebKit. Gözet doesn't keep what you type or visit there or send it to the Developer. Sites can keep their own cookies on your phone.

## 5. Gözet Account

- Gözet works fully without an account. The account is the same as on Android and works on both phones.
- On the iPhone you can sign in with Apple as well as with Google or email. With Sign in with Apple, Apple gives Gözet your name (on the first sign-in, if you allow it), your email address or a hidden relay address, and a user number made only for Gözet. These are kept in Google LLC's Firebase Authentication. If you choose the hidden address, Apple forwards Gözet's emails to you.
- The account syncs: sections, theme and reading preferences, alert preferences, followed and muted words, hidden and added outlets, summary settings, saved stories and the scores For you learned. Your More and Less choices, the list of stories you read and the alert history are not synced.
- When you sign in on a new phone, the account's settings come to it. If two phones use the same account, the settings saved last apply.
- Signing out doesn't delete what is on the device. Delete the account by tapping it at the top of Settings and choosing Delete my account. Your identity is verified first, then the synced data and the account are permanently deleted. If you signed in with Apple, Apple's permission is also taken back.
- The purposes, legal grounds, storage periods and transfers abroad of account data are those in the Privacy Policy and the KVKK Information Notice. What they say about signing in with Google also applies to signing in with Apple, with the differences above.

## 6. AI Summaries

- AI Summaries stay closed on the story screen and are prepared when you open them. The app first looks for a ready summary in a shared store (Cloud Firestore) under a key derived from the story's address. If there is none, part of the story's text, its headline and the language asked for are sent to Google LLC's Gemini API. Your name, settings, reading history or a device identifier are never added.
- When the headline of one of the first stories in a list doesn't say what happened, a sentence the AI picked from the story may be shown instead. These stories are marked "AI" beside the outlet's name. The original headline is in the story's three-dot menu, under "AI selection · Original headline".
- Firebase App Check makes sure that only the real Gözet app reaches these services. On the iPhone, Apple's App Attest does the check instead of Play Integrity. Apple and Google see your connection details, including your IP address, and the result of the check.
- Turn summaries and headline selection off with the "AI summaries" switch in Settings > Look and reading.
- The other provisions on the use of Gemini, how Google handles the texts it receives and how summaries are stored are those in the Privacy Policy and in section 8 of the Terms of Use.

## 7. Listening

Stories are read aloud on your phone with the voice you choose, and the text isn't sent anywhere. Duru and Ekin are voices downloaded to your phone. The system voice is the iPhone's own. Downloaded voices are left out of device backup and are deleted with Gözet.

## 8. Terms about Apple

- The Terms of Use are between the User and the Developer. Apple is not a party and is not responsible for Gözet or its content.
- The licence is non-transferable and limited to using Gözet on Apple devices the User owns or controls, as the App Store Terms of Service allow.
- The Developer provides maintenance and support. Apple has no obligation to do so.
- The Developer, not Apple, answers claims about Gözet, including warranty, product liability, consumer, privacy and intellectual property claims. If Gözet fails to meet an applicable warranty, the User may notify Apple, and Apple may refund the price paid, if any.
- The User states that they are not in a country under a US government embargo and are not on a US government list of prohibited or restricted parties.
- Apple and its subsidiaries are third-party beneficiaries of the Terms of Use and may enforce them against the User.

These terms don't limit the User's rights under consumer law.
