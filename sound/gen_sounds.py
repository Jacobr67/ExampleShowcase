"""Showcase Example: original, fully synthesized sounds (no recordings, no samples, no game sounds).

Writes WAV files; build.sh converts them to Ogg Vorbis with ffmpeg (libGDX's Gdx.audio.newSound plays .ogg / .wav / .mp3).
  chime.wav     one-shot two-tone bell, played when the Showcase Lamp is switched (see Sounds.java)
  musicbox.wav  seamless 8-second loop of an original little tune, played by the Showcase Music Box as a
                positional sound (louder when you are close, panned left / right)

Usage: python3 sound/gen_sounds.py <output folder>     (needs Python 3 + numpy)
"""
import numpy as np, wave, sys, os
SR = 44100
OUT = sys.argv[1] if len(sys.argv) > 1 else '.'
os.makedirs(OUT, exist_ok=True)

def save(name, sig):
    sig = sig / np.max(np.abs(sig)) * 0.8
    pcm = (sig * 32767).astype('<i2')
    w = wave.open(os.path.join(OUT, name), 'wb'); w.setnchannels(1); w.setsampwidth(2); w.setframerate(SR)
    w.writeframes(pcm.tobytes()); w.close()
    print(name, len(pcm), 'samples', f'{len(pcm) / SR:.2f} s')

def bell(f, dur, partials=((1, 1.0, 1.0), (2.76, 0.45, 1.8), (5.40, 0.25, 3.0), (8.93, 0.12, 4.5))):
    """additive 'struck metal' tone: inharmonic partials (ratio, level, decay speed)"""
    t = np.arange(int(SR * dur)) / SR
    s = np.zeros_like(t)
    for ratio, lvl, dec in partials:
        fk = f * ratio
        if fk > 16000: continue
        s += lvl * np.sin(2 * np.pi * fk * t) * np.exp(-t * dec * 2.2)
    attack = np.minimum(1, t / 0.003)                 # 3 ms attack: no click
    return s * attack

# ------------------------------------------------------------------ chime: two notes, a fifth apart
ch = np.zeros(int(SR * 1.6))
for start, f in ((0.0, 880.0), (0.12, 1318.5)):
    b = bell(f, 1.6 - start); i = int(start * SR); ch[i:i + len(b)] += b
ch *= np.minimum(1, (len(ch) - np.arange(len(ch))) / (0.05 * SR))   # fade the very end
save('chime.wav', ch)

# ------------------------------------------------------------------ music box loop: original tune, 8 s, 120 bpm
# notes as (beat, midi note); 16 beats at 0.5 s = 8 s. Written for this mod.
TUNE = [(0, 72), (0.5, 76), (1, 79), (2, 77), (2.5, 76), (3, 74), (4, 72), (4.5, 74), (5, 76), (6, 79), (7, 84),
        (8, 81), (8.5, 79), (9, 77), (10, 76), (10.5, 77), (11, 79), (12, 74), (12.5, 76), (13, 74), (14, 72), (15, 67)]
BASS = [(0, 48), (4, 53), (8, 50), (12, 55)]
L = int(SR * 8.0)
loop = np.zeros(L)
def add(beat, midi, lvl, dur):
    f = 440.0 * 2 ** ((midi - 69) / 12)
    b = bell(f, dur, partials=((1, 1.0, 1.2), (3.0, 0.18, 3.5), (5.2, 0.06, 6.0))) * lvl
    i = int(beat * 0.5 * SR)
    idx = (i + np.arange(len(b))) % L                  # tails wrap around: the loop is seamless
    np.add.at(loop, idx, b)
for beat, m in TUNE: add(beat, m, 1.0, 2.5)
for beat, m in BASS: add(beat, m, 0.45, 4.0)
save('musicbox.wav', loop)
