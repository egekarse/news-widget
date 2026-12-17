"""python -m yazgi_tts "Merhaba, size nasıl yardımcı olabilirim?" -o merhaba.wav [--voice female-01]"""

import argparse
import time

import soundfile as sf

from . import DEFAULT_VOICE, RATE, YazgiTTS


def main():
    p = argparse.ArgumentParser(description=__doc__)
    p.add_argument("text")
    p.add_argument("-o", "--out", default="out.wav")
    p.add_argument("--voice", default=DEFAULT_VOICE)
    p.add_argument("--clone", help="a 3-6 s wav of the voice to use instead of a built-in one")
    p.add_argument("--model", help="local copy of the model repo")
    p.add_argument("--seed", type=int)
    args = p.parse_args()
    tts = YazgiTTS(args.model)
    voice = args.voice
    if args.clone:
        voice = tts.clone(*sf.read(args.clone, dtype="float32"))
    start = time.perf_counter()
    audio = tts.say(args.text, voice=voice, seed=args.seed)
    took = time.perf_counter() - start
    sf.write(args.out, audio, RATE)
    print(f"{args.out}: {len(audio) / RATE:.1f} s of audio in {took:.1f} s")


if __name__ == "__main__":
    main()
