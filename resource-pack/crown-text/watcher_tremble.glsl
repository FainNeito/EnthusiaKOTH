// The Watcher's trembling text. Only letters in exactly these colours move (WatcherWords.SHIVER and WOUND, and the
// shadow both carry), and only on the screen: chat, titles, the action bar and the boss bar. All other text is untouched.
#ifdef IS_GUI
#include <minecraft:globals.glsl>

float watcher_noise(float letter, float beat) {
    return fract(sin(letter * 12.9898 + beat * 78.233) * 43758.5453) * 2.0 - 1.0;
}

vec3 watcher_tremble(vec4 color) {
    ivec3 c = ivec3(round(color.rgb * 255.0));
    float reach = 0.0;
    if (c == ivec3(220, 211, 179)) reach = 0.55;
    else if (c == ivec3(196, 56, 44)) reach = 0.9;
    else if (c == ivec3(36, 10, 7)) reach = 0.7;
    if (reach == 0.0) return vec3(0.0);
    float letter = float(gl_VertexIndex / 4);
    float ticks = GameTime * 24000.0;
    // Not a wave: each letter twitches when it likes, and is quite still in between.
    float beat = floor((ticks + letter * 3.7) / 2.0);
    float awake = step(-0.1, watcher_noise(letter, floor(beat / 6.0)));
    vec2 twitch = vec2(watcher_noise(letter, beat), watcher_noise(letter + 57.0, beat)) * mix(0.25, 1.0, awake);
    return vec3(twitch * reach, 0.0);
}
#endif
