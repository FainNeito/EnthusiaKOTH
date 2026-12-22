"""Draws the Watcher's arrival without the game: python render_arrival.py <pack> <frames.json> <out.png|out.gif> [ticks...]
Frames come from WatcherArrivalTest with WATCHER_FRAMES set. Uses the pack's own models and texture."""
import json, math, os, sys
import numpy as np
from PIL import Image, ImageDraw

pack, frames_file, out, *ticks = sys.argv[1:]
root = os.path.join(pack, 'assets', 'enthusia_crown')
frames = {f['tick']: f for f in json.load(open(frames_file))}
cache = {}
def model(n):
    if n not in cache:
        m = json.load(open(f'{root}/models/item/watcher/{n}.json')); t = m['textures']['0'].split(':')[1]
        cache[n] = m['elements'], np.asarray(Image.open(f'{root}/textures/{t}.png').convert('RGBA')).astype(float)
    return cache[n]
def rot(x, y, z, w): return np.array([[1-2*(y*y+z*z), 2*(x*y-z*w), 2*(x*z+y*w)], [2*(x*y+z*w), 1-2*(x*x+z*z), 2*(y*z-x*w)], [2*(x*z-y*w), 2*(y*z+x*w), 1-2*(x*x+y*y)]])

W, H = (420, 560)
def draw(f, yaw=18, pitch=-10):
    S = 2; w, h = W * S, H * S
    yy = np.linspace(0, 1, h)[:, None, None]; img = np.tile(np.array([22, 18, 34]) * (1 - yy) + np.array([52, 40, 66]) * yy, (1, w, 1)); zb = np.full((h, w), 1e9)
    a, b = math.radians(yaw), math.radians(pitch)
    view = np.array([[1, 0, 0], [0, math.cos(b), -math.sin(b)], [0, math.sin(b), math.cos(b)]]) @ np.array([[math.cos(a), 0, -math.sin(a)], [0, 1, 0], [math.sin(a), 0, math.cos(a)]])
    F = 1.25 * h; D = 66
    for name, px, py, pz, qx, qy, qz, qw, s, wide in f['pieces']:
        if s <= .01: continue
        R = rot(qx, qy, qz, qw)
        elements, t = model(name)
        for e in elements:
            x0, y0, z0 = e['from']; x1, y1, z1 = e['to']; glow = 'light_emission' in e
            for side, o, u, v in (('north', (x1, y1, z0), (x0 - x1, 0, 0), (0, y0 - y1, 0)), ('south', (x0, y1, z1), (x1 - x0, 0, 0), (0, y0 - y1, 0)),
                                  ('west', (x0, y1, z0), (0, 0, z1 - z0), (0, y0 - y1, 0)), ('east', (x1, y1, z1), (0, 0, z0 - z1), (0, y0 - y1, 0)),
                                  ('up', (x0, y1, z0), (x1 - x0, 0, 0), (0, 0, z1 - z0)), ('down', (x0, y0, z1), (x1 - x0, 0, 0), (0, 0, z0 - z1))):
                def world(p, vec=False):
                    p = np.array(p, float) if vec else np.array(p, float) - 8
                    p = p * (-1, 1, -1)
                    if name == 'eyes': p = p * (1, f['eyes'], 1)
                    p = p * (wide, 1, 1)
                    return R @ (p * s) + (0 if vec else np.array([px, py, pz]))
                O, U, V = world(o), world(u, True), world(v, True)
                n = np.cross(V, U); n /= (np.linalg.norm(n) or 1)
                o2 = view @ (O - (0, 19, 0)); u2 = view @ U; v2 = view @ V; o2[2] = D - o2[2]; u2[2] *= -1; v2[2] *= -1
                corners = np.array([o2, o2 + u2, o2 + v2, o2 + u2 + v2]); sx = w / 2 + F * corners[:, 0] / corners[:, 2]; sy = h / 2 - F * corners[:, 1] / corners[:, 2]
                a0, a1, b0, b1 = int(max(0, sx.min())), int(min(w - 1, sx.max() + 1)), int(max(0, sy.min())), int(min(h - 1, sy.max() + 1))
                if a1 <= a0 or b1 <= b0: continue
                X, Y = np.meshgrid(np.arange(a0, a1) + .5, np.arange(b0, b1) + .5)
                d = np.stack([(X - w / 2) / F, (h / 2 - Y) / F, np.ones_like(X)], -1)
                N = np.cross(u2, v2); den = d @ N
                den = np.where(abs(den) < 1e-9, 1e-9, den); T = (o2 @ N) / den; P = d * T[..., None] - o2
                uu, vv = u2 @ u2, v2 @ v2
                if uu < 1e-9 or vv < 1e-9: continue
                A, Bv = P @ u2 / uu, P @ v2 / vv
                hit = (A >= 0) & (A < 1) & (Bv >= 0) & (Bv < 1) & (T > 1) & (T < zb[b0:b1, a0:a1])
                if not hit.any(): continue
                q = np.array(e['faces'][side]['uv']) / 16 * np.array([t.shape[1], t.shape[0]] * 2)
                if e['faces'][side].get('rotation'): q = q[[2, 3, 0, 1]]
                c = t[np.clip(np.floor(q[1] + Bv * (q[3] - q[1])).astype(int), 0, t.shape[0] - 1), np.clip(np.floor(q[0] + A * (q[2] - q[0])).astype(int), 0, t.shape[1] - 1)]
                hit &= c[..., 3] > 25
                lit = 1.12 if glow else .62 + .3 * max(0, n @ np.array([.35, .75, .56])) + .16 * max(0, n[2])
                img[b0:b1, a0:a1][hit] = np.minimum(255, c[hit][:, :3] * lit); zb[b0:b1, a0:a1][hit] = T[hit]
    return Image.fromarray(img.astype('uint8')).resize((W, H), Image.LANCZOS)

if out.endswith('.gif'):
    yaws = lambda k: 20 - 34 * k / max(frames)
    seq = [draw(f, yaws(k)).resize((315, 420)) for k, f in sorted(frames.items())]
    seq[0].save(out, save_all=True, append_images=seq[1:], duration=100, loop=0)
else:
    pics = [(k, draw(frames[int(k.split('@')[0])], *([float(k.split('@')[1])] if '@' in k else [18]))) for k in ticks]
    n = min(4, len(pics)); sheet = Image.new('RGB', (W * n, H * math.ceil(len(pics) / n)))
    for i, (k, p) in enumerate(pics): ImageDraw.Draw(p).text((8, 8), 'tick ' + k, fill='white'); sheet.paste(p, (W * (i % n), H * (i // n)))
    sheet.save(out)
