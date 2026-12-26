"""Overview sheets of the real Android screens (android-hepsi-acik/koyu.png), five to a row on a beige page."""
import sys
from pathlib import Path
from PIL import Image

src, out = Path(sys.argv[1]), Path(sys.argv[2])
order = ['akis', 'menu', 'banaozel', 'satirmenu', 'kaynaklar', 'haber', 'aa', 'ara', 'ara-sonuc', 'kayitlar', 'ayarlar', 'kaymis', 'widget']
W, GAP, COLS = 500, 24, 5
for mode in ['acik', 'koyu']:
    shots = [Image.open(src / f'{n}-{mode}.png').convert('RGB') for n in order if (src / f'{n}-{mode}.png').exists()]
    shots = [s.resize((W, round(s.height * W / s.width))) for s in shots]
    h = max(s.height for s in shots); rows = (len(shots) + COLS - 1) // COLS
    sheet = Image.new('RGB', (COLS * W + (COLS + 1) * GAP, rows * h + (rows + 1) * GAP),
                      (232, 226, 214) if mode == 'acik' else (40, 42, 46))
    for i, s in enumerate(shots):
        sheet.paste(s, (GAP + (i % COLS) * (W + GAP), GAP + (i // COLS) * (h + GAP)))
    sheet.save(out / f'android-hepsi-{mode}.png', optimize=True)
