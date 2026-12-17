"""Exports yazgı-tts-1 (Apache-2.0, Erkam Kavak) to ONNX for Pulse's Android app. Modified from the original: the
model is split into prefill / step / head / decoder graphs, sampling uses Gumbel noise passed in from the app, and the
inverse STFT's overlap-add runs in the app. Then checks each graph against PyTorch and times the whole pipeline."""
import json, os, sys, time, glob
import numpy as np, torch, torch.nn.functional as F, onnxruntime as ort, soundfile as sf
from huggingface_hub import snapshot_download
from yazgi_tts import YazgiTTS
from yazgi_tts.model import rope
from yazgi_tts.text import encode, CHARS, SEP
from yazgi_tts.frontend import normalize, chunks
from yazgi_tts.synth import silence, pause_after

root = snapshot_download("erkamk/yazgi-tts-1", allow_patterns=["config.json", "model.pt", "codec.pt", "voices/*"])
tts = YazgiTTS(root, device="cpu")
m, codec = tts.model.float().eval().requires_grad_(False), tts.codec.float().eval().requires_grad_(False)
cfg = m.cfg
L_ = len(m.talker.blocks); H = cfg.heads; D = cfg.dim // cfg.heads
os.makedirs("out/voices", exist_ok=True)

def qkv_of(block, x, positions):
    b, t, c = x.shape
    q, k, v = block.qkv(block.n1(x)).view(b, t, 3, block.heads, c // block.heads).permute(2, 0, 3, 1, 4)
    return rope(q, positions[:, None]), rope(k, positions[:, None]), v

def finish(block, x, y):
    b, h, t, d = y.shape
    x = x + block.out(y.transpose(1, 2).reshape(b, t, h * d))
    gate, value = block.up(block.n2(x)).chunk(2, dim=-1)
    return x + block.down(F.silu(gate) * value)

class W(torch.nn.Module):
    # Holding the models as submodules makes their weights ONNX initializers (shared, quantisable), not constants.
    def __init__(self):
        super().__init__()
        self.m, self.codec = m, codec

class Prefill(W):
    def forward(self, tokens, voice):
        x = torch.cat([voice, m.text(torch.cat([tokens, torch.full((1, 1), SEP, dtype=torch.long)], 1)), m.bos[None, None]], 1)
        t = x.shape[1]
        positions = torch.arange(t)[None]
        mask = torch.ones(t, t, dtype=torch.bool).tril()
        ks, vs = [], []
        for block in m.talker.blocks:
            q, k, v = qkv_of(block, x, positions)
            x = finish(block, x, F.scaled_dot_product_attention(q, k, v, attn_mask=mask))
            ks.append(k); vs.append(v)
        return m.talker.norm(x)[:, -1], torch.stack(ks), torch.stack(vs)

def step_block(block, x, pos, kc, vc, keys):
    q, k, v = qkv_of(block, x, pos)
    K, V = torch.cat([kc, k], 2), torch.cat([vc, v], 2)
    mask = torch.cat([keys, torch.ones(1, 1, 1, 1, dtype=torch.bool)], -1)
    return finish(block, x, F.scaled_dot_product_attention(q, K, V, attn_mask=mask)), k, v

class Step(W):
    def forward(self, prev, pos, kc, vc, keys):
        x = m.frame(prev)[:, None]
        ks, vs = [], []
        for i, block in enumerate(m.talker.blocks):
            x, k, v = step_block(block, x, pos, kc[i], vc[i], keys)
            ks.append(k); vs.append(v)
        return m.talker.norm(x)[:, -1], torch.stack(ks), torch.stack(vs)

class Head(W):
    def forward(self, h, g1, g2):
        logits = m.first(h) / 0.8
        cutoff = logits.topk(50, -1).values[..., -1:]
        logits = logits.masked_fill(logits < cutoff, float("-inf"))
        first = (logits + g1).argmax(-1)
        stop = first == m.eos
        f = first.clamp(max=cfg.codebook - 1)
        pk = [None] * len(m.predictor.blocks); pv = [None] * len(m.predictor.blocks)

        def pstep(x, j):
            pos = torch.full((1, 1), j, dtype=torch.long)
            for i, block in enumerate(m.predictor.blocks):
                q, k, v = qkv_of(block, x, pos)
                pk[i] = k if pk[i] is None else torch.cat([pk[i], k], 2)
                pv[i] = v if pv[i] is None else torch.cat([pv[i], v], 2)
                x = finish(block, x, F.scaled_dot_product_attention(q, pk[i], pv[i]))
            return m.predictor.norm(x)[:, -1]

        pstep(m.handoff(h)[:, None], 0)
        codes = [f]
        for j, head in enumerate(m.heads):
            out = pstep(m.pred_embed(codes[-1][:, None], level0=j)[:, None], j + 1)
            codes.append((head(out) / 0.3 + g2[j]).argmax(-1))
        return torch.stack(codes, -1), stop

N_FFT, HOP = 960, 240
n = torch.arange(N_FFT).float(); k = torch.arange(N_FFT // 2 + 1).float()
ang = 2 * torch.pi * k[:, None] * n[None] / N_FFT
w = torch.full((N_FFT // 2 + 1, 1), 2.0); w[0] = 1; w[-1] = 1
COS, SIN = (w * torch.cos(ang) / N_FFT), (w * torch.sin(ang) / N_FFT)       # [bins, N]
WIN = torch.hann_window(N_FFT)

class Dec(W):
    def forward(self, codes):
        d = codec.decoder
        x = d.convnext(d.up(d.transformer(d.inp(codec.quantizer.decode(codes)))))
        mag, phase = d.head(d.norm(x.transpose(1, 2))).float().transpose(1, 2).chunk(2, dim=1)
        a = mag.clamp(max=12).exp()
        re, im = a * torch.cos(phase), a * torch.sin(phase)                     # [1, bins, F]
        frames = torch.einsum("bkf,kn->bnf", re, COS) - torch.einsum("bkf,kn->bnf", im, SIN)
        return frames * WIN[None, :, None]                                       # [1, N, F]

def ola(frames):
    f = frames.shape[-1]; length = (f - 1) * HOP + N_FFT
    y = np.zeros(length, np.float32); env = np.zeros(length, np.float32); w2 = WIN.numpy() ** 2
    for i in range(f):
        y[i * HOP:i * HOP + N_FFT] += frames[0, :, i]; env[i * HOP:i * HOP + N_FFT] += w2
    pad = (N_FFT - HOP) // 2
    return (y / np.maximum(env, 1e-8))[pad:pad + f * HOP]

with torch.no_grad():
    voices = {}
    for name, (codes_, spk) in tts.voices.items():
        v = m.voice(codes_[None], torch.ones(1, codes_.shape[0], dtype=torch.bool))
        if cfg.spk_dim:
            v = v + m.spk(spk[None]).view(v.shape)
        voices[name] = v
        v.numpy().astype("<f4").tofile(f"out/voices/{name}.bin")
    toks = torch.tensor([encode("merhaba bu bir deneme.")])
    vo = voices["female-04"]
    S = 64
    torch.onnx.export(Prefill(), (toks, vo), "out/prefill.onnx", input_names=["tokens", "voice"], output_names=["h", "k", "v"],
                      dynamic_axes={"tokens": {1: "L"}, "k": {3: "P"}, "v": {3: "P"}}, opset_version=17, dynamo=False)
    kc = torch.zeros(L_, 1, H, S, D); vc = torch.zeros_like(kc); keys = torch.zeros(1, 1, 1, S, dtype=torch.bool); keys[..., :10] = True
    prev = torch.randint(0, 2048, (1, 16)); pos = torch.tensor([[10]])
    torch.onnx.export(Step(), (prev, pos, kc, vc, keys), "out/step.onnx", input_names=["prev", "pos", "kc", "vc", "keys"],
                      output_names=["h", "kn", "vn"], dynamic_axes={"kc": {3: "S"}, "vc": {3: "S"}, "keys": {3: "S"}}, opset_version=17, dynamo=False)
    h0 = torch.randn(1, cfg.dim); g1 = torch.zeros(1, cfg.codebook + 1); g2 = torch.zeros(15, cfg.codebook)
    torch.onnx.export(Head(), (h0, g1, g2), "out/head.onnx", input_names=["h", "g1", "g2"], output_names=["frame", "stop"], opset_version=17, dynamo=False)
    cd = torch.randint(0, 2048, (1, 16, 30))
    torch.onnx.export(Dec(), (cd,), "out/decoder.onnx", input_names=["codes"], output_names=["frames"],
                      dynamic_axes={"codes": {2: "T"}, "frames": {2: "F"}}, opset_version=17, dynamo=False)

    so = ort.SessionOptions(); so.intra_op_num_threads = 4
    S_ = {nm: ort.InferenceSession(f"out/{nm}.onnx", so, providers=["CPUExecutionProvider"]) for nm in ("prefill", "step", "head", "decoder")}
    # checks against PyTorch
    print("prefill diff", float(np.abs(Prefill()(toks, vo)[0].numpy() - S_["prefill"].run(None, {"tokens": toks.numpy(), "voice": vo.numpy()})[0]).max()))
    a = Step()(prev, pos, kc, vc, keys)[0].numpy()
    b = S_["step"].run(None, {"prev": prev.numpy(), "pos": pos.numpy(), "kc": kc.numpy(), "vc": vc.numpy(), "keys": keys.numpy()})[0]
    print("step diff", float(np.abs(a - b).max()))
    gg1 = -np.log(-np.log(np.random.rand(1, cfg.codebook + 1).astype(np.float32).clip(1e-10, 1)))
    gg2 = -np.log(-np.log(np.random.rand(15, cfg.codebook).astype(np.float32).clip(1e-10, 1)))
    fa = Head()(h0, torch.from_numpy(gg1), torch.from_numpy(gg2))[0].numpy()
    fb = S_["head"].run(None, {"h": h0.numpy(), "g1": gg1, "g2": gg2})[0]
    print("head same codes", float((fa == fb).mean()))
    ref_audio = codec.decode(cd)[0].numpy()
    our = ola(S_["decoder"].run(None, {"codes": cd.numpy()})[0])
    print("decoder diff", float(np.abs(ref_audio[:len(our)] - our).max()), len(ref_audio), len(our))
    sil = silence(codec, 1.0, "cpu")[0].tolist()

json.dump({"chars": CHARS, "sep": SEP, "silence": sil, "rate": 24000, "frame": 1920, "eos": cfg.codebook, "levels": 16,
           "layers": L_, "heads": H, "head_dim": D, "dim": cfg.dim, "voices": sorted(voices)}, open("out/yazgi.json", "w"), ensure_ascii=False)

def speak(text, voice, sess, seed=0):
    rng = np.random.default_rng(seed)
    gum = lambda shape: (-np.log(-np.log(rng.random(shape, dtype=np.float32).clip(1e-10, 1)))).astype(np.float32)
    joined = []
    SL = 1024
    for chunk in chunks(normalize(text)):
        ids = np.array([encode(chunk)], np.int64)
        if ids.size == 0: continue
        h, K, V = sess["prefill"].run(None, {"tokens": ids, "voice": voices[voice].numpy()})
        P = K.shape[3]
        kc = np.zeros((L_, 1, H, SL, D), np.float32); vc = np.zeros_like(kc); keys = np.zeros((1, 1, 1, SL), bool)
        kc[:, :, :, :P] = K; vc[:, :, :, :P] = V; keys[..., :P] = True
        frame, stop = sess["head"].run(None, {"h": h, "g1": gum((1, 2049)), "g2": gum((15, 2048))})
        if stop[0]: continue
        frames = [frame]; pos = P
        for _ in range(min(40 + 2 * ids.shape[1], SL - P - 1)):
            h, kn, vn = sess["step"].run(None, {"prev": frame, "pos": np.array([[pos]], np.int64), "kc": kc, "vc": vc, "keys": keys})
            kc[:, :, :, pos] = kn[:, :, :, 0]; vc[:, :, :, pos] = vn[:, :, :, 0]; keys[..., pos] = True; pos += 1
            frame, stop = sess["head"].run(None, {"h": h, "g1": gum((1, 2049)), "g2": gum((15, 2048))})
            if stop[0]: break
            frames.append(frame)
        joined += [np.concatenate(frames, 0), np.array([sil] * max(1, round(pause_after(chunk) * 12.5)), np.int64)]
    codes = np.concatenate(joined[:-1], 0).T[None]
    audio = ola(sess["decoder"].run(None, {"codes": codes})[0])
    nf = min(240, len(audio) // 2); audio[:nf] *= np.linspace(0, 1, nf); nl = min(720, len(audio) // 2); audio[-nl:] *= np.linspace(1, 0, nl)
    return audio

passage = open(sys.argv[1]).read()
t0 = time.time(); a = speak(passage, "female-04", S_); took = time.time() - t0
sf.write("out/sample-fp32.wav", a, 24000); print(f"ONNX fp32: {len(a)/24000:.1f}s of audio in {took:.1f}s")

from onnxruntime.quantization import quantize_dynamic, QuantType
for nm in ("prefill", "step", "head", "decoder"):
    quantize_dynamic(f"out/{nm}.onnx", f"out/{nm}-int8.onnx", weight_type=QuantType.QInt8, op_types_to_quantize=["MatMul", "Gemm"] + (["Conv"] if nm == "decoder" else []))
Q = {nm: ort.InferenceSession(f"out/{nm}-int8.onnx", so, providers=["CPUExecutionProvider"]) for nm in ("prefill", "step", "head", "decoder")}
t0 = time.time(); a = speak(passage, "female-04", Q); took = time.time() - t0
sf.write("out/sample-int8.wav", a, 24000); print(f"ONNX int8: {len(a)/24000:.1f}s of audio in {took:.1f}s")
Qd = dict(Q); Qd["decoder"] = S_["decoder"]
t0 = time.time(); a = speak(passage, "female-04", Qd); took = time.time() - t0
sf.write("out/sample-int8-fp32dec.wav", a, 24000); print(f"ONNX int8, fp32 decoder: {len(a)/24000:.1f}s of audio in {took:.1f}s")
t0 = time.time(); ref = tts.say(passage, voice="female-04", seed=0); print(f"PyTorch original: {len(ref)/24000:.1f}s in {time.time()-t0:.1f}s")
sf.write("out/sample-original.wav", ref, 24000)
for f in sorted(glob.glob("out/*.onnx")): print(f, os.path.getsize(f) // 1_000_000, "MB")
