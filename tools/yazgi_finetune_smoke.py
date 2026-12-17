"""yazgı-tts-1 kendi sesinle eğitim: kısa deneme (smoke test).

Ne yapar: yazgı'yı GPU'ya yükler, eğitim verisi olarak birkaç kısa klip kullanır (kayitlar/ klasöründe .wav + aynı adlı
.txt varsa onları, yoksa yazgı'nın kendi sesiyle ürettiği 24 klibi), birkaç eğitim adımı çalıştırır ve en yüksek VRAM,
adım süresi ve 1-3 saatlik kayıtla tam eğitimin yaklaşık süresini yazar. Önce/sonra birer örnek ses kaydeder.

Kullanım:  python yazgi_finetune_smoke.py            (GPU, 40 adım)
           python yazgi_finetune_smoke.py --cpu-test (GPU'suz kısa kontrol)
Hiçbir şeyi yüklemez veya göndermez; çıktılar bu klasördeki cikti/ altına yazılır.
"""

import argparse, glob, os, random, sys, time

import numpy as np
import soundfile as sf
import torch

p = argparse.ArgumentParser()
p.add_argument("--steps", type=int, default=40)
p.add_argument("--batch", type=int, default=8)
p.add_argument("--lr", type=float, default=2e-5)
p.add_argument("--cpu-test", action="store_true")
args = p.parse_args()
if args.cpu_test:
    args.steps, args.batch = 3, 2

dev = "cpu" if args.cpu_test else "cuda"
if dev == "cuda":
    if not torch.cuda.is_available():
        sys.exit("CUDA görünmüyor. PyTorch'u cu128 ile kurduğundan emin ol (adım 3).")
    cap = torch.cuda.get_device_capability()
    print(f"GPU: {torch.cuda.get_device_name()} (sm_{cap[0]}{cap[1]}), {torch.cuda.get_device_properties(0).total_memory / 2**30:.1f} GB, "
          f"PyTorch {torch.__version__}, CUDA {torch.version.cuda}")
    if cap[0] >= 12 and tuple(int(x) for x in (torch.version.cuda or "0.0").split(".")[:2]) < (12, 8):
        sys.exit("RTX 50 serisi için CUDA 12.8+ ile derlenmiş PyTorch gerekir: pip install torch torchaudio --index-url https://download.pytorch.org/whl/cu128")

# Windows'ta SpeechBrain modeli kısayol (symlink) yerine kopya olarak insin: yönetici izni gerekmesin.
try:
    import torchaudio
    if not hasattr(torchaudio, "list_audio_backends"):          # newer torchaudio; SpeechBrain 1.0.3 still asks
        torchaudio.list_audio_backends = lambda: ["soundfile"]
    from speechbrain.inference.speaker import EncoderClassifier
    from speechbrain.utils.fetching import LocalStrategy
    _orig = EncoderClassifier.from_hparams.__func__
    EncoderClassifier.from_hparams = classmethod(lambda cls, *a, **k: _orig(cls, *a, **{"local_strategy": LocalStrategy.COPY, "savedir": "cikti/spk_model", **k}))
except Exception as e:
    print("SpeechBrain yüklenemedi:", e); raise

from yazgi_tts import YazgiTTS, RATE
from yazgi_tts.api import _speaker_model
from yazgi_tts.frontend import normalize
from yazgi_tts.text import encode

os.makedirs("cikti", exist_ok=True)
t0 = time.time()
tts = YazgiTTS(device=dev)
print(f"yazgı yüklendi ({time.time() - t0:.0f} sn)")

SENTENCES = [
    "Günaydın, bugün hava parçalı bulutlu ve serin olacak.", "Merkez Bankası faiz kararını öğleden sonra açıklayacak.",
    "İstanbul'da trafik sabah saatlerinde yoğun seyrediyor.", "Yeni sezon programı önümüzdeki hafta başlıyor.",
    "Toplantı saat on dörtte, ikinci katta yapılacak.", "Kargonuz yarın öğlene kadar teslim edilecek.",
    "Bu akşam maç saat yirmi bir kırk beşte başlıyor.", "Uçuşunuz yirmi dakika rötarlı kalkacak.",
    "Asgari ücret görüşmelerinde üçüncü toplantı yapıldı.", "Hafta sonu sahil kesimlerinde yağmur bekleniyor.",
    "Belediye yeni metro hattının açılış tarihini duyurdu.", "Borsa güne yükselişle başladı.",
    "Yarın sabah erken kalkmamız gerekiyor.", "Kütüphane cumartesi günleri de açık olacak.",
    "Kahvenizi sütlü mü alırsınız, sade mi?", "Bu hafta okuduğum en ilginç haber buydu.",
    "Sınav sonuçları önümüzdeki ay açıklanacak.", "Doğal gaz fiyatlarında yeni bir düzenleme yapıldı.",
    "Konser biletleri birkaç dakika içinde tükendi.", "Takım kampa yarın Antalya'da başlıyor.",
    "Yeni telefon modeli bu ay satışa çıkıyor.", "Köprü bakım çalışması nedeniyle gece kapalı olacak.",
    "Festival bu yıl üç gün sürecek.", "Haber bültenimizin sonuna geldik, iyi günler dileriz.",
]

# 1) Veri: kendi kayıtların varsa onlar, yoksa yazgı'nın ürettiği klipler.
clips = []
for w in sorted(glob.glob("kayitlar/*.wav")):
    txt = w[:-4] + ".txt"
    if os.path.exists(txt):
        a, sr = sf.read(w, dtype="float32")
        a = a.mean(1) if a.ndim > 1 else a
        if sr != RATE:
            import soxr; a = soxr.resample(a, sr, RATE)
        clips.append((a, open(txt, encoding="utf-8").read().strip()))
if clips:
    print(f"kayitlar/ klasöründen {len(clips)} klip, toplam {sum(len(a) for a, _ in clips) / RATE / 60:.1f} dk")
else:
    n = 6 if args.cpu_test else len(SENTENCES)
    print(f"Kayıt yok; yazgı'nın male-01 sesiyle {n} deneme klibi üretiliyor…")
    for s in SENTENCES[:n]:
        clips.append((tts.say(s, voice="male-01", seed=0), s))

# 2) Ön işlem: ses -> codec kodları [T, 16], metin -> karakter kimlikleri.
items = []
with torch.no_grad():
    for a, s in clips:
        a = a[: len(a) // 1920 * 1920]
        if len(a) < 1920 * 10:
            continue
        codes = tts.codec.encode(torch.from_numpy(a)[None].to(dev))[0].T.long()      # [T, 16]
        ids = encode(normalize(s))
        if ids:
            items.append((torch.tensor(ids), codes))
audio_sec = sum(c.shape[0] for _, c in items) * 0.08
print(f"{len(items)} klip hazır, {audio_sec:.0f} sn ses")

# 3) Ses kimliği: yazgı'nın kopyalama yolu (ilk klipten referans kodları + konuşmacı gömmesi).
ref_codes, spk = tts.clone(clips[0][0], RATE)
spk = torch.nn.functional.normalize(spk, dim=0)
sf.write("cikti/once.wav", tts.say(SENTENCES[0], voice=(ref_codes, spk), seed=1), RATE)

# 4) Eğitim adımları (bf16 karışık hassasiyet, tüm model).
model = tts.model
model.train()
opt = torch.optim.AdamW(model.parameters(), lr=args.lr, weight_decay=0.01)
amp = torch.autocast(device_type="cuda", dtype=torch.bfloat16) if dev == "cuda" else torch.autocast("cpu", enabled=False)
if dev == "cuda":
    torch.cuda.reset_peak_memory_stats()
times, step_frames = [], []
for step in range(args.steps):
    batch = random.sample(items, min(args.batch, len(items)))
    b = len(batch)
    L = max(len(t) for t, _ in batch); T = max(c.shape[0] for _, c in batch)
    text = torch.zeros(b, L, dtype=torch.long); codes = torch.zeros(b, T, 16, dtype=torch.long)
    for i, (t, c) in enumerate(batch):
        text[i, :len(t)] = t; codes[i, :c.shape[0]] = c.cpu()
    text_len = torch.tensor([len(t) for t, _ in batch]); frames = torch.tensor([c.shape[0] for _, c in batch])
    ref = ref_codes[None].expand(b, -1, -1).to(dev); ref_valid = torch.ones(b, ref.shape[1], dtype=torch.bool, device=dev)
    if dev == "cuda":
        torch.cuda.synchronize()
    s0 = time.time()
    with amp:
        l1, l2 = model(text.to(dev), text_len.to(dev), ref, ref_valid, codes.to(dev), frames.to(dev),
                       spk=spk[None].expand(b, -1) if model.cfg.spk_dim else None,
                       ref_keep=torch.zeros(b, dtype=torch.bool, device=dev))
        loss = l1 + l2
    opt.zero_grad(set_to_none=True)
    loss.backward()
    torch.nn.utils.clip_grad_norm_(model.parameters(), 1.0)
    opt.step()
    if dev == "cuda":
        torch.cuda.synchronize()
    times.append(time.time() - s0); step_frames.append(int(frames.sum()))
    if step % 5 == 0 or step == args.steps - 1:
        print(f"adım {step + 1}/{args.steps}: kayıp {l1.item():.3f} + {l2.item():.3f}, {times[-1]:.2f} sn")
model.eval()

# 5) Sonuçlar.
sf.write("cikti/sonra.wav", tts.say(SENTENCES[0], voice=(ref_codes, spk), seed=1), RATE)
skip = 2 if len(times) > 4 else 0          # the first steps include warm-up
warm = times[skip:]
per_frame = sum(warm) / max(1, sum(step_frames[skip:]))
print("\n===== SONUÇ =====")
if dev == "cuda":
    print(f"En yüksek VRAM: {torch.cuda.max_memory_allocated() / 2**30:.2f} GB (toplu {args.batch})")
print(f"Adım süresi: ortalama {sum(warm) / len(warm):.2f} sn")
for hours in (1, 3):
    total_frames = hours * 3600 / 0.08
    epochs = 8
    sec = per_frame * total_frames * epochs
    print(f"{hours} saat kayıt, {epochs} tur: yaklaşık {sec / 60:.0f} dk eğitim")
print("Örnekler: cikti/once.wav ve cikti/sonra.wav (bu denemede ses değişmez; sadece hattın çalıştığını gösterir).")
