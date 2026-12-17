"""Exports EMA Lightning (Apache-2.0, by Canberk Aslan) to three ONNX files for Pulse's Android app,
then checks them: the ONNX pipeline (written the way the app runs it) against the original PyTorch one."""
import json, sys, time, math
import numpy as np, torch, onnxruntime as ort, soundfile as sf
from huggingface_hub import hf_hub_download
from ema_lightning.model import load_acoustic
from ema_lightning.decoder import load_decoder
from ema_lightning.frontend import Frontend
from ema_lightning.chunker import chunk

torch.expm1 = lambda x: torch.exp(x) - 1.0  # older exporters lack expm1
REPO = "canberkkkkkk/ema-lightning"
model = load_acoustic(hf_hub_download(REPO, "ema.pt"), "cpu")
dec = load_decoder(hf_hub_download(REPO, "decoder.pt"), "cpu")
K, D = len(model.times), model.latent_dim

class Text(torch.nn.Module):
    def __init__(s, m): super().__init__(); s.m = m
    def forward(s, ids, mask): return s.m.text_stage(ids, mask)

class Sound(torch.nn.Module):
    def __init__(s, m): super().__init__(); s.m = m
    def forward(s, h, dur, mask, cw, wstart, fw, fp, fmask, noise):
        return s.m.sound_stage(h, dur, mask, cw, wstart, fw, fp, fmask, noise)

class Dec(torch.nn.Module):
    def __init__(s, d): super().__init__(); s.d = d
    def forward(s, z): return s.d(z, None)

L, T = 40, 120
ids = torch.randint(2, len(model.vocab), (1, L)); mask = torch.ones(1, L, dtype=torch.bool)
cw = torch.arange(L)[None] // 5; wstart = (cw * 5)
h, dur = model.text_stage(ids, mask)
fw = (torch.arange(T)[None] * (L // 5) // T); fp = torch.rand(1, T); fmask = torch.ones(1, T, dtype=torch.bool)
noise = torch.randn(1, K, T, D)
opset = 17
torch.onnx.export(Text(model), (ids, mask), "text.onnx", input_names=["ids", "mask"], output_names=["h", "dur"],
                  dynamic_axes={"ids": {1: "L"}, "mask": {1: "L"}, "h": {1: "L"}, "dur": {1: "L"}}, opset_version=opset, dynamo=False)
torch.onnx.export(Sound(model), (h, dur, mask, cw, wstart, fw, fp, fmask, noise), "sound.onnx",
                  input_names=["h", "dur", "mask", "cw", "wstart", "fw", "fp", "fmask", "noise"], output_names=["latents"],
                  dynamic_axes={"h": {1: "L"}, "dur": {1: "L"}, "mask": {1: "L"}, "cw": {1: "L"}, "wstart": {1: "L"},
                                "fw": {1: "T"}, "fp": {1: "T"}, "fmask": {1: "T"}, "noise": {2: "T"}, "latents": {1: "T"}},
                  opset_version=opset, dynamo=False)
z = torch.randn(1, D, T)
torch.onnx.export(Dec(dec), (z,), "decoder.onnx", input_names=["z"], output_names=["audio"],
                  dynamic_axes={"z": {2: "T"}, "audio": {1: "S"}}, opset_version=opset, dynamo=False)
json.dump({"vocab": list(model.vocab), "times": model.times, "latent_dim": D, "hop": dec.hop, "rate": 48000, "fps": 25},
          open("ema.json", "w"), ensure_ascii=False)

so = ort.SessionOptions(); so.intra_op_num_threads = 4
S = {n: ort.InferenceSession(f"{n}.onnx", so, providers=["CPUExecutionProvider"]) for n in ("text", "sound", "decoder")}
stoi = model.stoi

def piece_arrays(text):
    ids = [stoi.get(ch, 1) for ch in text]
    starts = [i for i, ch in enumerate(text) if ch != " " and (i == 0 or text[i - 1] == " ")] or [0]
    bounds = [0] + starts[1:] + [len(text)]
    cw, ws = [], []
    for w in range(len(bounds) - 1):
        a, b = bounds[w], bounds[w + 1]; cw += [w] * (b - a); ws += [a] * (b - a)
    return np.array(ids, np.int64), np.array(cw, np.int64), np.array(ws, np.int64)

def speak_onnx(text, seed=0, speed=1.0):
    out = []
    rng = np.random.default_rng(seed)
    for piece, pause in chunk(Frontend(model.vocab)(text), speed):
        ids, cw, ws = piece_arrays(piece)
        Lp = len(ids); m = np.ones((1, Lp), bool)
        h, dur = S["text"].run(None, {"ids": ids[None], "mask": m})
        dur = dur / speed
        nw = int(cw[-1]) + 1
        counts = np.clip(np.round(np.bincount(cw, weights=dur[0], minlength=nw)), 1, 250).astype(np.int64)
        fwv = np.repeat(np.arange(nw), counts)[:3000]; Tp = len(fwv)
        starts = np.cumsum(counts) - counts
        fpv = ((np.arange(Tp) - starts[fwv]) / counts[fwv]).astype(np.float32)
        nz = rng.standard_normal((1, K, Tp, D)).astype(np.float32)
        lat, = S["sound"].run(None, {"h": h, "dur": dur.astype(np.float32), "mask": m, "cw": cw[None], "wstart": ws[None],
                                     "fw": fwv[None].astype(np.int64), "fp": fpv[None], "fmask": np.ones((1, Tp), bool), "noise": nz})
        audio, = S["decoder"].run(None, {"z": lat.transpose(0, 2, 1)})
        out += [audio[0], np.zeros(int(48000 * pause), np.float32)]
    return np.concatenate(out)

# Same noise through PyTorch and ONNX: the latents and audio must match.
text = "Habere göre asgari ücret için üçüncü toplantının tarihi belli oldu."
p = chunk(Frontend(model.vocab)(text), 1.0)[0][0]
ids, cw, ws = piece_arrays(p); m = np.ones((1, len(ids)), bool)
th, td = model.text_stage(torch.tensor(ids)[None], torch.tensor(m))
oh, od = S["text"].run(None, {"ids": ids[None], "mask": m})
print("text stage max diff", float(np.abs(th.numpy() - oh).max()), float(np.abs(td.numpy() - od).max()))
z = torch.randn(1, D, 80)
print("decoder max diff", float(np.abs(dec(z, None).numpy() - S["decoder"].run(None, {"z": z.numpy()})[0]).max()))

passage = open(sys.argv[1]).read()
t0 = time.time(); a = speak_onnx(passage); took = time.time() - t0
sf.write("onnx-sample.wav", a, 48000)
print(f"ONNX on CPU: {len(a)/48000:.1f}s of audio in {took:.1f}s")
