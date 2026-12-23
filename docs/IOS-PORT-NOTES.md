# Android changes the iOS port should mirror

Changes made on `main` for Android that the iPhone version (branch `ios/gozet`) should copy. Newest first.

## 23 December 2026

- **Story grouping (Gündem, breaking news):** `Breaking.cluster` used to compare a new headline only with the first headline of each story, so rewordings ("öldü", "hayatını kaybetti", "yaşamını yitirdi") split one story into several. Now a headline joins a story when it is similar to any headline already in it, as long as it still shares two real words with the story's first headline (`Breaking.joins`). The many ways outlets report a death in TR, EN, ES, DE, FR, IT, NL and SV become one term `act:death`, and the phrase's own words are dropped so two different people's deaths don't look alike. "yaşında" no longer counts as a shared detail. Tests: `StoryClusterTest`.
- **AI summary reveal:** the summary's typing animation plays once per story; scrolling away and back shows the finished text (`StreamingSummary` keeps its state with the list item).
- **Google News pages are never a story:** the reader never reads a news.google.com page as the story. Same-story Google links are decoded to the outlet's address first and skipped if that fails (`ArticleText.isStoryPage`).
- **Merlin'in Kazanı:** its pages are filled in the browser. Read `https://www.merlininkazani.com/api/article/{id}?includeBody=true` (`body` is a list of HTML strings, `bodyAvailable` must be true), the same address the outlet's own page uses (`ArticleText.siteApi`).
- **PressReader removed:** when the text can't be shown, offer to open the story on the outlet's own site instead.
