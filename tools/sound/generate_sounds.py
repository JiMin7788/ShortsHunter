"""ShortsHunter alarm sounds — tones 100 % synthesized here (no samples, no copyrighted audio). TEMPORARY SET (v1):
the human will replace it; see docs/06_SOUND.md for the asset contract. Run from the repo root:
    python tools/sound/generate_sounds.py
en voice lines come from tools/sound/voice/en_{intro,unlock}.wav (Windows TTS placeholders; replace with recordings).
ko is a meme-voice medley (FIX7) built from tools/sound/voice/ko_medley/<word>_<n>.wav (the human's recordings,
voice-converted, already level-matched and processed dry: no reverb / echo).
Writes app/src/main/res/raw{,-ko,-en}/siren*.wav and ios/Resources/{siren,siren_loop,unlock_fanfare}.wav."""
import os, wave
import numpy as np

SR = 44100
ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), '..', '..'))
VOICE = os.path.join(ROOT, 'tools', 'sound', 'voice')
rng = np.random.default_rng(7)


def t(sec):
    return np.arange(int(SR * sec)) / SR


def osc(freq, wave_='saw'):
    """freq: array of instantaneous Hz. Band-limited-ish saw via additive harmonics."""
    phase = 2 * np.pi * np.cumsum(freq) / SR
    if wave_ == 'sine':
        return np.sin(phase)
    if wave_ == 'square':
        return np.tanh(4 * np.sin(phase))
    out = np.zeros_like(phase)
    for k in range(1, 9):
        out += ((-1) ** (k + 1)) * np.sin(k * phase) / k
    return out * 0.6


def env(n, a=0.005, r=0.02):
    e = np.ones(n)
    na, nr = int(SR * a), int(SR * r)
    if na: e[:na] = np.linspace(0, 1, na)
    if nr: e[-nr:] = np.linspace(1, 0, nr)
    return e


def kazoo(sig):
    """Nasal 'kazoo' colour: emphasise ~1.2 kHz and 2.6 kHz formants with simple resonators."""
    out = sig.copy()
    for fc, q, g in ((1200, 6, 0.8), (2600, 8, 0.5)):
        w = 2 * np.pi * fc / SR
        r = 1 - w / (2 * q)
        y = np.zeros_like(sig)
        y1 = y2 = 0.0
        a1, a2 = 2 * r * np.cos(w), -r * r
        for i, x in enumerate(sig):
            y0 = x + a1 * y1 + a2 * y2
            y[i] = y0
            y2, y1 = y1, y0
        out += g * y / (np.max(np.abs(y)) + 1e-9)
    return out


def norm(x, peak=0.95):
    return x * (peak / (np.max(np.abs(x)) + 1e-9))


def save(path, x):
    x = np.clip(x, -1, 1)
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with wave.open(path, 'wb') as w:
        w.setnchannels(1); w.setsampwidth(2); w.setframerate(SR)
        w.writeframes((x * 32767).astype(np.int16).tobytes())


def load(path):
    with wave.open(path, 'rb') as w:
        d = np.frombuffer(w.readframes(w.getnframes()), dtype=np.int16).astype(np.float64) / 32768
        return d, w.getframerate()


def resample(x, factor):
    """factor > 1 = faster + higher (chipmunk); < 1 = slower + lower (deflating)."""
    idx = np.arange(0, len(x) - 1, factor)
    return np.interp(idx, np.arange(len(x)), x)


def megaphone(x):
    X = np.fft.rfft(x)
    f = np.fft.rfftfreq(len(x), 1 / SR)
    X[(f < 450) | (f > 3200)] *= 0.05
    y = np.fft.irfft(X, len(x))
    y = np.tanh(3.5 * norm(y))
    return norm(y, 0.9)


# --- A: "확성기 경찰차" hi-lo two-tone with kazoo colour + cartoon boing at loop end ---
def siren_a():
    parts = []
    for f0 in (960, 760, 960, 760):
        n = int(SR * 0.42)
        vib = 1 + 0.012 * np.sin(2 * np.pi * 7 * t(0.42))
        s = osc(np.full(n, f0) * vib) * env(n, 0.004, 0.01)
        parts.append(s)
    boing_t = t(0.32)
    boing_f = 420 + 900 * np.exp(-boing_t * 9) * (1 + 0.35 * np.sin(2 * np.pi * 26 * boing_t))
    parts.append(osc(boing_f, 'square') * env(len(boing_t), 0.002, 0.06) * 0.9)
    return norm(kazoo(np.concatenate(parts)))


# --- B: slide-whistle wail: up-down glide with wobble, two layers a fifth apart ---
def siren_b():
    T = t(2.0)
    glide = 650 + 750 * (0.5 - 0.5 * np.cos(2 * np.pi * T / 1.0))
    wob = 1 + 0.02 * np.sin(2 * np.pi * 9 * T)
    s = osc(glide * wob, 'sine') + 0.5 * osc(glide * 1.5 * wob, 'saw')
    return norm(kazoo(s) * env(len(T), 0.01, 0.01))


# --- C: clown-horn honk pattern "빵 빵 빠바빵" ---
def siren_c():
    pattern = [(0.0, 0.18, 520), (0.25, 0.18, 520), (0.55, 0.1, 620), (0.68, 0.1, 620), (0.81, 0.32, 780)]
    total = np.zeros(int(SR * 1.4))
    for start, dur, f in pattern:
        n = int(SR * dur)
        bend = f * (1 + 0.06 * np.exp(-t(dur) * 30))
        h = osc(bend, 'square') * env(n, 0.003, 0.03) + 0.4 * rng.normal(0, 0.05, n)
        i = int(SR * start)
        total[i:i + n] += h
    return norm(kazoo(total))


def fanfare():
    notes = [(523, 0.12), (659, 0.12), (784, 0.12), (1047, 0.45)]
    out = []
    for f, d in notes:
        n = int(SR * d)
        out.append((osc(np.full(n, f), 'square') * 0.6 + osc(np.full(n, f * 2), 'sine') * 0.3) * env(n, 0.003, 0.05))
    chord_t = t(0.6)
    chord = sum(osc(np.full(len(chord_t), f), 'square') for f in (523, 659, 784, 1047)) * np.exp(-chord_t * 3)
    out.append(chord * 0.5)
    return norm(np.concatenate(out))


def silence(sec):
    return np.zeros(int(SR * sec))




def attention():
    """Language-neutral intro: two rising 'whoop' calls (used where no voice line exists: ja, zh, iOS)."""
    parts = []
    for _ in range(2):
        tt = t(0.45)
        f = 500 + 1100 * (tt / 0.45) ** 1.5
        parts.append(osc(f, 'saw') * env(len(tt), 0.005, 0.05))
        parts.append(silence(0.08))
    return norm(kazoo(np.concatenate(parts)))


# --- ko: meme medley (FIX7). 60 s loop; a word starts exactly on every 5 s cue (SirenPlayer starts at a random cue) ---
MEDLEY_WORDS = ('eom', 'aye', 'anyo', 'yoi', 'gr', 't1')
MEDLEY_CUE, MEDLEY_CUES = 5.0, 12
MEDLEY_GAP_MIN, MEDLEY_GAP_MAX = 0.12, 0.35


def medley_takes():
    d = os.path.join(VOICE, 'ko_medley')
    takes = {w: [] for w in MEDLEY_WORDS}
    for name in sorted(os.listdir(d)):
        word = name.rsplit('_', 1)[0]
        if word in takes:
            takes[word].append(load(os.path.join(d, name))[0])
    return takes


def medley_slot(takes, r, not_first):
    """Takes for one cue slot: no word twice in a row, gaps in GAP_MIN..GAP_MAX (leftover spread evenly)."""
    best = None
    for _ in range(4000):
        seq, last, used = [], not_first, 0.0
        while True:
            w = str(r.choice([k for k in MEDLEY_WORDS if k != last]))
            i = int(r.integers(len(takes[w])))
            d = len(takes[w][i]) / SR
            if used + d + MEDLEY_GAP_MIN > MEDLEY_CUE:
                break
            seq.append((w, i)); used += d + MEDLEY_GAP_MIN; last = w
        if not seq:
            continue
        gap = MEDLEY_GAP_MIN + (MEDLEY_CUE - used) / len(seq)
        if gap <= MEDLEY_GAP_MAX and (best is None or abs(gap - 0.2) < abs(best[1] - 0.2)):
            best = (seq, gap)
    assert best, 'medley slot could not be filled'
    return best


def medley(takes, seed=60):
    r = np.random.default_rng(seed)
    slots, last = [], None
    while len(slots) < MEDLEY_CUES:
        seq, gap = medley_slot(takes, r, last)
        if len(slots) == MEDLEY_CUES - 1 and seq[-1][0] == slots[0][0][0][0]:
            continue  # loop seam: the last word differs from the first
        slots.append((seq, gap)); last = seq[-1][0]
    n = int(SR * MEDLEY_CUE)
    out = []
    for seq, gap in slots:
        part = np.concatenate([np.concatenate([takes[w][i], silence(gap)]) for w, i in seq])
        out.append(np.pad(part, (0, max(0, n - len(part))))[:n])  # exactly 5 s per slot
    return norm(np.concatenate(out), 0.94)


def main():
    loop = siren_a()
    whoop = attention()
    fan = fanfare()
    raw = os.path.join(ROOT, 'app', 'src', 'main', 'res')
    # Default (and ja / zh-Hans / zh-Hant): no voice.
    save(os.path.join(raw, 'raw', 'siren.wav'), loop)
    save(os.path.join(raw, 'raw', 'siren_intro.wav'), whoop)
    save(os.path.join(raw, 'raw', 'siren_unlock.wav'), fan)
    intro, _ = load(os.path.join(VOICE, 'en_intro.wav'))
    unlock, _ = load(os.path.join(VOICE, 'en_unlock.wav'))
    save(os.path.join(raw, 'raw-en', 'siren_intro.wav'), megaphone(resample(intro, 1.08)))
    save(os.path.join(raw, 'raw-en', 'siren_unlock.wav'),
         norm(np.concatenate([fan, silence(0.1), megaphone(resample(unlock, 1.08))])))
    # ko (FIX7): the medley is the whole alarm: no intro, no unlock sound (res/values-ko/sound.xml turns both off).
    save(os.path.join(raw, 'raw-ko', 'siren.wav'), medley(medley_takes()))
    ios = os.path.join(ROOT, 'ios', 'Resources')
    save(os.path.join(ios, 'siren.wav'), norm(np.concatenate([whoop, loop, loop, loop])))  # notification, < 30 s
    save(os.path.join(ios, 'siren_loop.wav'), loop)                                      # walking screen loop
    save(os.path.join(ios, 'unlock_fanfare.wav'), fan)
    print('sounds written')


if __name__ == '__main__':
    main()
