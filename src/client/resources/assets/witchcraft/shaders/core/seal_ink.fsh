#version 330

// Glow of the ink of a seal. Everything is computed on the texels of the drawing and in a few flat
// tones, so the light is as much pixel art as the paper under it.

#moj_import <minecraft:globals.glsl>

uniform sampler2D Sampler0; // ink mask

in vec2 texCoord0;
in vec4 vertexColor;
flat in ivec2 glow;

out vec4 fragColor;

const int HALO = 4;        // reach of the light around the ink, in texels
const float IGNITE = 12.0; // ticks the light takes to run around the ring

float ink(ivec2 p, ivec2 size) {
    if (any(lessThan(p, ivec2(0))) || any(greaterThanEqual(p, size))) return 0.0;
    return texelFetch(Sampler0, p, 0).a;
}

float hash(vec2 p) {
    return fract(sin(dot(p, vec2(41.3, 289.1))) * 43758.5453);
}

void main() {
    ivec2 size = textureSize(Sampler0, 0);
    ivec2 texel = ivec2(floor(texCoord0 * vec2(size)));

    float light = 0.0;
    for (int y = -HALO; y <= HALO; y++)
        for (int x = -HALO; x <= HALO; x++) {
            float reach = 1.0 - length(vec2(x, y)) / float(HALO + 1);
            if (reach > light) light = max(light, reach * ink(texel + ivec2(x, y), size));
        }
    if (light <= 0.0) discard;
    bool onInk = light > 0.99;

    float seconds = GameTime * 1200.0;
    vec2 center = vec2(texel) + 0.5 - vec2(size) * 0.5;
    float radius = length(center) / float(max(size.x, size.y));
    float turn = atan(center.x, center.y) / 6.2831853 + 0.5;
    float age = float(glow.x);

    float level;
    float edge = 0.0;
    if (glow.y == 1) {
        // Prepared: the ink breathes, waiting for the ring to close.
        level = (0.32 + 0.14 * sin(seconds * 2.2 - radius * 9.0)) * light;
    } else {
        // Active: the light runs around the ring, then pulses flow towards the centre.
        float lit = age / IGNITE;
        if (turn > lit) discard;
        edge = 1.0 - smoothstep(0.0, 0.09, lit - turn);
        float pulse = 0.5 + 0.5 * sin(radius * 34.0 + seconds * 11.0);
        level = light * (0.62 + 0.38 * pulse) + edge + max(0.0, 1.0 - age / 20.0) * 0.4;
        if (hash(vec2(texel) + floor(seconds * 12.0)) > 0.985) level += 0.7;
    }

    // Four flat tones: colour, bright colour, almost white.
    level = floor(clamp(level, 0.0, 1.25) * 4.0 + 0.5) / 4.0;
    vec3 color = mix(vertexColor.rgb, vec3(1.0), clamp((level - 0.6) * 1.1, 0.0, 0.85) * (onInk ? 1.0 : 0.45));
    fragColor = vec4(color, clamp(level, 0.0, 1.0) * (onInk ? 1.0 : 0.55) * vertexColor.a);
}
