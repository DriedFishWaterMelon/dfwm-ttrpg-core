#version 150

uniform sampler2D Before;
uniform sampler2D Depth;
uniform sampler2D World;
uniform mat4 Unproject;
uniform float Reach;
uniform float Strength;
uniform float Beyond;
uniform float Fade;
uniform float HandOnly;

in vec2 uv;

out vec4 fragColor;

void main() {
    vec3 color = texture(Before, uv).rgb;
    float near;
    float light = 1.0;
    if (HandOnly > 0.5) {
        // What was drawn after the world is the player's own hand. Small differences are tints that other mods lay over the screen
        near = smoothstep(0.08, 0.16, distance(color, texture(World, uv).rgb));
    } else {
        float depth = texture(Depth, uv).r;
        vec4 at = Unproject * vec4(uv * 2.0 - 1.0, depth * 2.0 - 1.0, 1.0);
        near = depth >= 1.0 ? 0.0 : 1.0 - smoothstep(Reach - 1.5, Reach + 0.5, length(at.xyz / at.w));
        // Night vision makes the horizon glow at night, so the sky is dimmed as well, but its stars stay
        light = depth < 1.0 ? mix(Beyond, 1.0, near) : max(Beyond, 0.25);
    }
    vec3 gray = vec3(dot(color, vec3(0.299, 0.587, 0.114)));
    fragColor = vec4(mix(color, mix(color * light, mix(color, gray, Fade), near), Strength), 1.0);
}
