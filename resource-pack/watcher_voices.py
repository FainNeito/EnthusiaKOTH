"""Makes the Watcher's voice for the Crown KOTH: lines nobody ever said, cut together from recordings of one real person.

    python watcher_voices.py <recordings.json> <output pack folder>     (needs numpy and imageio-ffmpeg)

recordings.json lists the sound files and where each word is in them; it, the recordings and what this makes are private and
stay out of this repository. Its shape:
    {"sources": {"a": "narration.wav"}, "lines": {"there_you_are": {"words": [["a", 1.20, 1.95, 1.0, 0.1], ...], ...}},
     "croaks": [["a", 1.60, 1.80], ...], "whispers": [["a", 4.0, 5.5], ...], "earned": "last_watch.ogg"}
"earned" is The Last Watch's advancement sound from Enthusia-Pack. It is quiet, and the game cannot play a file louder than
it is, so a louder copy is made here. It may be left out.
A word is [source, start, end, how many times slower, silence after it], in seconds, and may end with one of the moods in TONES.
A line may have a "seed", which settles the moods left open.

How it is meant to feel: something that has a person's voice and not the knack of using it. The words are right and the
timing is not, each word is in a different mood from the one before, and some lines never end: the last word runs down
into a throat rattling. Take the words of a line from different sentences: one that was already a sentence sounds like a
person. It is never squeezed or dropped an octave; that only ever sounds like a cartoon. The rattle is the same voice too:
single beats of the vocal cords, spread too far apart for a living one. Everything sits on a worn tape that starts just
before he speaks and is cut off just after.
"""
import json, os, subprocess, sys
import numpy as np
import imageio_ffmpeg

RATE = 44100
FFMPEG = imageio_ffmpeg.get_ffmpeg_exe()


def load(path):
    raw = subprocess.run([FFMPEG, '-v', 'error', '-i', path, '-ac', '1', '-ar', str(RATE), '-f', 'f32le', '-'], capture_output=True, check=True).stdout
    return np.frombuffer(raw, np.float32).astype(float)


def save(x, path):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    subprocess.run([FFMPEG, '-v', 'error', '-y', '-f', 'f32le', '-ar', str(RATE), '-ac', str(x.ndim), '-i', '-', '-map_metadata', '-1', '-c:a', 'libvorbis', '-q:a', '5', path],
                   input=x.astype(np.float32).tobytes(), check=True)


def norm(x, peak=1.0): return x * peak / (np.abs(x).max() or 1)


def band(x, low, high, steep=4):
    n = len(x) + RATE // 4; s = np.fft.rfft(x, n); f = np.maximum(np.fft.rfftfreq(n, 1 / RATE), 1)
    return np.fft.irfft(s / np.sqrt((1 + (low / f) ** (2 * steep)) * (1 + (f / high) ** (2 * steep))), n)[:len(x)]


def smooth(x, n): return np.convolve(x, np.hanning(n + 2)[1:-1] / np.hanning(n + 2).sum(), 'same')


def add(out, x, at):
    at = int(at); a, b = max(0, at), min(len(out), at + len(x))
    if b > a: out[a:b] += x[a - at:b - at]


# --- finding the beats of the voice ---------------------------------------------------------------------------------

class Voice:
    """A stretch of recording with every beat of the vocal cords marked."""

    def __init__(self, x):
        self.x = x; low = band(x, 60, 900, 3); hop = 220; size = 1764
        steps = range(0, max(1, len(x) - size), hop); periods, sure = [], []
        for i in steps:
            s = low[i:i + size] * np.hanning(size); a = np.fft.irfft(np.abs(np.fft.rfft(s, 4096)) ** 2)
            lo, hi = RATE // 230, RATE // 68; k = lo + a[lo:hi].argmax(); periods.append(k); sure.append(a[k] / (a[0] or 1) * size / (size - k * .5))
        loud = np.array([np.sqrt(np.mean(x[i:i + size] ** 2)) for i in steps]); periods = np.array(periods, float); sure = np.array(sure)
        good = (sure > .42) & (loud > .12 * loud.max()); middle = np.median(periods[good]) if good.any() else RATE / 125
        periods = np.where(abs(np.log2(periods / middle)) > .55, middle, periods)
        self.period = lambda t: float(np.interp(t, np.array(list(steps)) + size / 2, periods)); self.middle = middle
        self.voiced = lambda t: bool(good[min(len(good) - 1, max(0, int((t - size / 2) / hop)))])
        self.marks, t = [], 0.0
        while t < len(x):
            p = self.period(t)
            if not self.voiced(t): self.marks.append((int(t), 220, False)); t += 220; continue
            a, b = int(max(0, t - p * .35)), int(min(len(x), t + p * .35)); k = a + int(np.abs(low[a:b]).argmax()) if b > a + 1 else int(t)
            if self.marks and k <= self.marks[-1][0] + 40: k = int(t)
            self.marks.append((k, int(p), True)); t = k + p
        self.at = np.array([m[0] for m in self.marks])

    def beat(self, t): return self.marks[int(np.abs(self.at - t).argmin())]

    def grain(self, mark, throat, decay=1.0):
        """One beat, with the size of the throat changed a little but not the pitch."""
        k, p, _ = mark; left, right = p, int(p * decay)
        s = np.arange(-left, right) * throat; s = s[(s > -left) & (s < right)] if throat > 1 else s
        y = np.interp(k + s, np.arange(len(self.x)), self.x, left=0, right=0); n = (s < 0).sum()
        return y * np.concatenate([np.hanning(2 * n + 1)[:n], np.hanning(2 * (len(s) - n) + 1)[-(len(s) - n):]]), n


def trim(x, a, b):
    """Moves a cut to the quietest instant close by, so it lands between sounds rather than in one."""
    e = smooth(np.abs(x[max(0, a - 1500):b + 1500]), 400); o = max(0, a - 1500)
    pick = lambda c, r: o + max(0, c - o - r) + int(e[max(0, c - o - r):c - o + r].argmin())
    return pick(a, 1100), pick(b, 1300)


# --- speaking -------------------------------------------------------------------------------------------------------

# Every word is said by the same person in a different mood, and no two neighbours agree: pitch, how much of the real tune
# is kept (below zero it is upside down, so he rises where a person would fall), a slide in semitones across the word,
# the size of the throat, where it seems to be said, and how loud.
LOW = {'flat': (.86, .1, 0, .94, 'near', 1.0), 'dead': (.81, 0, -1.5, .93, 'hall', 1.05), 'machine': (.98, 0, 0, .96, 'phone', 1.0)}
HIGH = {'cheerful': (1.2, 1.5, 1.5, 1.0, 'near', .9), 'asking': (1.08, -.8, 5, .97, 'phone', 1.0), 'pleading': (1.24, .6, -5, 1.02, 'hall', .85)}
ODD = {'breath': (1.0, 1, 0, .96, 'breath', .8), 'mash': (.9, .3, 0, .95, 'mash', 1.0)}
TONES = {**LOW, **HIGH, **ODD}


def moods(words, rng):
    """A mood for each word that has none of its own: low against high all the way along, with one odd one in longer lines."""
    names, high = [], bool(rng.integers(2)); odd = int(rng.integers(1, len(words) - 1)) if len(words) > 3 else -1
    for i, word in enumerate(words):
        group = HIGH if high else LOW; high = not high
        options = [n for n in (ODD if i == odd else group) if n not in names[-2:]]
        names.append(word[5] if len(word) > 5 else options[rng.integers(len(options))])
    return names


def utter(voice, base, length, slower, mood, rng, room_after=0.0, top=178):
    pitch, tune, slide, throat, place, loud = mood; total = length * slower; out = np.zeros(int(total + room_after + RATE * .1)); t = 0.0
    while t < total:
        where = t / total; k, p, voiced = voice.beat(base + where * length); grain, n = voice.grain((k, p, voiced), throat); add(out, grain, t - n + 100)
        if voiced: t += RATE / np.clip(pitch * 118 * (voice.middle / p) ** tune * 2 ** (slide * (where - .4) / 12), 84, top) * (1 + .012 * rng.standard_normal())
        else: t += 220 * (slower if slower > 1.3 else 1)
    return out[100:]


def speak(sources, words, rng, dies=True):
    """The line, the wrong way: each word from another day, in another mood, and the last one running down."""
    pieces = []
    for number, (word, name) in enumerate(zip(words, moods(words, rng))):
        source, start, end, slower, gap = word[:5]; mood = TONES[name]; place = mood[4]
        x = sources[source]; a, b = trim(x, int(start * RATE), int(end * RATE)); pad = 2200; last = number == len(words) - 1
        voice = Voice(x[max(0, a - pad):b + pad]); base = min(pad, a); length = b - a; total = int(length * slower); tail = RATE * (1.6 if last and dies else gap)
        body = utter(voice, base, length, slower, mood, rng, tail)
        if place == 'mash':                                         # both ways of saying it, at once
            other = utter(voice, base, length, slower * 1.05, (1.13, -.6, 2, 1.0, '', 1), rng, tail); n = min(len(body), len(other)); body = body[:n] + .8 * other[:n]
        level = np.sqrt(np.mean(body[:total] ** 2)) or 1
        if place == 'phone': body = band(np.tanh(body / level * 1.2), 380, 2500)
        elif place == 'hall': n = len(body); body = room(body, .9, 200, 2600, rng, .5)[:n]
        elif place == 'breath': body = air(body, rng, .6)
        gain = .13 * mood[5] / (np.sqrt(np.mean(body[:total] ** 2)) or 1); body = body * gain
        if last and dies: body = rundown(body, voice, base, length, total, mood[3], .13 / level, rng)
        # Cut like tape: whatever was still ringing stops where the next word starts.
        fade = 130; body = body[:total + int(RATE * 1.5 if last and dies else gap * RATE)]
        body[:fade] *= np.linspace(0, 1, fade); body[-fade:] *= np.linspace(1, 0, fade); pieces.append(body)
    return np.concatenate(pieces)


def rundown(body, voice, base, length, total, throat, gain, rng):
    """The last sound does not end. It comes apart into separate beats, slower and slower."""
    beats = [m for m in voice.marks if m[2] and base + length * .3 < m[0] < base + length * .93]
    if not beats: return body
    loud = max(beats, key=lambda m: np.abs(voice.x[m[0] - 60:m[0] + 60]).max()); near = sorted(beats, key=lambda m: abs(m[0] - loud[0]))[:4]
    t = total - 300; rate = 58.0; strength = .95
    while rate > 13 and t < len(body) - 3000:
        grain, n = voice.grain(near[rng.integers(len(near))], throat, 2.2); add(body, grain * gain * strength * (.6 + .5 * rng.random()), t - n)
        if rng.random() < .3: add(body, grain * gain * strength * .45, t - n + RATE * (.006 + .004 * rng.random()))   # the cords slap twice
        t += RATE / rate * (1 + .28 * rng.standard_normal()); rate *= .945; strength *= .965
    return body


def croak(sources, spots, seconds, rng, shape):
    """A throat with nothing pushing air through it. [shape] is beats a second, from the start to the end."""
    out = np.zeros(int((seconds + .4) * RATE)); voices = []
    for name, a, b in spots:
        v = Voice(sources[name][int(a * RATE) - 3000:int(b * RATE) + 3000]); inside = [m for m in v.marks if m[2] and 3000 < m[0] < 3000 + (b - a) * RATE]
        if inside: voices.append((v, inside))
    t = .05 * RATE; drift = 0.0
    while t < seconds * RATE:
        w = t / (seconds * RATE); rate = float(np.interp(w * (len(shape) - 1), range(len(shape)), shape)); drift = .9 * drift + .1 * rng.standard_normal()
        # The mouth changes slowly from one vowel to the next while the cords click.
        v, beats = voices[min(len(voices) - 1, int(w * len(voices) + .25 * rng.random()))]
        grain, n = v.grain(beats[rng.integers(len(beats))], .97 + .05 * np.sin(5 * w), 2.6)
        g = norm(grain) * (.55 + .45 * rng.random()) * np.sin(np.pi * min(1, w * 5) / 2) * np.sin(np.pi * min(1, (1 - w) * 4) / 2)
        add(out, g, t - n)
        if rng.random() < .45: add(out, g * .5, t - n + RATE * (.004 + .007 * rng.random()))
        t += RATE / max(9, rate * (1 + .5 * drift)) * (1 + .33 * np.clip(rng.standard_normal(), -2, 2))
        if rng.random() < .045: t += RATE * (.06 + .1 * rng.random())                                                 # it catches
    return norm(out[:int(seconds * RATE)] + .16 * air(out[:int(seconds * RATE)], rng), .8)


def air(x, rng, hold=.9):
    """The same mouth, breathing: noise wearing the shape of the sound."""
    n, hop = 1024, 256; w = np.hanning(n + 1)[:-1]; y = np.concatenate([np.zeros(n), x, np.zeros(n)]); z = rng.standard_normal(len(y)); out = np.zeros(len(y) + n)
    kernel = np.hanning(17) / np.hanning(17).sum(); env = None
    for i in range(0, len(y) - n, hop):
        shape = np.sqrt(np.convolve(np.abs(np.fft.rfft(y[i:i + n] * w)) ** 2, kernel, 'same')); env = shape if env is None else np.maximum(shape, env * hold)
        noise = np.fft.rfft(z[i:i + n] * w); out[i:i + n] += np.fft.irfft(noise / (np.abs(noise).mean() or 1) * env) * w
    return norm(band(out[n:n + len(x)], 500, 6500))


def barrage(sources, spans, seconds, rng, count=95):
    """More people than could be there, all whispering, none of them quite audible. They thicken, then stop at once."""
    n = int(seconds * RATE); out = np.zeros(n)
    for i in range(count):
        name, a, b = spans[rng.integers(len(spans))]; x = sources[name][int(a * RATE):int(b * RATE)]
        said = air(x, rng, .45); speed = .88 + .2 * rng.random(); said = np.interp(np.arange(0, len(said) - 1, speed), np.arange(len(said)), said)
        said = band(said, 500 + 900 * rng.random(), 3500 + 3500 * rng.random(), 2); said /= np.sqrt(np.mean(said ** 2)) or 1
        said[:900] *= np.linspace(0, 1, 900); said[-900:] *= np.linspace(1, 0, 900)
        add(out, said * (.25 + .75 * rng.random() ** 2), n * (1 - (1 - i / count) ** .8) - len(said) * .4)              # a few come close; most do not
    out *= np.minimum(1, np.arange(n) / RATE / 1.2); out[-60:] *= np.linspace(1, 0, 60)
    return out / (np.sqrt(np.mean(out ** 2)) or 1)


def crowd(sources, info, seconds, rng, people=11):
    """His own lines, spoken, mumbled over each other: each voice in a place of its own around the head and none in step, through
    closed mouths and at their own pitch. Two channels, which the game plays inside the head as they are."""
    n = int(seconds * RATE); out = np.zeros((n, 2)); specs = [spec for spec in info['lines'].values()]
    for i in range(people):
        side = np.sin(np.pi * ((i * .618) % 1 - .5)) * .95; near = i % 4 == 0
        close = 1 if near else .4 + .3 * rng.random(); mouth = 1700 + 500 * rng.random() if near else 650 + 450 * rng.random(); at = -.8 * rng.random() * RATE
        while at < n:
            said = band(speak(sources, specs[rng.integers(len(specs))]['words'], rng, dies=False), 130, mouth, 2); said *= close / (np.sqrt(np.mean(said ** 2)) or 1)
            for ear, gain in enumerate((np.sqrt((1 - side) / 2), np.sqrt((1 + side) / 2))):
                row = np.zeros(n); add(row, said, at + (max(0, side) if ear == 0 else max(0, -side)) * .0006 * RATE); out[:, ear] += row * gain
            at += len(said) + rng.random() * .2 * RATE
    # Nobody stands out: whoever gets loud is pulled back among the others.
    level = np.sqrt(smooth(np.mean(out ** 2, 1), RATE // 8)); out /= (level + .3 * level.mean())[:, None]
    out *= np.minimum(1, np.arange(n) / RATE / .9)[:, None]; out[-60:] *= np.linspace(1, 0, 60)[:, None]
    return out / np.sqrt(np.mean(out ** 2))


def lost(x, rng, rise=1.8, after=2.0):
    """The same mumbling rushes in from nothing, is cut off, and something heavy shuts. What is left is the far end of a room."""
    a, b = int(rise * RATE), int(after * RATE); t = np.arange(b) / RATE; out = np.zeros((a + b, 2)); swell = (np.arange(a) / a) ** 2
    shut = np.sin(2 * np.pi * (46 * t + 1.1 * (1 - np.exp(-t * 22)))) * np.exp(-t * 5.5) + .35 * norm(band(rng.standard_normal(b), 60, 420)) * np.exp(-t * 16)
    for ear in range(2):
        voice = x[RATE:RATE + a, ear] * swell; out[:a, ear] = voice
        far = room(band(voice[-RATE // 3:], 180, 1100, 2), 2 * after, 150, 1100, np.random.default_rng(30 + ear), 1)[RATE // 3:]; far = far[:b]
        out[a:a + len(far), ear] += norm(far, 1.5); out[a:, ear] += 2.6 * shut * np.minimum(1, t * 400)
    out[-RATE // 2:] *= np.linspace(1, 0, RATE // 2)[:, None]
    return out


def ceiling(x, peak=.9):
    """Loud, with its loudest moments rounded off instead of broken."""
    knee = .55 * peak; size = np.abs(x); return np.where(size > knee, np.sign(x) * (knee + (peak - knee) * np.tanh((size - knee) / (peak - knee))), x)


def held(sources, spots, seconds, rng):
    """A vowel that never takes a breath: one instant of the voice, held until it is no longer a voice."""
    n = 16384; w = np.hanning(n); size = int(seconds * RATE); out = np.zeros(size + n); shapes = []
    for name, a, b in spots:
        x = sources[name][int(a * RATE):int(b * RATE)]; x = np.tile(x * np.hanning(len(x)), int(np.ceil(n / len(x))))[:n]; shapes.append(np.abs(np.fft.rfft(x * w)))
    for i in range(0, size, n // 4):
        s = shapes[(i // n) % len(shapes)]; out[i:i + n] += np.fft.irfft(s * np.exp(2j * np.pi * rng.random(len(s)))) * w
    return norm(band(out[:size], 110, 1500))


def room(x, seconds, low, high, rng, wet):
    n = int(seconds * RATE); r = band(rng.standard_normal(n) * np.exp(-6.5 * np.arange(n) / n), low, high); size = len(x) + n
    y = np.fft.irfft(np.fft.rfft(x, size) * np.fft.rfft(r, size), size)
    return np.concatenate([x, np.zeros(n)]) * (1 - wet * .4) + norm(y, np.abs(x).max()) * wet


def tape(x, rng, wear, lead=.35, after=.12, low=150, high=4800):
    """Played off something old. The hiss comes up just before him, and stops dead just after."""
    x = np.concatenate([np.zeros(int(lead * RATE)), x, np.zeros(int(after * RATE))]); n = len(x); t = np.arange(n) / RATE
    slow = np.cumsum(rng.standard_normal(n // 2000 + 2)); slow = np.interp(np.arange(n), np.arange(len(slow)) * 2000, slow - np.linspace(slow[0], slow[-1], len(slow)))
    wow = wear * (.0011 * np.sin(2 * np.pi * .8 * t) + .00025 * np.sin(2 * np.pi * 6.7 * t)) + wear * .00012 * slow
    x = np.interp(np.arange(n) - wow * RATE, np.arange(n), x)
    lost = np.ones(n)
    for _ in range(rng.poisson(wear * n / RATE * .5)):
        a = rng.integers(0, n); lost[a:a + int(RATE * (.02 + .05 * rng.random()))] = .25
    x = band(np.tanh(1.7 * x * smooth(lost, 500)) / 1.2, low, high)
    hiss = band(rng.standard_normal(n), 900, 7000); hiss *= .0045 * wear / np.std(hiss); hum = .0035 * wear * (np.sin(2 * np.pi * 60 * t) + .6 * np.sin(2 * np.pi * 180 * t))
    rise = np.minimum(1, t / (lead * .8)); y = x + (hiss + hum) * rise; y[-90:] *= np.linspace(1, 0, 90)
    return y


# --- putting it together --------------------------------------------------------------------------------------------

def finish(x, loud=.105, peak=.86):
    """Levels the lines with each other without flattening them."""
    active = x[np.abs(x) > .02 * np.abs(x).max()]; x = x * loud / (np.sqrt(np.mean(active ** 2)) or 1)
    x = np.where(np.abs(x) > .6, np.sign(x) * (.6 + .4 * np.tanh((np.abs(x) - .6) / .4)), x)
    return x * min(1, peak / (np.abs(x).max() or 1))


def line(sources, spec, croaks, rng):
    """One finished line. Its "end" is cut or rundown; "echo", "breath" and "wear" say how much room, breath and tape."""
    end = spec.get('end', 'cut'); said = speak(sources, spec['words'], rng, dies=end == 'rundown')
    if spec.get('stutter'):                                         # the same piece of tape, twice, before he gets it out
        n = int(spec['stutter'] * RATE); bit = said[:n].copy(); bit[-200:] *= np.linspace(1, 0, 200); said = np.concatenate([bit, np.zeros(int(.09 * RATE)), bit, np.zeros(int(.21 * RATE)), said])
    n = len(said); breath = spec.get('breath', .06)
    if breath: said = said + np.concatenate([np.zeros(int(.07 * RATE)), air(said, rng) * breath])[:n]                 # something breathes the words a moment late
    if spec.get('held', 0): said = said + held(sources, croaks, n / RATE + .01, rng)[:n] * spec.get('held', 0) * np.linspace(.15, 1, n) ** 1.5
    if spec.get('echo', .06): said = room(said, spec.get('size', .35), 200, 3000, rng, spec.get('echo', .06))
    wear = spec.get('wear', .35); return finish(tape(said, rng, wear, lead=.35 if wear else .03, high=4800 if wear else 7500))


def laugh(sources, vowels, rng):
    """He loses it. Built the way laughing works: each bout is one breath let out in pieces, on one open vowel. Every ha is a
    puff of air that the voice only just catches, starts a little sharp and falls; along the bout they sink, weaken and turn
    to air, until he has to drag the next breath in."""
    n = int(12 * RATE); voiced, puffs = np.zeros(n), np.zeros(n); shapes = []
    for name, a, b in vowels:
        v = Voice(sources[name][int(a * RATE) - 3000:int(b * RATE) + 3000]); marks = [m for m in v.marks if m[2] and 3000 < m[0] < 3000 + (b - a) * RATE]
        peak = np.median([np.abs(v.x[m[0] - 80:m[0] + 80]).max() for m in marks]); mean = np.zeros(1025)
        for m in marks: mean += np.abs(np.fft.rfft(v.x[m[0] - 1024:m[0] + 1024] * np.hanning(2048))) ** 2
        shape = np.convolve(np.sqrt(mean), np.hanning(25) / np.hanning(25).sum(), 'same'); shapes.append((v, marks, peak, shape / shape.max()))

    def breath(at, seconds, loud, vowel, rise, bright=0.0):
        size = int(seconds * RATE); z = rng.standard_normal(size + 4096); f = np.fft.rfftfreq(len(z), 1 / RATE)
        mouth = np.interp(f, np.linspace(0, RATE / 2, 1025), shapes[vowel][3]) ** .6 * (f > 350) * np.minimum(1, (f / 1400) ** (.4 + bright)) / (1 + (f / 6500) ** 6)
        y = np.fft.irfft(np.fft.rfft(z) * mouth, len(z))[2048:2048 + size]; y /= np.sqrt(np.mean(y ** 2)); w = np.linspace(0, 1, size)
        add(puffs, y * loud * np.minimum(1, w / rise) ** 1.4 * np.minimum(1, (1 - w) / max(.05, 1 - rise)) ** 1.2, at * RATE)

    def ha(at, vowel, pitch, loud, hold, airy):
        v, marks, peak, _ = shapes[vowel]; breath(at - .07, .13, .017 * loud * (.7 + airy), vowel, .5); breath(at, hold + .07, .013 * loud * airy, vowel, .2)
        t, end, k = at * RATE, (at + hold) * RATE, int(rng.integers(len(marks) // 4, 3 * len(marks) // 4)); size = 1 + .03 * rng.standard_normal()
        while t < end:
            w = float(np.clip((t / RATE - at) / hold, 0, 1)); now = pitch * 2 ** ((1.2 * np.exp(-((w - .18) / .16) ** 2) - 3.2 * w ** 1.5) / 12); period = RATE / now
            k = int(np.clip(k + rng.integers(-1, 2), 0, len(marks) - 1)); half = int(min(marks[k][1], period * 1.25)); q = np.arange(-half, half)
            g = np.interp(marks[k][0] + q * size, np.arange(len(v.x)), v.x) * np.hanning(2 * half) / peak
            shape = np.minimum(1, w / .14) ** 1.2 * (1 - w) ** (.7 + .5 * airy)                                      # there at once, gone slowly
            add(voiced, g * loud * shape * .42 * (1 + .1 * rng.standard_normal()), t - half); t += period * (1 + .018 * rng.standard_normal())

    def bout(at, vowel, count, step, high, low, loud, first=.0, wild=.6, hold=.105, fade=.45, airy=(.35, .9)):
        for i in range(count):
            w = i / max(1, count - 1); pitch = high * (low / high) ** (w ** 1.2) * 2 ** (wild * rng.standard_normal() / 12)
            length = first if i == 0 and first else hold * (1.08 - .35 * w) * (1 + .1 * rng.standard_normal())
            ha(at, vowel, pitch, loud * (1 - (1 - fade) * w ** 1.4) * (1 + .1 * rng.standard_normal()), length, airy[0] + (airy[1] - airy[0]) * w)
            at += (length + .1 if i == 0 and first else step * (1 + .16 * w)) * (1 + .045 * rng.standard_normal())
        return at

    def gulp(at, seconds, loud, vowel): breath(at, seconds, .032 * loud, vowel, .72, .7); return at + seconds + .05
    t = bout(.12, 0, 5, .205, 158, 118, .5, hold=.085, airy=(.6, 1.1))                                              # he tries to keep it in
    t = gulp(t + .02, .3, .8, 1)
    t = bout(t, 1, 10, .19, 236, 150, 1.0, first=.27)                                                              # and cannot
    t = gulp(t, .36, 1.2, 1)
    t = bout(t, 2, 15, .163, 268, 185, 1.1, first=.2, wild=1.5, hold=.095, fade=.7)                                  # now it has him
    for i in range(5): breath(t + i * .15, .12, .03 * (1 - .15 * i), 2, .3)                                         # no voice left, still laughing
    t = gulp(t + .8, .5, 1.35, 2)
    t = bout(t, 1, 7, .2, 222, 128, .85, first=.22, fade=.35)
    ha(t + .12, 0, 142, .5, .62, .7)                                                                                 # and a sigh, pleased
    n = int((t + 1.0) * RATE); said = voiced[:n] + .9 * band(voiced[:n], 700, 5000, 1) + puffs[:n]                             # a laugh is pushed harder than speech
    return finish(tape(room(said, .35, 200, 3500, rng, .06), rng, .25, .1, .1, 110, 7000), .12)


def main(recordings, out):
    info = json.load(open(recordings, encoding='utf-8')); sources = {k: norm(load(v)) for k, v in info['sources'].items()}
    folder = f'{out}/assets/enthusia_crown'; sounds = {}; croaks = info['croaks']
    made = {name: line(sources, spec, croaks, np.random.default_rng(spec.get('seed', 1129 + i))) for i, (name, spec) in enumerate(info['lines'].items())}
    if info.get('laugh'): made['laugh'] = laugh(sources, info['laugh'], np.random.default_rng(12))
    # About level with the rattle, for whoever has just put it on; and what whoever has just lost it hears.
    people = crowd(sources, info, 5.0, np.random.default_rng(9))
    made['whispers'] = ceiling(.065 * people); made['lost'] = ceiling(.075 * lost(people, np.random.default_rng(10)))
    if info.get('earned'): made['earned'] = ceiling(3.6 * load(info['earned']))
    # Up close, for whoever has just put it on; and across a field, for everyone, while he stands still.
    made['rattle_close'] = finish(tape(room(croak(sources, croaks, 3.4, np.random.default_rng(3), [15, 24, 19, 31, 22, 13]), .2, 250, 3000, np.random.default_rng(4), .1), np.random.default_rng(5), .5, .02, .02), .1)
    made['rattle_far'] = finish(tape(room(croak(sources, croaks[::-1], 1.5, np.random.default_rng(6), [12, 19, 30, 17]), .9, 180, 2600, np.random.default_rng(7), .38), np.random.default_rng(8), .7, .02, .02), .1)
    for name, sound in made.items():
        save(sound, f'{folder}/sounds/voice/{name}.ogg'); sounds['voice.' + name] = {'sounds': ['enthusia_crown:voice/' + name]}
    with open(f'{folder}/sounds.json', 'w', newline='\n') as file: json.dump(sounds, file, indent=2); file.write('\n')


if __name__ == '__main__':
    main(*sys.argv[1:])
