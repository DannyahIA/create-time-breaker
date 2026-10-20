#version 150

// Gravitational lensing by a Schwarzschild black hole, in screen space.
// Same method as dev.timebreaker.content.core.LensingMath, which the GameTests check.

uniform sampler2D DiffuseSampler;
uniform sampler2D DiffuseDepthSampler;

// Hole centre in screen UV, and its depth-buffer value.
uniform float HoleX;
uniform float HoleY;
uniform float HoleDepth;
// Schwarzschild radius in units of screen height, and screen heights per radian of view angle.
uniform float RsScreen;
uniform float RadToScreen;
uniform float Aspect;
uniform float Active;

in vec2 texCoord;
out vec4 fragColor;

const float PI = 3.14159265;
const float SHADOW = 2.598076;    // 3*sqrt(3)/2: closer than this, light falls in
const float EXACT_LIMIT = 12.0;   // integrate the geodesic inside this, use the series outside
const float CUTOFF = 80.0;        // bend is under half a degree out here, so stop lensing
const float STEP = 0.03;

float acceleration(float u) {
    return -u + 1.5 * u * u;
}

// Deflection angle for impact parameter x = b / r_s, from the Binet equation u'' = -u + 1.5 u^2.
float deflection(float x) {
    if (x > EXACT_LIMIT) {
        float k = 1.0 / x;
        return 2.0 * k + 15.0 * PI / 16.0 * k * k + 16.0 / 3.0 * k * k * k + 3465.0 * PI / 1024.0 * k * k * k * k;
    }
    float u = 0.0;
    float w = 1.0 / x;
    float phi = 0.0;
    for (int i = 0; i < 400; i++) {
        float previousU = u;
        float k1u = w;                     float k1w = acceleration(u);
        float k2u = w + 0.5 * STEP * k1w;  float k2w = acceleration(u + 0.5 * STEP * k1u);
        float k3u = w + 0.5 * STEP * k2w;  float k3w = acceleration(u + 0.5 * STEP * k2u);
        float k4u = w + STEP * k3w;        float k4w = acceleration(u + STEP * k3u);
        u += STEP / 6.0 * (k1u + 2.0 * k2u + 2.0 * k3u + k4u);
        w += STEP / 6.0 * (k1w + 2.0 * k2w + 2.0 * k3w + k4w);
        phi += STEP;
        if (u < 0.0 && i > 0)
            return phi - STEP * u / (u - previousU) - PI;
    }
    return 2.0 * PI;
}

void main() {
    vec4 scene = texture(DiffuseSampler, texCoord);
    fragColor = vec4(scene.rgb, 1.0);
    if (Active < 0.5 || RsScreen <= 0.0)
        return;

    // Anything in front of the hole reaches the camera without passing it.
    if (texture(DiffuseDepthSampler, texCoord).r < HoleDepth)
        return;

    vec2 offset = texCoord - vec2(HoleX, HoleY);
    offset.x *= Aspect;
    float r = length(offset);
    float x = r / RsScreen;
    if (x > CUTOFF)
        return;
    if (x < SHADOW) {
        fragColor = vec4(0.0, 0.0, 0.0, 1.0);
        return;
    }

    // Lens equation for a far background: the light seen at angle theta came from theta - alpha.
    float source = r - deflection(x) * RadToScreen;
    vec2 direction = offset / r;
    vec2 sampleAt = vec2(HoleX, HoleY) + vec2(direction.x / Aspect, direction.y) * source;
    vec3 lensed = texture(DiffuseSampler, clamp(sampleAt, vec2(0.001), vec2(0.999))).rgb;

    // Fade the effect out toward the cutoff so its edge never shows.
    float fade = 1.0 - smoothstep(CUTOFF * 0.6, CUTOFF, x);
    fragColor = vec4(mix(scene.rgb, lensed, fade), 1.0);
}
