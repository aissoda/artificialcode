#!/usr/bin/env python3
"""Generate Waktu's original local azan reminder chime.

The tone is synthesized procedurally from sine partials only; no third-party
recordings or samples are used. Output is 16-bit mono PCM WAV, suitable for
MediaPlayer looping on Android.
"""

from __future__ import annotations

import math
import struct
import wave
from pathlib import Path

SAMPLE_RATE = 44_100
DURATION_SECONDS = 7.0
PEAK = 0.62

# Soft ascending chime (C5, E5, G5, C6) plus a quiet low C4 bed.
NOTES = (
    (0.0, 0.9, (523.25, 659.25, 783.99, 1046.50)),
    (1.15, 0.9, (659.25, 783.99, 1046.50)),
    (2.30, 0.9, (783.99, 1046.50, 1318.51)),
    (3.45, 1.4, (523.25, 659.25, 783.99, 1046.50)),
    (4.90, 1.1, (523.25, 783.99, 1046.50)),
)


def bell_sample(freq: float, t: float) -> float:
    if t < 0.0:
        return 0.0
    attack = min(1.0, t / 0.025)
    decay = math.exp(-t * 2.2)
    partials = (
        (1.0, 1.0),
        (2.0, 0.28),
        (3.0, 0.12),
        (4.2, 0.05),
    )
    value = 0.0
    for multiplier, amplitude in partials:
        value += amplitude * math.sin(2.0 * math.pi * freq * multiplier * t)
    return attack * decay * value


def main() -> None:
    total = int(SAMPLE_RATE * DURATION_SECONDS)
    samples = [0.0] * total
    for offset, length, freqs in NOTES:
        start = int(offset * SAMPLE_RATE)
        note_len = int((length + 0.8) * SAMPLE_RATE)
        for i in range(note_len):
            index = start + i
            if index >= total:
                break
            t = i / SAMPLE_RATE
            node = sum(bell_sample(freq, t) for freq in freqs) / len(freqs)
            samples[index] += node

    # Gentle low pad keeps the loop from sounding silent between notes.
    for i in range(total):
        t = i / SAMPLE_RATE
        samples[i] += 0.055 * math.sin(2.0 * math.pi * 261.63 * t)

    # Fade edges into silence so looping is click-free.
    fade = int(0.08 * SAMPLE_RATE)
    for i in range(fade):
        gain = i / fade
        samples[i] *= gain
        samples[-1 - i] *= gain

    peak = max(abs(value) for value in samples) or 1.0
    scale = PEAK / peak
    pcm = b"".join(
        struct.pack("<h", max(-32767, min(32767, int(value * scale * 32767))))
        for value in samples
    )

    out = Path(__file__).resolve().parents[1] / "src/main/res/raw/azan_chime.wav"
    out.parent.mkdir(parents=True, exist_ok=True)
    with wave.open(str(out), "wb") as wav:
        wav.setnchannels(1)
        wav.setsampwidth(2)
        wav.setframerate(SAMPLE_RATE)
        wav.writeframes(pcm)
    print(f"wrote {out} ({out.stat().st_size} bytes)")


if __name__ == "__main__":
    main()
