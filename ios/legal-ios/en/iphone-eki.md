# Gözet iPhone Addendum

Version 1.0 · Draft · 25 December 2026

This Addendum explains how the Gözet Terms of Use, Privacy Policy and KVKK Information Notice apply to the iPhone version. Where they differ, this Addendum applies to the iPhone version. The Turkish text prevails.

## 1. Distribution

The iPhone version is distributed through the Apple App Store. For the iPhone version, "Google Play" and "Android" in those texts read as "App Store" and "iOS".

## 2. Features the iPhone version doesn't have

The iPhone version has no Gözet Account or sync, in-app suggestion form, downloaded voice models, ad-blocking lists, ads or subscription. The parts of the texts about these features don't apply to it.

## 3. Personal data

- Apart from the app integrity check in section 5, the iPhone version sends no personal data to the Developer. It has no analytics or tracking software.
- Settings and the summary language, followed and muted words, hidden and added outlets, saved stories, the outlet, category and word scores For you learned from what you read, your More and Less choices, the addresses of the stories you opened lately (up to 600), a history of the alerts sent with their headlines (up to 50), the last headlines shown in the widget, and the record of your age statement and acceptance stay on the device. If device backup is on, they may be part of your own backup with Apple.
- Article texts are kept on the device for offline reading: a saved story's text until you remove it, and other stories you open for about three days. Texts past that time are deleted the next time Gözet opens. These texts are left out of device backup.
- You can delete saved stories, words and outlets one by one in the app. Delete what For you learned, your More and Less choices and the list of opened stories in Settings > About and privacy > Clear reading history, where learning can also be turned off. Delete the alert history on the Notifications page. Delete the rest by removing Gözet from the device.
- If you email the Developer, your message is processed as the Privacy Policy describes.

## 4. Services the device connects to directly

News doesn't pass through a server of the Developer. The service you connect to receives your IP address and standard connection details:

- Google News (Google LLC): headline lists and resolving story links. The topics you choose, the words you follow and what you search for on the Search screen are sent as search terms. Gözet keeps no search history. Followed words are also searched in the background while breaking news alerts are on, so we suggest not searching for or following words that reveal something sensitive about you, such as your health.
- Outlets' sites: headline lists, pictures and article text. When you add an outlet, the app connects to the site you typed; if the site offers no feed, its domain is searched on Google News.
- Google (Google LLC): the outlet's icon shown beside a story. Only the outlet's domain is sent.

Pages opened with the site button in a story are shown in Apple's Safari view. Gözet can't see what you do there.

## 5. AI Summaries

- AI Summaries stay closed on the story screen and are prepared when you open them. The app first looks for a ready summary in a shared store (Cloud Firestore) under a key derived from the story's address. If there is none, part of the story's text, its headline and the language asked for are sent to Google LLC's Gemini API. Your name, settings, reading history or a device identifier are never added.
- When the headline of one of the first stories in a list doesn't say what happened, a sentence the AI picked from the story may be shown instead. These stories are marked "AI" beside the outlet's name. The original headline is in the story's three-dot menu, under "AI selection · Original headline".
- Firebase App Check makes sure that only the real Gözet app reaches these services. On the iPhone, Apple's App Attest does the check instead of Play Integrity. Apple and Google see your connection details, including your IP address, and the result of the check.
- Turn summaries and headline selection off with the "AI summaries" switch in Settings > Open stories in.
- The other provisions on the use of Gemini, how Google handles the texts it receives and how summaries are stored are those in the Privacy Policy and in section 8 of the Terms of Use.

## 6. Listening

Stories are read aloud with the iPhone's own voice, on the device.

## 7. Terms about Apple

- The Terms of Use are between the User and the Developer. Apple is not a party and is not responsible for Gözet or its content.
- The licence is non-transferable and limited to using Gözet on Apple devices the User owns or controls, as the App Store Terms of Service allow.
- The Developer provides maintenance and support. Apple has no obligation to do so.
- The Developer, not Apple, answers claims about Gözet, including warranty, product liability, consumer, privacy and intellectual property claims. If Gözet fails to meet an applicable warranty, the User may notify Apple, and Apple may refund the price paid, if any.
- The User states that they are not in a country under a US government embargo and are not on a US government list of prohibited or restricted parties.
- Apple and its subsidiaries are third-party beneficiaries of the Terms of Use and may enforce them against the User.

These terms don't limit the User's rights under consumer law.
