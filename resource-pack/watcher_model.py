"""Builds the arriving Watcher's pack: python watcher_model.py <EnthusiaHolidays src/main/resources> <pack folder>

He is a Minecraft player: his own skin on the six standard boxes with their outer layers, each box turning at the joint a
player's does. The Crown is its real worn texture on a helmet box. Joints and movement are in WatcherArrival.kt.
"""
import json, os, sys
from PIL import Image

source, out = sys.argv[1:]
root = os.path.join(out, 'assets', 'enthusia_crown')

# Box in the player's own directions from its joint (x to his left, y up, z forward), skin corner, outer layer corner, inflation.
PARTS = {
    'head': ((-4, 0, -4, 4, 8, 4), (0, 0), (32, 0), .5), 'torso': ((-4, 0, -2, 4, 12, 2), (16, 16), (16, 32), .25),
    'arm_l': ((-1, -10, -2, 3, 2, 2), (32, 48), (48, 48), .25), 'arm_r': ((-3, -10, -2, 1, 2, 2), (40, 16), (40, 32), .25),
    'leg_l': ((-2, -12, -2, 2, 0, 2), (16, 48), (0, 48), .25), 'leg_r': ((-2, -12, -2, 2, 0, 2), (0, 16), (0, 32), .25),
}


def box(b, corner, grow, wide=64, high=64):
    x0, y0, z0, x1, y1, z1 = b; w, h, d = x1 - x0, y1 - y0, z1 - z0; u, v = corner
    def face(a, b, w, h, turned=False):
        f = {'uv': [a * 16 / wide, b * 16 / high, (a + w) * 16 / wide, (b + h) * 16 / high], 'texture': '#0'}
        return {**f, 'rotation': 180} if turned else f
    # He faces +z and item models face north, so both flat axes turn round.
    return {'from': [8 - x1 - grow, 8 + y0 - grow, 8 - z1 - grow], 'to': [8 - x0 + grow, 8 + y1 + grow, 8 - z0 + grow], 'faces': {
        'east': face(u, v + d, d, h), 'north': face(u + d, v + d, w, h), 'west': face(u + d + w, v + d, d, h), 'south': face(u + 2 * d + w, v + d, w, h),
        'up': face(u + d, v, w, d, True), 'down': face(u + d + w, v, w, d, True)}}


def save(path, value):
    path = os.path.join(root, *path.split('/')); os.makedirs(os.path.dirname(path), exist_ok=True)
    if isinstance(value, Image.Image): value.save(path, optimize=True)
    else: open(path, 'w', encoding='utf-8', newline='\n').write(json.dumps(value, separators=(',', ':')) + '\n')


def model(name, texture, elements):
    t = f'enthusia_crown:item/watcher/{texture}'
    save(f'models/item/watcher/{name}.json', {'textures': {'0': t, 'particle': t}, 'elements': elements})
    save(f'items/watcher/{name}.json', {'model': {'type': 'minecraft:model', 'model': f'enthusia_crown:item/watcher/{name}'}})


skin = Image.open(os.path.join(source, 'watcher', 'watcher.png')).convert('RGBA')
eyes = [(x, y) for y in range(8, 16) for x in range(8, 16) if min(skin.getpixel((x, y))[:3]) > 225 and y > 10]


def eyeless(picture):
    """His painted eyes, covered with the face around them, so the lit ones in front are the only eyes he has."""
    white = [(x, y) for y in range(12, 14) for x in range(8, 16) if (x, y) in eyes or min(picture.getpixel((x, y))[:3]) > 215]
    for x, y in white:
        near = [picture.getpixel((x, row)) for row in range(y + 1, 16) if (x, row) not in white][:2]
        picture.putpixel((x, y), tuple(sum(c) // len(near) for c in zip(*near)))
    return picture


# Frame 0 is him; 1 to 3 are his torn pictures.
for n in range(4):
    save(f'textures/item/watcher/skin_{n}.png', eyeless(Image.open(os.path.join(source, 'watcher', 'watcher.png' if n == 0 else f'watcher_glitch_{n}.png')).convert('RGBA')))
    for name, (b, skin, layer, grow) in PARTS.items():
        model(f'{name}_{n}', f'skin_{n}', [box(b, skin, 0), box(b, layer, grow)])
# The Crown as the pack's worn texture has it. Replace crown_layer.png when that design changes.
save('textures/item/watcher/crown.png', Image.open(os.path.join(os.path.dirname(os.path.abspath(__file__)), 'crown_layer.png')).convert('RGBA'))
model('crown', 'crown', [box((-4, 0, -4, 4, 8, 4), (0, 0), 1.0, 64, 32)])

# The white of his eyes, lit, just proud of his face and hair.
print('eyes at', eyes)
lit = Image.new('RGBA', (16, 16), (255, 255, 250, 255)); save('textures/item/watcher/eyes.png', lit)
# Their joint is halfway up them (EYES in WatcherArrival.kt), so they open and narrow where they are.
elements = []
for x, y in eyes:
    left = 4 - (x - 8); top = 8 - (y - 8)
    e = box((left - 1, top - 3.5, 0, left, top - 2.5, .12), (0, 0), 0, 16, 16)
    e['faces'] = {k: {'uv': [0, 0, 16, 16], 'texture': '#0'} for k in e['faces']}; e['light_emission'] = 15; e['shade'] = False
    elements.append(e)
model('eyes', 'eyes', elements)
# Crumbs of him that never settle: single cubes of his colours.
for n, spot in enumerate([(4, 24), (22, 24), (46, 24)]):
    e = box((-1, -1, -1, 1, 1, 1), (0, 0), 0); e['faces'] = {k: {'uv': [spot[0] / 4, spot[1] / 4, spot[0] / 4 + .5, spot[1] / 4 + .5], 'texture': '#0'} for k in e['faces']}
    model(f'shard_{n}', 'skin_0', [e])
