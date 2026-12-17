"""Turkish text to speech: front end, sentence chunks, CUDA-graph generation, one codec pass.

    from yazgi_tts import YazgiTTS
    tts = YazgiTTS()        # weights bundled with the package, else downloaded; or YazgiTTS("path/to/weights")
    audio = tts.say("Siparişiniz yarın 14:00'te kargoya verilecek.", voice="male-01")   # 24 kHz float32

    tts = YazgiTTS(pronunciations={"Xiaomi": "şaomi"})      # optional: your own readings for names

    for chunk in tts.stream("Merhaba! Siparişiniz hazırlanıyor."):     # audio while the rest is still being made
        play(chunk)
"""

from pathlib import Path

import numpy as np
import torch

from .codec import Codec, CodecConfig
from .fast import FastTTS
from .model import TTS, TTSConfig
from .synth import RATE, say, stream

REPO = "erkamk/yazgi-tts-1"
HERE = Path(__file__).resolve().parent
DEFAULT_VOICE = "male-01"


class YazgiTTS:
    def __init__(self, root=None, device=None, pronunciations=None):
        self.pronunciations = dict(pronunciations or {})
        if root is None and (HERE / "model.pt").exists():
            root = HERE
        if root is None:
            from huggingface_hub import snapshot_download
            # config.json is the file the Hub counts as a download
            root = snapshot_download(REPO, allow_patterns=["config.json", "model.pt", "codec.pt", "voices/*"])
        root = Path(root)
        self.device = device or ("cuda" if torch.cuda.is_available() else "cpu")
        state = torch.load(root / "model.pt", map_location="cpu", weights_only=True)
        self.model = TTS(TTSConfig(**state["config"])).to(self.device).eval()
        self.model.load_state_dict(state["model"])
        state = torch.load(root / "codec.pt", map_location="cpu", weights_only=True)
        self.codec = Codec(CodecConfig(**state["config"])).to(self.device).eval()
        self.codec.load_state_dict(state["codec"])
        self.fast = FastTTS(self.model)
        self.voices = {p.stem: self._load_voice(p) for p in sorted((root / "voices").glob("*.npz"))}
        self._speaker = None

    def _load_voice(self, path):
        z = np.load(path)
        return (torch.from_numpy(z["codes"].astype(np.int64)).to(self.device),
                torch.from_numpy(z["spk"]).float().to(self.device))

    def say(self, text, voice=DEFAULT_VOICE, seed=None, temperature=0.8, pred_temperature=0.3):
        """Text (written form: numbers, dates, prices are read out) -> 24 kHz mono float32 audio."""
        return say(self.model, self.codec, text, **self._inputs(voice, seed, temperature, pred_temperature))

    def stream(self, text, voice=DEFAULT_VOICE, seed=None, temperature=0.8, pred_temperature=0.3):
        """`say`, as 24 kHz float32 chunks while the rest is still being made: the first is 0.5 s of audio, then 2 s at
        a time. Joined, they are nearly the audio `say` gives with the same seed. One stream at a time per YazgiTTS."""
        return stream(self.model, self.codec, text, **self._inputs(voice, seed, temperature, pred_temperature))

    def _inputs(self, voice, seed, temperature, pred_temperature):
        if isinstance(voice, str) and voice not in self.voices:
            raise ValueError(f"unknown voice {voice!r}; choose one of {list(self.voices)}")
        codes, spk = self.voices[voice] if isinstance(voice, str) else voice
        if seed is not None:
            torch.manual_seed(seed)
        # Reference codes help the trained built-in voices but pull a cloned real voice away (similarity 0.18 vs 0.275).
        return dict(ref=codes, spk=spk if self.model.cfg.spk_dim else None, fast=self.fast, use_ref=isinstance(voice, str),
                    temperature=temperature, pred_temperature=pred_temperature, pronunciations=self.pronunciations)

    @torch.no_grad()
    def clone(self, audio, rate):
        """A voice from 3-6 s of clean speech. Works best for voices close to the built-in ones; see the model card.
        Needs `pip install yazgi-tts[clone]`."""
        import soxr
        audio = np.asarray(audio, np.float32)
        audio = audio.mean(axis=1) if audio.ndim > 1 else audio
        audio = soxr.resample(audio, rate, RATE) if rate != RATE else audio
        audio = audio[: min(len(audio), 6 * RATE) // 1920 * 1920]
        codes = self.codec.encode(torch.from_numpy(audio)[None].to(self.device))[0].T
        if self._speaker is None:
            self._speaker = _speaker_model(self.device)
        decoded = self.codec.decode(codes.T[None])[0].float()       # the model was trained on codec round-trip audio
        w16 = torch.from_numpy(soxr.resample(decoded.cpu().numpy(), RATE, 16000)).to(self.device)
        spk = torch.nn.functional.normalize(self._speaker.encode_batch(w16[None]).reshape(-1).float(), dim=0)
        return codes, spk


def _speaker_model(device):
    """SpeechBrain ResNet speaker model (VoxCeleb, Apache-2.0), with shims for speechbrain 1.0.3 on newer
    torchaudio and huggingface_hub."""
    import huggingface_hub
    import torchaudio
    if not hasattr(torchaudio, "list_audio_backends"):
        torchaudio.list_audio_backends = lambda: ["soundfile"]
    original = huggingface_hub.hf_hub_download

    def compatible(*args, use_auth_token=None, **kwargs):
        try:
            return original(*args, **kwargs)
        except Exception as error:
            if "404" in str(error) or "NotFound" in type(error).__name__:
                raise ValueError(str(error)) from error
            raise

    huggingface_hub.hf_hub_download = compatible
    try:
        from speechbrain.inference.speaker import EncoderClassifier
        return EncoderClassifier.from_hparams("speechbrain/spkrec-resnet-voxceleb", run_opts={"device": device})
    finally:
        huggingface_hub.hf_hub_download = original
