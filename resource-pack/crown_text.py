"""Builds the overlay that makes the Watcher's words tremble, from the client's own text shader.

    python crown_text.py <output pack folder> <pack format>=<client jar or text.vsh> ...
    python crown_text.py out 97=26.3.jar 104=26.4.jar

A text shader only fits the client version it came from, so each version gets an overlay limited to exactly its own pack
format; every other client keeps its own shader and sees the same words standing still. Prints the overlay entries to
merge into pack.mcmeta. Run this again for each new client version, and test it there before shipping.
"""
import json, os, sys, zipfile

PLACE = 'gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);'
MOVED = '''#ifdef IS_GUI
    gl_Position = ProjMat * ModelViewMat * vec4(Position + watcher_tremble(Color), 1.0);
#else
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);
#endif'''


def build(vanilla, tremble):
    if vanilla.count(PLACE) != 1 or vanilla.count('void main() {') != 1 or 'gui' in vanilla.lower().replace('is_gui', ''):
        raise SystemExit('This client\'s text shader has changed; crown_text.py needs updating before it can be used.')
    return vanilla.replace('void main() {', tremble + '\nvoid main() {').replace(PLACE, MOVED)


def main(out, *versions):
    tremble = open(os.path.join(os.path.dirname(os.path.abspath(__file__)), 'crown-text', 'watcher_tremble.glsl')).read()
    entries = []
    for version in versions:
        pack_format, source = version.split('=', 1)
        name = 'assets/minecraft/shaders/core/text.vsh'
        vanilla = zipfile.ZipFile(source).read(name).decode() if source.endswith('.jar') else open(source).read()
        directory = f'crown_text_{pack_format}'
        path = os.path.join(out, directory, name)
        os.makedirs(os.path.dirname(path), exist_ok=True)
        with open(path, 'w', newline='\n') as file:
            file.write(build(vanilla.replace('\r\n', '\n'), tremble))
        entries.append({'directory': directory, 'min_format': int(pack_format), 'max_format': int(pack_format)})
    print(json.dumps({'overlays': {'entries': entries}}))


if __name__ == '__main__':
    main(*sys.argv[1:])
