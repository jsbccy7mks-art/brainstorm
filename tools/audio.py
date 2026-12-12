#!/usr/bin/env python3
"""Brainstorm's music and sound effects, all synthesised here so they are original.

Writes Ogg Vorbis files into app/src/main/res/raw. Needs numpy, scipy and ffmpeg.
"""
import os
import subprocess

import numpy as np
from scipy.signal import butter, lfilter

SR = 44100
ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
RAW = os.path.join(ROOT, "app/src/main/res/raw")
RNG = np.random.default_rng(7)


def t(seconds):
    return np.arange(int(SR * seconds)) / SR


def hz(note):
    """MIDI note number to frequency. 69 is the A above middle C."""
    return 440.0 * 2 ** ((note - 69) / 12)


def filt(x, kind, freq, order=2):
    b, a = butter(order, np.array(freq) / (SR / 2), btype=kind)
    return lfilter(b, a, x)


def env(n, attack, decay=None, release=0.02):
    """Attack then exponential decay, with a short release so nothing clicks."""
    e = np.ones(n)
    a = max(1, int(SR * attack))
    e[:a] = np.linspace(0, 1, a)[: len(e[:a])]
    if decay:
        e[a:] *= np.exp(-np.arange(max(0, n - a)) / (SR * decay))
    r = min(n, max(1, int(SR * release)))
    e[-r:] *= np.linspace(1, 0, r)
    return e


def saw(f, n, detune=0.0):
    phase = np.cumsum(np.broadcast_to(f * (1 + detune), n)) / SR + RNG.random()
    return 2 * (phase % 1) - 1


def square(f, n, width=0.5):
    phase = np.cumsum(np.broadcast_to(f, n)) / SR
    return np.where(phase % 1 < width, 1.0, -1.0)


def sine(f, n, phase=0.0):
    return np.sin(2 * np.pi * np.cumsum(np.broadcast_to(f, n)) / SR + phase)


def noise(n):
    return RNG.uniform(-1, 1, n)


# ---- instruments ------------------------------------------------------------------------------

def kick(length=0.32):
    n = int(SR * length)
    f = 45 + 110 * np.exp(-t(length) * 32)
    return sine(f, n) * env(n, 0.001, 0.11) + filt(noise(n), "low", 3000) * env(n, 0.001, 0.004) * 0.3


def snare(length=0.22):
    n = int(SR * length)
    return (filt(noise(n), "band", [900, 6500]) * env(n, 0.001, 0.06) * 0.9 + sine(190, n) * env(n, 0.001, 0.04) * 0.5)


def clap():
    n = int(SR * 0.25)
    out = np.zeros(n)
    for delay in (0, 0.011, 0.023):
        s = int(SR * delay)
        out[s:] += filt(noise(n - s), "band", [900, 4200]) * env(n - s, 0.001, 0.018)
    out += filt(noise(n), "band", [900, 4200]) * env(n, 0.03, 0.07) * 0.5
    return out * 0.8


def hat(length=0.06, decay=0.015):
    n = int(SR * length)
    return filt(noise(n), "high", 7500) * env(n, 0.001, decay)


def cymbal(length=2.2):
    n = int(SR * length)
    return filt(noise(n), "high", 4000) * env(n, 0.002, 0.55)


def timpani(note, length=0.9):
    n = int(SR * length)
    f = hz(note) * (1 + 0.25 * np.exp(-t(length) * 25))
    body = sine(f, n) + 0.45 * sine(f * 1.5, n) + 0.2 * sine(f * 2.0, n)
    return (body * env(n, 0.002, 0.28) + filt(noise(n), "low", 700) * env(n, 0.002, 0.05)) * 0.7


def bass(note, length, bright=900):
    n = int(SR * length)
    f = hz(note)
    x = 0.6 * saw(f, n) + 0.4 * square(f / 2, n) + 0.6 * sine(f / 2, n)
    return filt(x, "low", bright) * env(n, 0.006, length * 1.2, 0.03) * 0.6


def pad(notes, length, bright=1800, attack=0.35):
    n = int(SR * length)
    x = np.zeros(n)
    for note in notes:
        for d in (-0.004, 0.0, 0.0045):
            x += saw(hz(note), n, d)
    return filt(x, "low", bright) * env(n, attack, None, min(0.5, length / 3)) / (len(notes) * 2.4)


def pluck(note, length=0.35, decay=0.12, bright=3500):
    n = int(SR * length)
    f = hz(note)
    x = 0.55 * square(f, n, 0.35) + 0.45 * sine(f, n) + 0.2 * sine(f * 2, n)
    return filt(x, "low", bright) * env(n, 0.003, decay) * 0.6


def marimba(note, length=0.5):
    n = int(SR * length)
    f = hz(note)
    return (sine(f, n) * env(n, 0.002, 0.14) + 0.35 * sine(f * 3.93, n) * env(n, 0.001, 0.03)
            + 0.1 * sine(f * 9.2, n) * env(n, 0.001, 0.012))


def bell(note, length=1.4, decay=0.45):
    n = int(SR * length)
    f = hz(note)
    mod = sine(f * 3.01, n) * 1.6 * np.exp(-t(length) * 5)
    return np.sin(2 * np.pi * f * t(length) + mod) * env(n, 0.002, decay) * 0.7


def brass(notes, length, decay=None):
    n = int(SR * length)
    x = np.zeros(n)
    for note in notes:
        vib = 1 + 0.004 * sine(5.5, n) * np.clip(t(length) * 3, 0, 1)
        for d in (-0.003, 0.003):
            x += saw(hz(note) * vib, n, d)
    opening = np.clip(t(length) * 14, 0, 1)
    soft = filt(x, "low", 900)
    hard = filt(x, "low", 3800)
    return (soft * (1 - opening) + hard * opening) * env(n, 0.02, decay, 0.09) / (len(notes) * 1.7)


# ---- arranging --------------------------------------------------------------------------------

class Loop:
    """A stereo buffer whose notes wrap round the end, so it repeats without a seam."""

    def __init__(self, seconds, wrap=True):
        self.n = int(round(SR * seconds))
        self.x = np.zeros((self.n, 2))
        self.wrap = wrap

    def add(self, sound, at, gain=1.0, pan=0.0):
        s = int(round(at * SR))
        left, right = gain * np.cos((pan + 1) * np.pi / 4), gain * np.sin((pan + 1) * np.pi / 4)
        stereo = np.stack([sound * left, sound * right], axis=1) * 1.41
        if self.wrap:
            idx = (s + np.arange(len(sound))) % self.n
            np.add.at(self.x, idx, stereo)
        else:
            end = min(self.n, s + len(sound))
            if end > s:
                self.x[s:end] += stereo[: end - s]

    def echo(self, delay, amount, times=3):
        dry = self.x.copy()
        d = int(delay * SR)
        for i in range(1, times + 1):
            shifted = np.roll(dry, d * i, axis=0)
            if not self.wrap:
                shifted[: d * i] = 0
            self.x += shifted[:, ::-1] * amount ** i


def save(name, loop_or_mono, peak=0.85, quality=3):
    x = loop_or_mono.x if isinstance(loop_or_mono, Loop) else np.stack([loop_or_mono, loop_or_mono], axis=1)
    x = np.tanh(x / max(1e-9, np.abs(x).max()) * 1.35) / np.tanh(1.35) * peak
    os.makedirs(RAW, exist_ok=True)
    path = os.path.join(RAW, name + ".ogg")
    subprocess.run(["ffmpeg", "-loglevel", "error", "-y", "-f", "f32le", "-ar", str(SR), "-ac", "2", "-i", "-",
                    "-c:a", "libvorbis", "-q:a", str(quality), "-map_metadata", "-1", "-fflags", "+bitexact", path],
                   input=x.astype(np.float32).tobytes(), check=True)
    return path


def major(root):
    return [root, root + 4, root + 7]


def minor(root):
    return [root, root + 3, root + 7]


def groove(loop, beat, bars, kicks=(0, 2), snares=(1, 3), hats=0.5, k=0.8, s=0.35, h=0.12, snare_sound=None):
    sn = snare() if snare_sound is None else snare_sound
    kk, hh = kick(), hat()
    for bar in range(bars):
        base = bar * 4 * beat
        for b in kicks:
            loop.add(kk, base + b * beat, k)
        for b in snares:
            loop.add(sn, base + b * beat, s)
        if hats:
            for i in range(int(4 / hats)):
                loop.add(hh, base + i * hats * beat, h * (1.0 if i % 2 == 0 else 0.6), pan=0.35)


# ---- music -------------------------------------------------------------------------------------

def menu_music():
    beat = 60 / 100
    chords = [major(60), minor(57), major(53), major(55)] * 2
    loop = Loop(beat * 4 * len(chords))
    for bar, ch in enumerate(chords):
        at = bar * 4 * beat
        loop.add(pad(ch, 4 * beat + 0.4, 1500), at, 0.5)
        root = ch[0] - 24
        for b, up in ((0, 0), (1.5, 0), (2, 7), (3.5, 12)):
            loop.add(bass(root + up, beat * 0.55, 500), at + b * beat, 0.5)
        tones = [ch[0] + 12, ch[1] + 12, ch[2] + 12, ch[0] + 24, ch[2] + 12, ch[1] + 12, ch[2] + 12, ch[1] + 12]
        for i, note in enumerate(tones):
            loop.add(pluck(note, 0.4, 0.14, 2600), at + i * 0.5 * beat, 0.22, pan=-0.4 if i % 2 else 0.4)
    tune = [(0, 76, 2), (2, 79, 1), (3, 81, 1), (4, 76, 3), (8, 77, 2), (10, 81, 1), (11, 77, 1), (12, 74, 3),
            (16, 76, 2), (18, 79, 1), (19, 84, 1), (20, 81, 3), (24, 77, 1), (25, 76, 1), (26, 74, 1), (27, 72, 1), (28, 74, 3)]
    for start, note, dur in tune:
        loop.add(bell(note, dur * beat + 0.6, 0.5), start * beat, 0.2)
    groove(loop, beat, len(chords), kicks=(0, 2.5), snares=(1, 3), k=0.45, s=0.16, h=0.07, snare_sound=clap())
    loop.echo(beat * 0.75, 0.22)
    return loop


def brain_music():
    beat = 60 / 112
    chords = [minor(57), major(53), major(48), major(55)] * 2
    loop = Loop(beat * 4 * len(chords))
    for bar, ch in enumerate(chords):
        at = bar * 4 * beat
        loop.add(pad([n + 12 for n in ch], 4 * beat + 0.3, 1200, 0.6), at, 0.3)
        for i in range(8):
            loop.add(bass(ch[0] - 24 + (12 if i % 4 == 3 else 0), beat * 0.45, 420), at + i * 0.5 * beat, 0.45)
        seq = [0, 2, 1, 2, 0, 2, 1, 2, 0, 2, 1, 2, 3, 2, 1, 2]
        tones = ch + [ch[0] + 12]
        for i, idx in enumerate(seq):
            loop.add(pluck(tones[idx] + 12, 0.25, 0.07, 2200 + 900 * (bar % 4)), at + i * 0.25 * beat,
                     0.2 if i % 4 == 0 else 0.13, pan=np.sin(i * 0.9) * 0.6)
    groove(loop, beat, len(chords), kicks=(0, 1, 2, 3), snares=(), hats=0.5, k=0.34, h=0.08)
    loop.echo(beat * 0.75, 0.25)
    return loop


def lightning_music(bpm, intense):
    beat = 60 / bpm
    chords = [minor(52), minor(52), major(48), major(50)]
    if intense:
        chords = [minor(53), minor(53), major(49), major(51)]
    loop = Loop(beat * 4 * len(chords))
    for bar, ch in enumerate(chords):
        at = bar * 4 * beat
        for i in range(16):
            loop.add(bass(ch[0] - 12 + (12 if i % 4 == 2 else 0), beat * 0.22, 1300), at + i * 0.25 * beat,
                     0.45 if i % 4 else 0.55)
        for b in (0.5, 1.5, 2.5, 3.5):
            loop.add(brass([n + 12 for n in ch], beat * 0.3, 0.08), at + b * beat, 0.3, pan=0.2)
        for i in range(16):
            loop.add(pluck(ch[i % 3] + 24, 0.12, 0.04, 5000), at + i * 0.25 * beat, 0.09 if not intense else 0.15,
                     pan=-0.5 if i % 2 else 0.5)
    groove(loop, beat, len(chords), kicks=(0, 1, 2, 3), snares=(1, 3), hats=0.25, k=0.75, s=0.34, h=0.11)
    if intense:
        for i in range(len(chords) * 8):
            loop.add(snare(0.1), i * 0.5 * beat, 0.08 + 0.1 * (i % 16) / 16)
    return loop


def picture_music():
    beat = 60 / 104
    chords = [major(62), major(67), minor(59), major(57)] * 2
    loop = Loop(beat * 4 * len(chords))
    riff = [(0, 2, 0), (0.75, 1, 0), (1.5, 0, 12), (2.0, 2, 0), (2.5, 1, 12), (3.25, 0, 0), (3.5, 2, 0)]
    for bar, ch in enumerate(chords):
        at = bar * 4 * beat
        for b, idx, up in riff:
            loop.add(marimba(ch[idx] + up + (0 if bar % 2 == 0 else 12 if idx == 0 else 0)), at + b * beat, 0.42,
                     pan=-0.3 + idx * 0.3)
        for b, up in ((0, 0), (1.5, 7), (2, 0), (3, 7)):
            loop.add(bass(ch[0] - 24 + up, beat * 0.5, 600), at + b * beat, 0.4)
        loop.add(pad(ch, 4 * beat + 0.2, 1400), at, 0.2)
        loop.add(bell(ch[2] + 24, 1.0, 0.25), at + 3 * beat, 0.1, pan=0.6)
    groove(loop, beat, len(chords), kicks=(0, 2), snares=(1, 3), hats=0.5, k=0.45, s=0.2, h=0.09, snare_sound=clap())
    loop.echo(beat * 0.5, 0.18)
    return loop


def choice_music():
    beat = 60 / 108
    chords = [minor(55), major(51), major(58), major(53)] * 2
    loop = Loop(beat * 4 * len(chords))
    line = [(0, 0), (0.75, 0), (1.25, 12), (2, 7), (2.5, 10), (3, 12), (3.5, 7)]
    for bar, ch in enumerate(chords):
        at = bar * 4 * beat
        for b, up in line:
            loop.add(bass(ch[0] - 24 + up, beat * 0.32, 1100), at + b * beat, 0.55)
        for b in (0.5, 1.5, 2.75, 3.5):
            loop.add(brass([n + 12 for n in ch], beat * 0.28, 0.07), at + b * beat, 0.24, pan=-0.3)
        loop.add(pad(ch, 4 * beat + 0.2, 1100), at, 0.2)
        if bar % 2 == 1:
            for i, note in enumerate((ch[2] + 12, ch[0] + 24, ch[1] + 24, ch[2] + 24)):
                loop.add(pluck(note, 0.3, 0.1), at + (2 + i * 0.25) * beat, 0.24, pan=0.5)
    groove(loop, beat, len(chords), kicks=(0, 1.75, 2.5), snares=(1, 3), hats=0.25, k=0.65, s=0.3, h=0.07, snare_sound=clap())
    return loop


def final_music():
    beat = 60 / 92
    chords = [minor(48), minor(48), major(44), major(43), minor(48), major(51), major(44), major(43)]
    loop = Loop(beat * 4 * len(chords))
    for bar, ch in enumerate(chords):
        at = bar * 4 * beat
        loop.add(pad([ch[0], ch[1], ch[2], ch[0] + 12], 4 * beat + 0.5, 900 + 120 * bar, 0.8), at, 0.55)
        loop.add(bass(ch[0] - 12, 4 * beat, 260), at, 0.45)
        for b in (0, 0.5, 2, 2.5):
            loop.add(timpani(ch[0] - 12, 0.7), at + b * beat, 0.55 if b in (0, 2) else 0.3)
        for i in range(8):
            loop.add(pluck(ch[0] + 24 if i % 2 == 0 else ch[2] + 12, 0.2, 0.05, 1600), at + i * 0.5 * beat, 0.16,
                     pan=-0.4 if i % 2 else 0.4)
        if bar in (3, 7):
            for i in range(12):
                loop.add(timpani(ch[0] - 12, 0.4), at + 3 * beat + i * beat / 12, 0.14 + 0.03 * i)
    for start, note, dur in [(4, 75, 3), (8, 72, 2), (10, 74, 2), (12, 79, 4), (20, 75, 2), (22, 77, 2), (24, 80, 3), (28, 79, 4)]:
        loop.add(brass([note - 12], dur * beat, None), start * beat, 0.3)
    loop.echo(beat * 1.5, 0.2)
    return loop


def suspense_music():
    beat = 60 / 90
    loop = Loop(beat * 8)
    loop.add(pad([45, 46, 52], beat * 8 + 0.4, 700, 0.5), 0, 0.5)
    for i in range(16):
        loop.add(hat(0.05, 0.008), i * beat * 0.5, 0.22 if i % 2 == 0 else 0.12, pan=0.5 if i % 2 else -0.5)
        loop.add(pluck(81 if i % 2 == 0 else 80, 0.18, 0.04, 1800), i * beat * 0.5, 0.1)
    for b in (0, 0.4, 4, 4.4):
        loop.add(timpani(33, 0.6), b * beat, 0.55)
    return loop


def board_music():
    beat = 60 / 116
    chords = [major(60), major(65), major(67), major(65)]
    loop = Loop(beat * 4 * len(chords))
    for bar, ch in enumerate(chords):
        at = bar * 4 * beat
        for i in range(8):
            loop.add(bass(ch[0] - 24 + (12 if i % 2 else 0), beat * 0.4, 800), at + i * 0.5 * beat, 0.4)
        for b in (0, 1.5, 2.5):
            loop.add(brass(ch, beat * 0.45, 0.15), at + b * beat, 0.34)
        for i, note in enumerate((ch[0] + 12, ch[1] + 12, ch[2] + 12, ch[0] + 24) * 2):
            loop.add(bell(note, 0.5, 0.12), at + i * 0.5 * beat, 0.12, pan=0.4 if i % 2 else -0.4)
    groove(loop, beat, len(chords), k=0.6, s=0.28, h=0.09)
    return loop


def victory_music():
    beat = 60 / 120
    chords = [major(60), major(65), major(55), major(60), minor(57), major(65), major(67), major(60)]
    loop = Loop(beat * 4 * len(chords))
    for bar, ch in enumerate(chords):
        at = bar * 4 * beat
        loop.add(pad([n + 12 for n in ch], 4 * beat + 0.3, 2600, 0.1), at, 0.3)
        for i in range(8):
            loop.add(bass(ch[0] - 24 + (7 if i % 4 == 2 else 0), beat * 0.45, 900), at + i * 0.5 * beat, 0.45)
        for i in range(16):
            loop.add(bell((ch + [ch[0] + 12])[i % 4] + 24, 0.4, 0.1), at + i * 0.25 * beat, 0.07, pan=np.sin(i))
    tune = [(0, 72, .75), (.75, 72, .25), (1, 76, 1), (2, 79, 2), (4, 81, 1.5), (5.5, 77, .5), (6, 81, 2), (8, 79, 1),
            (9, 74, 1), (10, 79, 2), (12, 84, 3), (16, 81, .75), (16.75, 81, .25), (17, 84, 1), (18, 88, 2),
            (20, 86, 1.5), (21.5, 84, .5), (22, 81, 2), (24, 83, 1), (25, 86, 1), (26, 91, 2), (28, 96, 3.5)]
    for start, note, dur in tune:
        loop.add(brass([note - 12, note - 24], dur * beat, None), start * beat, 0.55)
    groove(loop, beat, len(chords), kicks=(0, 2), snares=(1, 3), hats=0.5, k=0.7, s=0.36, h=0.11)
    for bar in (0, 4):
        loop.add(cymbal(), bar * 4 * beat, 0.3)
    return loop


def theme_sting():
    loop = Loop(5.6, wrap=False)
    for i in range(22):
        loop.add(timpani(36, 0.35), i * 0.052, 0.08 + 0.022 * i)
    for i, note in enumerate((60, 64, 67, 72, 76, 79)):
        loop.add(pluck(note + 12, 0.5, 0.18), 0.15 + i * 0.16, 0.28, pan=-0.6 + i * 0.24)
    for at, ch, dur in ((1.2, major(60), 0.28), (1.55, major(60), 0.28), (1.9, major(65), 0.5), (2.5, major(67), 0.45)):
        loop.add(brass(ch + [ch[0] - 12], dur, None), at, 0.75)
        loop.add(kick(), at, 0.7)
    loop.add(brass([48, 60, 64, 67, 72, 79], 2.4, 1.6), 3.05, 1.0)
    loop.add(cymbal(2.4), 3.05, 0.45)
    loop.add(timpani(36, 1.6), 3.05, 0.9)
    for i, note in enumerate((84, 88, 91, 96)):
        loop.add(bell(note, 1.6), 3.1 + i * 0.09, 0.22, pan=0.5 - i * 0.3)
    loop.echo(0.19, 0.22)
    return loop


# ---- effects -----------------------------------------------------------------------------------

def seq(parts, length):
    out = np.zeros(int(SR * length))
    for at, sound, gain in parts:
        s = int(at * SR)
        end = min(len(out), s + len(sound))
        out[s:end] += sound[: end - s] * gain
    return out


def sweep(length, lo, hi, rising=True):
    """Filtered noise whose band moves, built from overlapping slices."""
    n = int(SR * length)
    out = np.zeros(n)
    step = n // 24
    for i in range(24):
        frac = i / 23 if rising else 1 - i / 23
        centre = lo * (hi / lo) ** frac
        chunk = filt(noise(step * 2), "band", [centre * 0.7, min(centre * 1.4, SR / 2 - 100)]) * np.hanning(step * 2)
        s = i * step
        end = min(n, s + step * 2)
        out[s:end] += chunk[: end - s]
    return out


def applause(length=4.0):
    n = int(SR * length)
    out = np.zeros(n)
    shape = np.minimum(1, t(length) * 2.5) * np.clip((length - t(length)) / 1.4, 0, 1)
    for _ in range(int(length * 190)):
        s = int(RNG.random() * (n - 2000))
        centre = RNG.uniform(900, 2800)
        c = filt(noise(1200), "band", [centre * 0.7, centre * 1.5]) * env(1200, 0.001, 0.005)
        out[s:s + 1200] += c * RNG.uniform(0.3, 1.0)
    return out * shape


def thunder():
    length = 2.2
    n = int(SR * length)
    crack = filt(noise(n), "high", 1500) * env(n, 0.001, 0.07)
    rumble = filt(noise(n), "low", 160, 4) * env(n, 0.05, 0.6) * (1 + 0.6 * sine(7, n))
    zap = saw(900 * np.exp(-t(length) * 9) + 60, n) * env(n, 0.002, 0.12)
    return crack * 0.8 + rumble * 4.0 + filt(zap, "low", 3000) * 0.4


def drumroll(length=2.4):
    hits = []
    at = 0.0
    while at < length - 0.45:
        hits.append((at, snare(0.09), 0.18 + 0.5 * (at / length) ** 2))
        at += 0.042 + RNG.random() * 0.006
    hits += [(length - 0.42, kick(), 1.0), (length - 0.42, cymbal(0.42), 0.7)]
    return seq(hits, length)


def effects():
    n = lambda length: int(SR * length)
    return {
        "sfx_move": (pluck(88, 0.07, 0.02, 5000), 0.35),
        "sfx_select": (seq([(0, pluck(79, 0.12, 0.05), 0.8), (0.06, pluck(86, 0.18, 0.07), 1.0)], 0.26), 0.6),
        "sfx_back": (seq([(0, pluck(79, 0.12, 0.05), 0.8), (0.06, pluck(72, 0.18, 0.07), 1.0)], 0.26), 0.5),
        "sfx_lock": (seq([(0, kick(0.2), 0.7), (0.0, bell(72, 0.5, 0.12), 0.6), (0.07, bell(84, 0.5, 0.14), 0.5)], 0.6), 0.75),
        "sfx_correct": (seq([(i * 0.085, bell(note, 0.9, 0.3), 0.7) for i, note in enumerate((72, 76, 79, 84))]
                            + [(0.34, bell(88, 0.9, 0.35), 0.5)], 1.3), 0.85),
        "sfx_wrong": (seq([(0, brass([55, 58], 0.28, 0.2), 0.8), (0.24, brass([50, 53], 0.55, 0.25), 0.9)], 0.85), 0.55),
        "sfx_tick": (filt(noise(n(0.045)), "band", [2500, 5000]) * env(n(0.045), 0.001, 0.006) + sine(1400, n(0.045)) * env(n(0.045), 0.001, 0.008), 0.6),
        "sfx_timeup": (seq([(0, bell(55, 1.4, 0.45), 0.9), (0, bell(56, 1.4, 0.4), 0.5), (0, kick(), 0.6)], 1.4), 0.75),
        "sfx_score": (seq([(i * 0.045, bell(84 + note, 0.35, 0.08), 0.6) for i, note in enumerate((0, 2, 4, 7, 9, 12, 16))], 0.7), 0.6),
        "sfx_streak": (seq([(0, sweep(0.6, 400, 7000), 1.6)] + [(0.3 + i * 0.05, bell(79 + note, 0.6, 0.18), 0.55)
                           for i, note in enumerate((0, 5, 9, 12, 17))], 1.2), 0.75),
        "sfx_whoosh": (sweep(0.55, 250, 4500), 0.6),
        "sfx_reveal": (seq([(0, sweep(0.9, 200, 6000), 1.0), (0, saw(np.linspace(110, 440, n(0.9)), n(0.9)) * env(n(0.9), 0.7, None, 0.05) * 0.18, 1.0)], 0.95), 0.6),
        "sfx_join": (seq([(0, marimba(67), 0.8), (0.08, marimba(74), 0.8), (0.16, marimba(79), 1.0)], 0.6), 0.7),
        "sfx_crown": (seq([(i * 0.11, bell(note, 1.2, 0.4), 0.6) for i, note in enumerate((76, 81, 85, 88))], 1.6), 0.75),
        "sfx_turn": (seq([(0, marimba(72), 0.9), (0.14, marimba(79), 1.0), (0.14, bell(91, 0.6, 0.15), 0.3)], 0.8), 0.7),
        "sfx_go": (seq([(0, brass([72, 76, 79], 0.35, 0.2), 1.0), (0, kick(), 0.7)], 0.45), 0.7),
        "sfx_thunder": (thunder(), 0.85),
        "sfx_drumroll": (drumroll(), 0.8),
        "sfx_applause": (applause(), 0.75),
    }


MUSIC = {
    "music_menu": menu_music,
    "music_brain": brain_music,
    "music_lightning": lambda: lightning_music(138, False),
    "music_lightning_fast": lambda: lightning_music(166, True),
    "music_picture": picture_music,
    "music_choice": choice_music,
    "music_final": final_music,
    "music_suspense": suspense_music,
    "music_board": board_music,
    "music_victory": victory_music,
}


def main():
    total = 0
    for name, make in MUSIC.items():
        total += os.path.getsize(save(name, make(), peak=0.8))
    total += os.path.getsize(save("music_theme", theme_sting(), peak=0.9, quality=4))
    for name, (sound, peak) in effects().items():
        total += os.path.getsize(save(name, sound, peak=peak))
    print(f"{len(MUSIC) + 1} pieces of music and {len(effects())} effects, {total / 1024 / 1024:.1f} MB")


if __name__ == "__main__":
    main()
