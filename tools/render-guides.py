"""Render the public MOVE and GLOW scripts once, outside the Android build.

Run from the repo root with kokoro-onnx 0.4.9, soundfile 0.13.1 and
kokoro-v1.0.onnx + voices-v1.0.bin from thewh1teagle/kokoro-onnx
(release model-files-v1.0). Only the small Ogg files go into the launcher.
"""
import re
from pathlib import Path

import numpy as np
import soundfile as sf
from kokoro_onnx import Kokoro

script = Path("android/app/src/main/java/com/longestpipe/tlp/love/Practices.kt").read_text()
engine = Kokoro("kokoro-v1.0.onnx", "voices-v1.0.bin")
for guide, count in [("move", 10), ("glow", 11)]:
    body = script.split(f'{guide.upper()}("{guide}",', 1)[1].split("))", 1)[0]
    prompts = re.findall(r'Prompt\("([^"]+)", (\d+)\)', body)
    assert len(prompts) == count, guide
    for name in ["bf_emma", "bm_george"]:
        folder = Path("guides") / name
        folder.mkdir(exist_ok=True, parents=True)
        for number, (text, seconds) in enumerate(prompts, 1):
            pieces = []
            for sentence in re.split(r'(?<=\.) +', text):
                speech, sr = engine.create(sentence, voice=name, speed=0.93, lang="en-gb")
                assert sr == 24000 and np.isfinite(speech).all() and len(speech) > sr / 4
                active = np.flatnonzero(abs(speech) > 0.002)
                speech = speech[max(0, active[0]-2400):active[-1]+3600].copy()
                fade = np.linspace(0, 1, 120)
                speech[:120] *= fade
                speech[-120:] *= fade[::-1]
                if pieces:
                    pieces.append(np.zeros(int(sr * (1.15 if guide == "glow" else 0.9))))
                pieces.append(speech)
            audio = np.concatenate(pieces)
            assert len(audio) < sr * (int(seconds) - 2)
            audio *= min(2.0, 0.085 / np.sqrt(np.mean(audio**2)), 0.91 / abs(audio).max())
            dest = folder / f"{guide}_{number:02}.ogg"
            sf.write(dest, audio, sr, subtype="VORBIS")
            print(dest, round(len(audio) / sr, 2))
