# Store art

Play and App Store screenshots with a headline, plus the Play feature graphic, made from the real app.

1. Run the "Store screenshots" workflow. It captures the debug build's invented sample stories (no real outlets, photos or people) and pushes PNGs to the `store-shots` branch.
2. `git clone -b store-shots --depth 1 https://github.com/egekarse/news-widget shots`
3. Play: `python3 render.py shots out --look krem` (1080 x 1920, 9:16). The other look is `--look obsidyen`.
4. App Store: `python3 render.py IPHONE_SHOTS out --size 1320x2868` with captures of the iPhone app named like the Android ones.
5. Feature graphic: `python3 feature.py shots/3-widget.png feature-1024x500.png`

Copy, order and the part of each screen shown are in `SLIDES` in render.py. `**word**` is drawn in Kiremit, `|` breaks the line.
Fonts: Inter Display Bold and Inter Medium (SIL OFL, https://rsms.me/inter/). Brand colours: Obsidyen #111317, Sıcak Krem #F4F1EA, Kiremit #EB4E2D.

Play rules checked 23 Dec 2026 (Play Console Help, "Add preview assets"): headline at most 20% of the image; no device frames; no ranking, price, "new", "free", "best" or download prompts; feature graphic not pure white, black or dark grey, key content away from the edges.
