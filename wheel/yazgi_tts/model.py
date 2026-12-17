"""A small Turkish TTS on our codec: text + a voice reference -> 12.5 Hz frames of 16 FSQ codes.

Talker: a causal transformer over [voice tokens | text | separator | frames]. At each frame position it predicts that
frame's first code level (or end of speech) and hands its state to the code predictor, a small causal transformer over
the frame's levels that predicts levels 2-16 one after another. Each FSQ code is 4 digits (8x8x8x4), so a frame is
embedded as a sum of small per-level digit tables instead of sixteen 2048-row tables.
"""

from dataclasses import dataclass

import torch
import torch.nn.functional as F
from torch import nn

from .text import VOCAB


@dataclass
class TTSConfig:
    dim: int = 512
    layers: int = 12
    heads: int = 8
    pred_dim: int = 256
    pred_layers: int = 4
    pred_heads: int = 4
    voice_dim: int = 256
    voice_layers: int = 2
    voice_tokens: int = 4
    levels: int = 16
    codebook: int = 2048
    fsq: tuple = (8, 8, 8, 4)
    vocab: int = VOCAB
    spk_dim: int = 0                # >0: a pretrained speaker embedding is added to the voice tokens


def rope(x, positions):
    half = x.shape[-1] // 2
    freqs = 10000 ** (-torch.arange(half, device=x.device, dtype=torch.float32) / half)
    angles = positions[..., None].float() * freqs
    cos, sin = angles.cos().to(x.dtype), angles.sin().to(x.dtype)
    a, b = x[..., :half], x[..., half:]
    return torch.cat([a * cos - b * sin, a * sin + b * cos], dim=-1)


class Block(nn.Module):
    """Pre-norm transformer layer with RoPE and SwiGLU; `cache` holds keys/values for step-by-step generation."""

    def __init__(self, dim, heads, mult=3):
        super().__init__()
        self.heads = heads
        self.n1, self.n2 = nn.LayerNorm(dim), nn.LayerNorm(dim)
        self.qkv = nn.Linear(dim, 3 * dim, bias=False)
        self.out = nn.Linear(dim, dim, bias=False)
        self.up = nn.Linear(dim, 2 * mult * dim, bias=False)
        self.down = nn.Linear(mult * dim, dim, bias=False)

    def forward(self, x, positions, mask=None, causal=True, cache=None):
        b, t, c = x.shape
        q, k, v = self.qkv(self.n1(x)).view(b, t, 3, self.heads, c // self.heads).permute(2, 0, 3, 1, 4)
        q, k = rope(q, positions[:, None]), rope(k, positions[:, None])
        if cache is not None:
            if "k" in cache:
                k, v = torch.cat([cache["k"], k], 2), torch.cat([cache["v"], v], 2)
            cache["k"], cache["v"] = k, v
        if mask is None:
            y = F.scaled_dot_product_attention(q, k, v, is_causal=causal and t > 1)
        else:
            y = F.scaled_dot_product_attention(q, k, v, attn_mask=mask)
        x = x + self.out(y.transpose(1, 2).reshape(b, t, c))
        gate, value = self.up(self.n2(x)).chunk(2, dim=-1)
        return x + self.down(F.silu(gate) * value)


class Stack(nn.Module):
    def __init__(self, dim, layers, heads):
        super().__init__()
        self.blocks = nn.ModuleList(Block(dim, heads) for _ in range(layers))
        self.norm = nn.LayerNorm(dim)

    def forward(self, x, positions, mask=None, causal=True, caches=None):
        for i, block in enumerate(self.blocks):
            x = block(x, positions, mask, causal, caches[i] if caches is not None else None)
        return self.norm(x)


class DigitEmbedding(nn.Module):
    """codes [..., n_levels] (indices 0..2047 of the given levels) -> sum of per-level digit embeddings [..., dim]."""

    def __init__(self, cfg, dim, levels):
        super().__init__()
        fsq = torch.tensor(cfg.fsq)
        self.register_buffer("basis", torch.cumprod(torch.cat([torch.ones(1, dtype=torch.long), fsq[:-1]]), 0), persistent=False)
        self.register_buffer("fsq", fsq, persistent=False)
        self.register_buffer("offset", torch.cumsum(torch.cat([torch.zeros(1, dtype=torch.long), fsq[:-1]]), 0), persistent=False)
        self.table = nn.Parameter(torch.randn(levels, int(fsq.sum()), dim) * 0.02)

    def digits(self, codes):                                  # [..., L] -> [..., L, 4] rows of the digit table
        return (codes[..., None] // self.basis) % self.fsq + self.offset

    def forward(self, codes, level0=0):
        n = codes.shape[-1]
        rows = self.table[level0:level0 + n]                  # [L, 28, dim]
        idx = self.digits(codes)                              # [..., L, 4]
        level = torch.arange(n, device=codes.device).expand(idx.shape[:-1])[..., None].expand_as(idx)
        return rows[level, idx].sum(dim=(-2, -3))


class VoiceEncoder(nn.Module):
    """Reference frames [B, Tr, 16] (+ valid mask) -> `voice_tokens` vectors in the talker width."""

    def __init__(self, cfg):
        super().__init__()
        self.embed = DigitEmbedding(cfg, cfg.voice_dim, cfg.levels)
        self.stack = Stack(cfg.voice_dim, cfg.voice_layers, 4)
        self.queries = nn.Parameter(torch.randn(cfg.voice_tokens, cfg.voice_dim) * 0.02)
        self.proj = nn.Linear(cfg.voice_dim, cfg.dim)

    def forward(self, ref, valid):
        x = self.embed(ref)
        positions = torch.arange(ref.shape[1], device=ref.device).expand(ref.shape[0], -1)
        key_mask = valid[:, None, None, :]
        x = self.stack(x, positions, mask=key_mask, causal=False)
        scores = torch.einsum("qd,btd->bqt", self.queries, x) / x.shape[-1] ** 0.5
        weights = scores.masked_fill(~valid[:, None, :], float("-inf")).softmax(-1)
        return self.proj(torch.einsum("bqt,btd->bqd", weights, x))


class TTS(nn.Module):
    def __init__(self, cfg: TTSConfig = TTSConfig()):
        super().__init__()
        self.cfg = cfg
        self.text = nn.Embedding(cfg.vocab, cfg.dim)
        self.frame = DigitEmbedding(cfg, cfg.dim, cfg.levels)
        self.bos = nn.Parameter(torch.randn(cfg.dim) * 0.02)
        self.voice = VoiceEncoder(cfg)
        if cfg.spk_dim:
            self.spk = nn.Linear(cfg.spk_dim, cfg.voice_tokens * cfg.dim)
            nn.init.zeros_(self.spk.weight); nn.init.zeros_(self.spk.bias)    # starts as the model without it
        self.talker = Stack(cfg.dim, cfg.layers, cfg.heads)
        self.first = nn.Linear(cfg.dim, cfg.codebook + 1)           # level-1 code, or end of speech (index 2048)
        self.handoff = nn.Linear(cfg.dim, cfg.pred_dim)
        self.pred_embed = DigitEmbedding(cfg, cfg.pred_dim, cfg.levels - 1)
        self.predictor = Stack(cfg.pred_dim, cfg.pred_layers, cfg.pred_heads)
        self.heads = nn.ModuleList(nn.Linear(cfg.pred_dim, cfg.codebook) for _ in range(cfg.levels - 1))

    @property
    def eos(self):
        return self.cfg.codebook

    def prefix(self, text, text_len, ref, ref_valid, spk=None, ref_keep=None):
        """[voice tokens | text | SEP] per example, left-aligned; returns embeddings and lengths. `ref_keep` [B] (training
        only) zeroes the reference tokens of some examples so the model learns to use the speaker embedding alone."""
        from .text import SEP
        voice = self.voice(ref, ref_valid)                          # [B, V, dim]
        if ref_keep is not None:
            voice = voice * ref_keep[:, None, None].to(voice.dtype)
        if spk is not None:
            voice = voice + self.spk(spk.to(voice.dtype)).view(voice.shape)
        tokens = torch.where(torch.arange(text.shape[1], device=text.device) < text_len[:, None], text, 0)
        sep = torch.full_like(text_len, SEP)[:, None]
        tokens = torch.cat([tokens, sep], 1)
        tokens.scatter_(1, text_len[:, None], sep)                 # SEP right after each text
        x = torch.cat([voice, self.text(tokens)], 1)
        return x, voice.shape[1] + text_len + 1

    def _teacher(self, text, text_len, ref, ref_valid, codes, frames, spk=None, ref_keep=None):
        """Teacher-forced logits. Level 1 (+ end of speech): [B, T+1, 2049] with targets and a mask of live steps;
        levels 2-16 of the real frames: [N, 15, 2048] with those frames' codes [N, 16] and the [B, T] frame mask."""
        b, t = codes.shape[:2]
        device = codes.device
        prefix, plen = self.prefix(text, text_len, ref, ref_valid, spk, ref_keep)
        frame_in = torch.cat([self.bos.expand(b, 1, -1), self.frame(codes)], 1)          # [B, T+1, dim]: BOS, f0..f(T-1)
        # place each example's frames right after its own prefix
        width = prefix.shape[1] + t + 1
        x = torch.zeros(b, width, self.cfg.dim, device=device, dtype=prefix.dtype)
        x[:, :prefix.shape[1]] = prefix
        idx = plen[:, None] + torch.arange(t + 1, device=device)                       # positions of the frame slots
        x.scatter_(1, idx[..., None].expand(-1, -1, self.cfg.dim), frame_in)
        length = plen + frames + 1
        positions = torch.arange(width, device=device).expand(b, -1)
        valid = positions < length[:, None]
        mask = torch.ones(width, width, dtype=torch.bool, device=device).tril()[None, None] & valid[:, None, None, :]
        h = self.talker(x, positions, mask=mask)
        h = torch.gather(h, 1, idx[..., None].expand(-1, -1, self.cfg.dim))           # [B, T+1, dim]

        step = torch.arange(t + 1, device=device)
        target = torch.where(step[None] < frames[:, None], F.pad(codes[..., 0], (0, 1)), self.eos)
        live = step[None] <= frames[:, None]
        real = step[None, :t] < frames[:, None]                                         # frames with real codes
        hf, cf = h[:, :t][real], codes[real]                                            # [N, dim], [N, 16]
        y = torch.cat([self.handoff(hf)[:, None], self._level_inputs(cf)], 1)          # [N, 16, pred_dim]
        hp = self.predictor(y, torch.arange(y.shape[1], device=device).expand(y.shape[0], -1))
        rest = torch.stack([head(hp[:, j + 1]) for j, head in enumerate(self.heads)], 1)
        return self.first(h), target, live, rest, cf, real

    def forward(self, text, text_len, ref, ref_valid, codes, frames, spk=None, ref_keep=None):
        """Teacher-forced losses. text [B, L], codes [B, T, 16], frames [B] = real frame counts, spk [B, spk_dim]."""
        first, target, live, rest, cf, _ = self._teacher(text, text_len, ref, ref_valid, codes, frames, spk, ref_keep)
        loss_first = F.cross_entropy(first[live], target[live])
        loss_rest = F.cross_entropy(rest.flatten(0, 1), cf[:, 1:].flatten())
        return loss_first, loss_rest

    def logprobs(self, text, text_len, ref, ref_valid, codes, frames, spk=None, ref_keep=None,
                 temperature=0.8, pred_temperature=0.3):
        """Log-probabilities of every token of `codes` under the sampling temperatures, for policy-gradient training:
        level 1 + end of speech [B, T+1] (zero where not live) and levels 2-16 [B, T, 15] (zero on padding)."""
        first, target, live, rest, cf, real = self._teacher(text, text_len, ref, ref_valid, codes, frames, spk, ref_keep)
        lp_first = (first.float() / temperature).log_softmax(-1).gather(-1, target[..., None])[..., 0] * live
        lp_rest = torch.zeros(*codes.shape[:2], rest.shape[1], device=codes.device)
        lp_rest[real] = (rest.float() / pred_temperature).log_softmax(-1).gather(-1, cf[:, 1:, None])[..., 0]
        return lp_first, lp_rest

    def _level_inputs(self, cf):
        """Embeddings of levels 1..15 of each frame, one position per level: [N, 15, pred_dim]."""
        rows = self.pred_embed.table                                                    # [15, 28, pred_dim]
        idx = self.pred_embed.digits(cf[:, :-1])                                        # [N, 15, 4]
        level = torch.arange(cf.shape[1] - 1, device=cf.device)[None, :, None].expand_as(idx)
        return rows[level, idx].sum(-2)

    @torch.no_grad()
    def generate_batch(self, texts, ref, ref_valid, max_frames, spk=None, use_ref=True, temperature=0.8, top_k=50,
                       pred_temperature=0.3):
        """Many utterances at once: texts (lists of ids), ref [B, Tr, 16] + ref_valid [B, Tr], max_frames [B]
        -> list of codes [T_i, 16]. Prompts are padded on the right; every row keeps its own positions and a key mask."""
        device = ref.device
        b = len(texts)
        text_len = torch.tensor([len(t) for t in texts], device=device)
        text = torch.zeros(b, int(text_len.max()), dtype=torch.long, device=device)
        for i, t in enumerate(texts):
            text[i, :len(t)] = torch.as_tensor(t, device=device)
        keep = None if use_ref else torch.zeros(b, dtype=torch.bool, device=device)
        prefix, plen = self.prefix(text, text_len, ref, ref_valid, spk, keep)
        width = prefix.shape[1]
        slots = torch.arange(width, device=device)
        keys = slots[None] < plen[:, None]                                              # [B, slots] valid keys
        caches = [{} for _ in self.talker.blocks]
        mask = (slots[None, :, None] >= slots[None, None, :]) & keys[:, None, :]       # causal, padding hidden
        self.talker(prefix, slots.expand(b, -1), mask=mask[:, None], caches=caches)
        max_frames = torch.as_tensor(max_frames, device=device)
        x, position = self.bos.expand(b, 1, -1), plen.clone()
        done = torch.zeros(b, dtype=torch.bool, device=device)
        frames = []
        for step in range(int(max_frames.max()) + 1):
            keys = torch.cat([keys, torch.ones(b, 1, dtype=torch.bool, device=device)], 1)
            h = self.talker(x, position[:, None], mask=keys[:, None, None, :], caches=caches)[:, -1]
            first = sample(self.first(h), temperature, top_k)
            done |= (first == self.eos) | (step >= max_frames)
            if done.all():
                break
            frame = self._fill_levels(h, first.clamp(max=self.cfg.codebook - 1), pred_temperature)
            frames.append(torch.where(done[:, None], -1, frame))
            x, position = self.frame(frame)[:, None], position + 1
        out = torch.stack(frames, 1) if frames else torch.zeros(b, 0, self.cfg.levels, dtype=torch.long, device=device)
        return [row[(row[:, 0] >= 0)] for row in out]

    @torch.no_grad()
    def generate(self, text, ref, max_frames=400, temperature=0.8, top_k=50, pred_temperature=0.3, spk=None,
                 use_ref=True):
        """One utterance: text ids [L], reference frames [Tr, 16], speaker embedding [spk_dim] -> codes [T, 16].
        `use_ref=False` gives the voice through the speaker embedding alone, as in training with `ref_drop`."""
        device = ref.device
        text = torch.as_tensor(text, device=device)[None]
        prefix, plen = self.prefix(text, torch.tensor([text.shape[1]], device=device), ref[None],
                                   torch.ones(1, ref.shape[0], dtype=torch.bool, device=device),
                                   None if spk is None else spk[None],
                                   None if use_ref else torch.zeros(1, dtype=torch.bool, device=device))
        caches = [{} for _ in self.talker.blocks]
        x = torch.cat([prefix, self.bos[None, None]], 1)
        h = self.talker(x, torch.arange(x.shape[1], device=device)[None], caches=caches)[:, -1]
        position, frames = x.shape[1], []
        for _ in range(max_frames):
            first = sample(self.first(h), temperature, top_k)
            if first.item() == self.eos:
                break
            frame = self._fill_levels(h, first, pred_temperature)                          # [1, 16]
            frames.append(frame)
            h = self.talker(self.frame(frame)[:, None], torch.tensor([[position]], device=device), caches=caches)[:, -1]
            position += 1
        return torch.cat(frames) if frames else torch.zeros(0, self.cfg.levels, dtype=torch.long, device=device)

    def _fill_levels(self, h, first, temperature):
        """Levels 2-16 of one frame from the talker state, one predictor step per level."""
        caches = [{} for _ in self.predictor.blocks]
        self.predictor(self.handoff(h)[:, None], torch.zeros(1, 1, dtype=torch.long, device=h.device), caches=caches)
        codes = [first]
        for j, head in enumerate(self.heads):
            emb = self.pred_embed(codes[-1][:, None], level0=j)                         # code of level j -> table row j
            out = self.predictor(emb[:, None], torch.full((1, 1), j + 1, device=h.device), caches=caches)[:, -1]
            codes.append(sample(head(out), temperature, 0))
        return torch.stack(codes, -1)


def sample(logits, temperature, top_k):
    if temperature <= 0:
        return logits.argmax(-1)
    logits = logits / temperature
    if top_k:
        cutoff = logits.topk(top_k, -1).values[..., -1:]
        logits = logits.masked_fill(logits < cutoff, float("-inf"))
    return torch.multinomial(logits.softmax(-1), 1)[..., 0]
