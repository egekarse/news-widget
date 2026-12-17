"""Text to audio for any length: front end, sentence chunks within the trained clip lengths, short pauses between."""

import numpy as np
import torch

from .frontend import chunks, normalize
from .text import encode

RATE = 24000


@torch.no_grad()
def say(model, codec, text, ref, spk=None, use_ref=True, written=True, return_codes=False, fast=None, pronunciations=None,
        **sampling):
    """`written=False` skips the front end for text already in spoken form (e.g. Alania `text_spoken`).
    `pronunciations` ({"Xiaomi": "şaomi"}) replaces those words before the front end's rules.
    `return_codes` also returns each chunk's generated frames [T, 16]. `fast` (a tts.fast.FastTTS for this model) runs
    each chunk as CUDA-graph frame steps, ~7x faster at batch size 1.

    Chunks are generated separately but decoded in one codec pass, joined by the codec's own codes for silence, so
    the decoder sees one continuous signal instead of separately decoded pieces with cold edges."""
    generated, joined = [], []
    for chunk in chunks(normalize(text, pronunciations) if written else text):
        ids = encode(chunk)
        if not ids:
            continue
        if fast is not None:
            sampling.pop("top_k", None)                 # FastTTS keeps its own top-k (50)
            codes = fast.generate(ids, ref, spk=spk, max_frames=40 + 2 * len(ids), use_ref=use_ref, **sampling)
        else:
            codes = model.generate(ids, ref, max_frames=40 + 2 * len(ids), spk=spk, use_ref=use_ref, **sampling)
        generated.append(codes)
        if len(codes):
            joined += [codes, silence(codec, pause_after(chunk), codes.device)]
    if not joined:
        audio = np.zeros(RATE // 10, np.float32)
    else:
        audio = fade(codec.decode(torch.cat(joined[:-1]).T[None])[0].float().cpu().numpy())
    return (audio, generated) if return_codes else audio


FRAME = 1920                    # samples per 80 ms frame
LEFT, RIGHT = 16, 4             # decoder context around each streamed window, in frames


@torch.no_grad()
def stream(model, codec, text, ref, spk=None, use_ref=True, written=True, fast=None, pronunciations=None, first=6,
           window=25, **sampling):
    """`say`, but yields 24 kHz float32 audio chunks while the rest is still being generated: the first once `first`
    frames exist, then every `window` frames (a frame is 80 ms). The frames are the ones `say` makes with the same
    seed; each window is decoded with LEFT frames before it and RIGHT after it, so the joined chunks are nearly
    `say`'s audio. With `fast`, frames arrive 8 at a time; without it, a whole sentence at a time."""
    seq, sent, pause = None, 0, None

    def decode(upto, final):
        nonlocal sent
        lo, hi = max(0, sent - LEFT), (upto if final else upto + RIGHT)
        audio = codec.decode(seq[lo:hi].T[None])[0].float().cpu().numpy()[(sent - lo) * FRAME:(upto - lo) * FRAME]
        if sent == 0:
            audio = fade(audio, fade_out=0)
        if final:
            audio = fade(audio, fade_in=0)
        sent = upto
        return audio

    if fast is not None:
        sampling.pop("top_k", None)
    for chunk in chunks(normalize(text, pronunciations) if written else text):
        ids = encode(chunk)
        if not ids:
            continue
        blocks = (fast.stream(ids, ref, spk=spk, max_frames=40 + 2 * len(ids), use_ref=use_ref, **sampling) if fast is not None
                  else [model.generate(ids, ref, max_frames=40 + 2 * len(ids), spk=spk, use_ref=use_ref, **sampling)])
        spoke = False
        for block in blocks:
            if not len(block):
                continue
            parts = ([pause] if pause is not None and not spoke else []) + [block]
            seq = torch.cat(([seq] if seq is not None else []) + parts)
            spoke = True
            while len(seq) - sent >= (first if sent == 0 else window) + RIGHT:
                yield decode(sent + (first if sent == 0 else window), final=False)
        if spoke:
            pause = silence(codec, pause_after(chunk), seq.device)
    if seq is None:
        yield np.zeros(RATE // 10, np.float32)
    elif sent < len(seq):
        yield decode(len(seq), final=True)


_SILENCE = {}


def silence(codec, seconds, device):
    """Codec frames for `seconds` of silence: the middle frame of an encoded silent second, repeated."""
    if id(codec) not in _SILENCE:
        frames = codec.encode(torch.zeros(1, RATE, device=device))[0].T        # [12, 16]
        _SILENCE[id(codec)] = frames[len(frames) // 2]
    frame = _SILENCE[id(codec)]
    return frame.expand(max(1, round(seconds * 12.5)), -1).to(device)


def pause_after(chunk):
    """Silence between chunks, by how the chunk ends: a sentence end gets a sentence-sized pause."""
    return 0.35 if chunk.rstrip()[-1:] in ".!?…" else 0.2


def fade(audio, fade_in=0.01, fade_out=0.03):
    """Short fades at the very start and end of the whole utterance."""
    audio = audio.copy()
    n_in, n_out = min(int(fade_in * RATE), len(audio) // 2), min(int(fade_out * RATE), len(audio) // 2)
    if n_in:
        audio[:n_in] *= np.linspace(0, 1, n_in, dtype=np.float32)
    if n_out:
        audio[-n_out:] *= np.linspace(1, 0, n_out, dtype=np.float32)
    return audio
