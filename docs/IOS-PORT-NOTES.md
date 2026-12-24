# Android changes the iOS port should mirror

Changes made on `main` for Android that the iPhone version (branch `ios/gozet`) should copy. Newest first.

## 23 December 2026

- **Voice downloads:** each natural voice has its own download with progress, a check mark when ready, and its exact size (Duru 150 MB, Ekin 35 MB). Off Wi-Fi the app asks before using mobile data and offers to wait for Wi-Fi. Choosing Duru no longer also downloads Ekin. A voice that is only selected (the default, or a new install) is not downloaded by itself; one the person downloaded before comes back on Wi-Fi if its files are gone. While the selected voice is missing or downloading, the player says the phone's voice is reading and why (`VoicePacks`).
- **Onboarding:** a fourth step for theme and listening voice, with the same download controls. It can be skipped.
- **Settings:** theme moved to Appearance. The account sits at the top of Settings (name and last sync, or a sign-in prompt) instead of in its own category; sign-out and account deletion stay on the account page. Agreement links show only where an account is created (email sign-up and Google's first sign-in), no longer on the sign-in landing or the signed-in page. Applies to iOS only if it gets accounts.
- **Sign-in wait (accounts only):** a wrong password counts toward 5 tries a minute; after that, a wait until the oldest try is a minute old. A correct password never shows a wait. Confirmation and reset mails keep their 30-second wait.

- **Story grouping (Gündem, breaking news):** `Breaking.cluster` used to compare a new headline only with the first headline of each story, so rewordings ("öldü", "hayatını kaybetti", "yaşamını yitirdi") split one story into several. Now a headline joins a story when it is similar to any headline already in it, as long as it still shares two real words with the story's first headline (`Breaking.joins`). The many ways outlets report a death in TR, EN, ES, DE, FR, IT, NL and SV become one term `act:death`, and the phrase's own words are dropped so two different people's deaths don't look alike. "yaşında" no longer counts as a shared detail. Tests: `StoryClusterTest`.
- **AI summary reveal:** the summary's typing animation plays once per story; scrolling away and back shows the finished text (`StreamingSummary` keeps its state with the list item).
- **Google News pages are never a story:** the reader never reads a news.google.com page as the story. Same-story Google links are decoded to the outlet's address first and skipped if that fails (`ArticleText.isStoryPage`).
- **Merlin'in Kazanı:** its pages are filled in the browser. Read `https://www.merlininkazani.com/api/article/{id}?includeBody=true` (`body` is a list of HTML strings, `bodyAvailable` must be true), the same address the outlet's own page uses (`ArticleText.siteApi`).
- **PressReader removed:** when the text can't be shown, offer to open the story on the outlet's own site instead.

## Dec 23: followed words, duplicate pictures, widget repeats
- Followed words (alertWords): the followed-words screen and alerts for followed stories skip the category filter. Muted sources and muted words still hide them. Android: `AppSettings.allows`, `showsStory`, `FeedView(followed = true)`.
- Reader pictures: one picture per image even when the page carries it in several sizes. Key = host + path without size folders (`w_600`, `1200x800`, `thumbs`…) + file name without size suffixes (`-300x200`, `@2x`, `-scaled`) and without query. Android: `ArticleText.imageKey`, `withLead`.
- Widget: gathers three times the headline count, then keeps the first headline of each story (`Feeds.onePerStory`, same clustering as the feed).

## Dec 24: Günün Özeti picks and official announcements (branch fix/digest-selection)
- Digest and Öne çıkanlar: no line in another language than the edition's (`Gundem.foreign`: two or more English function words and no Turkish ones). iOS already drops English titles in Feeds.swift.
- Teasers count as vague: a clause starting with "İşte", "tek tek açıkladı/anlattı/sıraladı", "kimsenin bilmediği", "bilinmeyen detay". iOS `Gundem.vague` still has only "işte (o|detaylar)".
- Three different subjects: a line that shares two or more key words with a picked line is skipped, unless each names places or people the other doesn't (Van and İzmir earthquakes). iOS takes the top three Gündem stories with no such check.
- A story is new since the last digest by when it first appeared, not by a later reprint.
- Breaking: an announcement by MSB, Dışişleri, Cumhurbaşkanlığı, İletişim Başkanlığı or Genelkurmay ("açıkladı", "duyurdu", "açıklama", or a colon after the name) alerts once three outlets carry it within 30 minutes, without Google's front page. Weekly-briefing words (etkisiz, terörist, haftalık, gözaltı…) don't count. Long or labelled headlines count toward the three. iOS has no such rule.
- Widget: English headlines dropped in the Türkiye widget.
