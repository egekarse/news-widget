"""A small Turkish speech codec: 24 kHz audio <-> 16 codebooks at 12.5 Hz.

Encoder (training and voice references only): compressed STFT at 100 Hz -> ConvNeXt -> strided downsampling ->
transformer at 12.5 Hz. Quantizer: residual finite scalar quantisation (FSQ), 2,048 codes per level. Decoder (the part
that ships): transformer at 12.5 Hz -> learned x8 upsampling -> ConvNeXt at 100 Hz -> inverse STFT, with no
convolution at the audio sample rate.
"""

from dataclasses import dataclass, field

import torch
import torch.nn.functional as F
from torch import nn

RATE = 24000
HOP = 240          # 100 STFT frames per second
N_FFT = 960
FRAME = 1920       # samples per 12.5 Hz token frame


@dataclass
class CodecConfig:
    latent: int = 512
    codebooks: int = 16
    codebook_size: int = 2048
    fsq_levels: tuple = (8, 8, 8, 4)
    enc_dim: int = 512
    enc_convnext: int = 8
    enc_tf_dim: int = 768
    enc_tf_layers: int = 6
    dec_tf_dim: int = 512
    dec_tf_layers: int = 4
    dec_dim: int = 384
    dec_convnext: int = 8
    heads: int = 8
    window: int = 64           # attention reaches this many 12.5 Hz frames each way (5.1 s)
    quantizer_dropout: float = 0.5
    extra: dict = field(default_factory=dict)


class ConvNeXt(nn.Module):
    def __init__(self, dim, mult=3, kernel=7):
        super().__init__()
        self.dw = nn.Conv1d(dim, dim, kernel, padding=kernel // 2, groups=dim)
        self.norm = nn.LayerNorm(dim)
        self.up = nn.Linear(dim, dim * mult)
        self.down = nn.Linear(dim * mult, dim)
        self.scale = nn.Parameter(torch.full((dim,), 1e-2))

    def forward(self, x):                        # [B, C, T]
        y = self.dw(x).transpose(1, 2)
        y = self.down(F.gelu(self.up(self.norm(y))))
        return x + (self.scale * y).transpose(1, 2)


def rope(x, positions):
    half = x.shape[-1] // 2
    freqs = 10000 ** (-torch.arange(half, device=x.device, dtype=torch.float32) / half)
    angles = positions[:, None].float() * freqs[None]
    cos, sin = angles.cos().to(x.dtype), angles.sin().to(x.dtype)
    a, b = x[..., :half], x[..., half:]
    return torch.cat([a * cos - b * sin, a * sin + b * cos], dim=-1)


class Block(nn.Module):
    """Pre-norm transformer layer with RoPE and a local attention window."""

    def __init__(self, dim, heads, window, mult=3):
        super().__init__()
        self.heads, self.window = heads, window
        self.n1, self.n2 = nn.LayerNorm(dim), nn.LayerNorm(dim)
        self.qkv = nn.Linear(dim, 3 * dim, bias=False)
        self.out = nn.Linear(dim, dim, bias=False)
        self.up = nn.Linear(dim, 2 * mult * dim, bias=False)
        self.down = nn.Linear(mult * dim, dim, bias=False)
        # Start each block as identity: at init, attention averages over the window and would otherwise bury the
        # frame-to-frame signal under a near-constant term.
        nn.init.zeros_(self.out.weight)
        nn.init.zeros_(self.down.weight)

    def forward(self, x):                        # [B, T, C]
        b, t, c = x.shape
        q, k, v = self.qkv(self.n1(x)).view(b, t, 3, self.heads, c // self.heads).permute(2, 0, 3, 1, 4)
        pos = torch.arange(t, device=x.device)
        q, k = rope(q, pos), rope(k, pos)
        mask = (pos[:, None] - pos[None, :]).abs() <= self.window
        y = F.scaled_dot_product_attention(q, k, v, attn_mask=mask)
        x = x + self.out(y.transpose(1, 2).reshape(b, t, c))
        gate, value = self.up(self.n2(x)).chunk(2, dim=-1)
        return x + self.down(F.silu(gate) * value)


class Transformer(nn.Module):
    def __init__(self, dim, layers, heads, window):
        super().__init__()
        self.blocks = nn.ModuleList(Block(dim, heads, window) for _ in range(layers))
        self.norm = nn.LayerNorm(dim)

    def forward(self, x):                        # [B, C, T] -> [B, C, T]
        x = x.transpose(1, 2)
        for block in self.blocks:
            x = block(x)
        return self.norm(x).transpose(1, 2)


def stft_features(audio):
    """[B, samples] -> log-magnitude and compressed real/imag STFT [B, 3*481, samples/240], frames centred like the decoder's."""
    pad = (N_FFT - HOP) // 2
    x = F.pad(audio, (pad, pad))
    spec = torch.stft(x.float(), N_FFT, HOP, window=torch.hann_window(N_FFT, device=audio.device), center=False,
                      return_complex=True)
    mag = spec.abs().clamp_min(1e-7)
    spec = spec * mag.pow(0.3) / mag
    return torch.cat([mag.log(), spec.real, spec.imag], dim=1)    # log-magnitude: phase-free, easy to learn from


class Encoder(nn.Module):
    def __init__(self, cfg: CodecConfig):
        super().__init__()
        self.inp = nn.Conv1d(3 * (N_FFT // 2 + 1), cfg.enc_dim, 1)
        self.convnext = nn.Sequential(*[ConvNeXt(cfg.enc_dim) for _ in range(cfg.enc_convnext)])
        dims = [cfg.enc_dim, cfg.enc_dim, (cfg.enc_dim + cfg.enc_tf_dim) // 2, cfg.enc_tf_dim]
        self.down = nn.Sequential(*[m for i in range(3) for m in (
            nn.Conv1d(dims[i], dims[i + 1], 4, stride=2, padding=1), ConvNeXt(dims[i + 1]))])
        self.transformer = Transformer(cfg.enc_tf_dim, cfg.enc_tf_layers, cfg.heads, cfg.window)
        self.out = nn.Conv1d(cfg.enc_tf_dim, cfg.latent, 1)

    def forward(self, audio):                    # [B, samples] -> [B, latent, samples/1920]
        x = self.convnext(self.inp(stft_features(audio)))
        return self.out(self.transformer(self.down(x)))


class ResidualFSQ(nn.Module):
    """Residual finite scalar quantisation (Mentzer et al., 2023): each level rounds a 4-dim projection to an
    8x8x8x4 grid (2,048 codes). No codebooks to learn, so nothing can collapse and no auxiliary losses are needed."""

    def __init__(self, cfg: CodecConfig):
        super().__init__()
        self.cfg = cfg
        levels = torch.tensor(cfg.fsq_levels)
        self.register_buffer("levels", levels, persistent=False)
        self.register_buffer("basis", torch.cumprod(torch.cat([torch.ones(1, dtype=torch.long), levels[:-1]]), 0),
                             persistent=False)
        dim = len(cfg.fsq_levels)
        self.inp = nn.ModuleList(nn.Conv1d(cfg.latent, dim, 1) for _ in range(cfg.codebooks))
        self.out = nn.ModuleList(nn.Conv1d(dim, cfg.latent, 1) for _ in range(cfg.codebooks))

    def _round(self, z):                                     # [B, dim, T] -> integer grid values, centred
        levels = self.levels.to(z.dtype)[None, :, None]
        half = (levels - 1) * (1 + 1e-3) / 2
        offset = (levels % 2 == 0).to(z.dtype) * 0.5
        bounded = torch.tanh(z + torch.atanh(offset / half)) * half - offset
        return bounded + (bounded.round() - bounded).detach()

    def _scale(self, grid):
        return grid / (self.levels.to(grid.dtype)[None, :, None] // 2)

    def forward(self, z, n_q=None):
        """Returns the quantised latent, codes [B, n_q, T], a commitment loss (encoder towards its codes) and a residual
        loss (each level towards what the earlier levels left). The per-level projections do not make the levels add
        up to z on their own; without the residual loss levels after ~6 stop reducing the error."""
        b = z.shape[0]
        if self.training and n_q is None:
            n_q = torch.full((b,), self.cfg.codebooks, device=z.device)
            drop = torch.rand(b, device=z.device) < self.cfg.quantizer_dropout
            n_q[drop] = torch.randint(1, self.cfg.codebooks + 1, (int(drop.sum()),), device=z.device)
        elif n_q is None or isinstance(n_q, int):
            n_q = torch.full((b,), n_q or self.cfg.codebooks, device=z.device)
        residual, quantized, codes = z, torch.zeros_like(z), []
        energy = z.detach().float().pow(2).mean() + 1e-8
        residual_loss = z.new_zeros((), dtype=torch.float32)
        for i in range(self.cfg.codebooks):
            active = (i < n_q).to(z.dtype)[:, None, None]
            grid = self._round(self.inp[i](residual).float())
            step = self.out[i](self._scale(grid).to(z.dtype)) * active
            residual_loss = residual_loss + ((residual.detach() - step).float().pow(2) * active).mean() / energy
            quantized, residual = quantized + step, residual - step
            index = ((grid.detach().round().long() + (self.levels[None, :, None] // 2)) * self.basis[None, :, None]).sum(1)
            codes.append(index)
        commit = (z.float() - quantized.detach().float()).pow(2).mean() / energy
        return quantized, torch.stack(codes, 1), commit, residual_loss / self.cfg.codebooks

    def decode(self, codes):                     # [B, n_q, T] -> [B, latent, T]
        out = 0
        for i in range(codes.shape[1]):
            digits = (codes[:, i, None, :] // self.basis[None, :, None]) % self.levels[None, :, None]
            grid = (digits - self.levels[None, :, None] // 2).float()
            out = out + self.out[i](self._scale(grid).to(self.out[i].weight.dtype))
        return out


class ISTFT(nn.Module):
    """Inverse STFT with 'same' framing: F frames -> F*hop samples, matching stft_features."""

    def __init__(self):
        super().__init__()
        self.register_buffer("window", torch.hann_window(N_FFT), persistent=False)

    def forward(self, spec):                     # complex [B, bins, F]
        b, _, frames = spec.shape
        frames_t = torch.fft.irfft(spec, N_FFT, dim=1, norm="backward") * self.window[None, :, None]
        length = (frames - 1) * HOP + N_FFT
        y = F.fold(frames_t, (1, length), (1, N_FFT), stride=(1, HOP))[:, 0, 0]
        env = F.fold(self.window.square()[None, :, None].expand(1, -1, frames), (1, length), (1, N_FFT),
                     stride=(1, HOP))[:, 0, 0]
        pad = (N_FFT - HOP) // 2
        return (y / env.clamp_min(1e-8))[:, pad:pad + frames * HOP]


class Decoder(nn.Module):
    def __init__(self, cfg: CodecConfig):
        super().__init__()
        self.inp = nn.Conv1d(cfg.latent, cfg.dec_tf_dim, 3, padding=1)
        self.transformer = Transformer(cfg.dec_tf_dim, cfg.dec_tf_layers, cfg.heads, cfg.window)
        self.up = nn.ConvTranspose1d(cfg.dec_tf_dim, cfg.dec_dim, 16, stride=8, padding=4)
        self.convnext = nn.Sequential(*[ConvNeXt(cfg.dec_dim) for _ in range(cfg.dec_convnext)])
        self.norm = nn.LayerNorm(cfg.dec_dim)
        self.head = nn.Linear(cfg.dec_dim, 2 * (N_FFT // 2 + 1))
        self.istft = ISTFT()

    def forward(self, z):                        # [B, latent, T] -> [B, T*1920]
        x = self.convnext(self.up(self.transformer(self.inp(z))))
        mag, phase = self.head(self.norm(x.transpose(1, 2))).float().transpose(1, 2).chunk(2, dim=1)
        spec = torch.polar(mag.clamp(max=12).exp(), phase)
        return self.istft(spec)


class Codec(nn.Module):
    def __init__(self, cfg: CodecConfig = CodecConfig()):
        super().__init__()
        self.cfg = cfg
        self.encoder, self.quantizer, self.decoder = Encoder(cfg), ResidualFSQ(cfg), Decoder(cfg)

    def forward(self, audio, n_q=None):
        quantized, codes, commit, book = self.quantizer(self.encoder(audio), n_q)
        return self.decoder(quantized), codes, commit, book

    @torch.no_grad()
    def encode(self, audio, n_q=None):
        return self.quantizer(self.encoder(audio), n_q or self.cfg.codebooks)[1]

    @torch.no_grad()
    def decode(self, codes):
        return self.decoder(self.quantizer.decode(codes))


def count(module):
    return sum(p.numel() for p in module.parameters()) / 1e6
