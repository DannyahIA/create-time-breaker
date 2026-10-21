#version 150

// A black hole drawn the way the simulations do it (Luminet 1979, Interstellar's DNGR): near the hole, every pixel's
// photon is followed back along its null geodesic, and whatever it reaches gives the colour: the accretion disc, the
// horizon, or the world beyond. The disc is drawn here, from physics: a Shakura-Sunyaev temperature profile, shifted
// by the Doppler effect of its orbit and by gravity. The photon ring and the disc's image arching over and under the
// shadow come out of the tracing by themselves.
//
// The world itself comes from the frame already drawn. A photon that runs into something (by the depth buffer)
// shows it, bent by as much of the deflection as its path has picked up. Further out, past where tracing pays,
// the same partial deflection is applied directly. LensingMath mirrors the maths for the GameTests.

uniform sampler2D DiffuseSampler;
uniform sampler2D DiffuseDepthSampler;

// Positions are relative to the camera. ViewProj takes them to clip space; InvViewProj brings screen points back.
uniform mat4 ViewProj;
uniform mat4 InvViewProj;
uniform vec3 HoleRel;
uniform float Rs;
uniform float Active;

// The accretion disc: whether there is one, its axis, its outer edge in r_s, the temperature of its inner edge
// relative to a stellar hole's, and the time in seconds for its turning.
uniform float DiscOn;
uniform vec3 DiscAxis;
uniform float DiscOuter;
uniform float DiscHeat;
uniform float Time;
// What stands in for the sky where the light comes from off screen.
uniform vec3 SkyColor;
uniform vec3 FogColor;

// Falling in: a stylised view with the hole straight ahead, in screen space.
uniform float Plunge;
uniform float HoleX;
uniform float HoleY;
uniform float RsScreen;
uniform float RadToScreen;
uniform float Aspect;

in vec2 texCoord;
out vec4 fragColor;

const float PI = 3.14159265;
const float SHADOW = 2.598076;    // 3*sqrt(3)/2: closer than this, light falls in
const float EXACT_LIMIT = 12.0;   // integrate the geodesic inside this, use the series outside
const float CUTOFF = 80.0;        // bend is under half a degree out here, so stop lensing
const float STEP = 0.03;
const float DISC_INNER = 3.0;     // the innermost stable circular orbit
const int MAX_STEPS = 700;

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

// How much of a bend the eye sees for light from something `far` along the ray, when the ray passes the hole closest
// `along` from the eye at distance b: the weak-field bend integrated along the real path, each bit weighted by its
// distance from the source. Eye and source both far away: all of it. Things in front of the hole: none. Smooth
// everywhere in between, including for an eye right next to the hole.
float pathWeight(float along, float far, float b) {
    float beyond = far - along;
    float nearEnd = sqrt(b * b + along * along);
    float farEnd = sqrt(b * b + beyond * beyond);
    return clamp((farEnd - (b * b - along * beyond) / nearEnd) / (2.0 * max(far, 1e-4)), 0.0, 1.0);
}

vec3 bendToward(vec3 ray, float angle) {
    vec3 axis = cross(ray, HoleRel);
    float size = length(axis);
    if (size < 1e-6)
        return ray;
    axis /= size;
    return ray * cos(angle) + cross(axis, ray) * sin(angle);
}

// Light arriving from a direction, taken from the frame where it is on screen and from the sky's colours where not.
vec3 background(vec3 direction) {
    float up = direction.y;
    vec3 sky = mix(FogColor, SkyColor, smoothstep(-0.05, 0.4, up)) * (up < -0.05 ? 0.5 : 1.0);
    vec4 clip = ViewProj * vec4(direction, 0.0);
    if (clip.w <= 0.0)
        return sky;
    vec2 uv = clip.xy / clip.w * 0.5 + 0.5;
    float offScreen = max(max(-uv.x, uv.x - 1.0), max(-uv.y, uv.y - 1.0));
    vec3 seen = texture(DiffuseSampler, clamp(uv, vec2(0.001), vec2(0.999))).rgb;
    return mix(seen, sky, smoothstep(0.0, 0.15, offScreen));
}

// Something in the world this pixel shows, moved by the part of the deflection its light picked up. Where that light
// would come from off screen, the thing stays where it is.
vec3 bentWorld(vec3 ray, vec3 scene, float sceneDistance, float along, float b) {
    float shift = deflection(b / Rs) * pathWeight(along, sceneDistance, b);
    vec4 clip = ViewProj * vec4(bendToward(ray, shift), 0.0);
    if (clip.w <= 0.0)
        return scene;
    vec2 uv = clip.xy / clip.w * 0.5 + 0.5;
    float offScreen = max(max(-uv.x, uv.x - 1.0), max(-uv.y, uv.y - 1.0));
    vec3 seen = texture(DiffuseSampler, clamp(uv, vec2(0.001), vec2(0.999))).rgb;
    return mix(seen, scene, smoothstep(0.0, 0.15, offScreen));
}

// Rough colour of something glowing at a temperature, where 1 is white hot: orange below, blue above.
vec3 blackbody(float t) {
    t = max(t, 0.0);
    if (t <= 1.0)
        return vec3(1.0, 0.47 + 0.53 * t, 0.16 + 0.78 * t * t);
    float hotter = min(1.0, t - 1.0);
    return vec3(1.0 - 0.35 * hotter, 1.0 - 0.15 * hotter, 0.94 + 0.06 * hotter);
}

float hash(vec2 p) {
    return fract(sin(dot(p, vec2(127.1, 311.7))) * 43758.5453);
}

// Value noise that wraps every `period` along y, so it goes round the disc without a seam.
float wrappedNoise(vec2 p, float period) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    float y0 = mod(i.y, period);
    float y1 = mod(i.y + 1.0, period);
    float a = hash(vec2(i.x, y0));
    float b = hash(vec2(i.x + 1.0, y0));
    float c = hash(vec2(i.x, y1));
    float d = hash(vec2(i.x + 1.0, y1));
    return mix(mix(a, b, f.x), mix(c, d, f.x), f.y);
}

// Light from where a photon crossed the disc, at p relative to the hole and radius r in r_s, heading to the eye
// along toEye. Premultiplied colour, and opacity.
vec4 discLight(vec3 p, float r, vec3 toEye) {
    if (r < DISC_INNER || r > DiscOuter)
        return vec4(0.0);
    // Shakura-Sunyaev: T ~ r^(-3/4) (1 - sqrt(r_in/r))^(1/4), peaking at 49/36 r_in; scaled so the peak is 1.
    float profile = pow(DISC_INNER / r, 0.75) * pow(1.0 - sqrt(DISC_INNER / r), 0.25) / 0.488;
    // A prograde Keplerian orbit moves at sqrt(r_s / 2(r - r_s)) of light. Light from the side coming at us is
    // blueshifted and beamed, from the side going away reddened and dimmed; climbing out of the well reddens it all.
    vec3 orbit = normalize(cross(DiscAxis, p));
    float beta = sqrt(0.5 / (r - 1.0));
    float gamma = inversesqrt(1.0 - beta * beta);
    float g = sqrt(1.0 - 1.0 / r) / (gamma * (1.0 - beta * dot(orbit, toEye)));

    // Streaks in the gas, sheared as inner orbits come round faster.
    vec3 b1 = normalize(cross(DiscAxis, abs(DiscAxis.y) < 0.9 ? vec3(0.0, 1.0, 0.0) : vec3(1.0, 0.0, 0.0)));
    vec3 b2 = cross(DiscAxis, b1);
    float angle = atan(dot(p, b2), dot(p, b1));
    float turned = Time * 1.6 * pow(DISC_INNER / r, 1.5);
    float streaks = wrappedNoise(vec2(r * 2.5, (angle - turned) / (2.0 * PI) * 48.0), 48.0);

    float edges = smoothstep(DISC_INNER, DISC_INNER + 0.4, r) * (1.0 - smoothstep(DiscOuter * 0.75, DiscOuter, r));
    vec3 colour = blackbody(DiscHeat * profile * g) * min(4.0, g * g * g * profile * (0.6 + 0.8 * streaks)) * 1.3;
    float opacity = clamp(profile * edges * (0.55 + 0.45 * streaks), 0.0, 0.95);
    return vec4(colour * opacity, opacity);
}

// Follows the photon that reached this pixel back from the eye. The orbit stays in the plane of the ray and the hole,
// where the Binet equation in units of r_s, U = r_s/r, reads U'' = -U + 1.5 U^2 over the orbit angle.
vec4 trace(vec3 ray, vec3 scene, float sceneDistance, bool sky, float along, float b) {
    float eyeDistance = length(HoleRel);
    vec3 e1 = -HoleRel / eyeDistance;
    float radial = dot(ray, e1);
    vec3 sideways = ray - radial * e1;
    float side = length(sideways);
    if (side < 1e-6)
        return radial < 0.0 ? vec4(0.0, 0.0, 0.0, 1.0) : vec4(scene, 1.0);
    vec3 e2 = sideways / side;

    float u = Rs / eyeDistance;
    float w = -radial * u / side;
    float phi = 0.0;
    vec3 position = -HoleRel;
    float height = dot(position, DiscAxis);
    float travelled = 0.0;
    vec3 light = vec3(0.0);
    float opacity = 0.0;
    vec3 away = vec3(0.0);
    bool escaped = false;

    for (int i = 0; i < MAX_STEPS; i++) {
        float h = u > 0.15 ? 0.012 : 0.035;
        float k1u = w;                   float k1w = acceleration(u);
        float k2u = w + 0.5 * h * k1w;   float k2w = acceleration(u + 0.5 * h * k1u);
        float k3u = w + 0.5 * h * k2w;   float k3w = acceleration(u + 0.5 * h * k2u);
        float k4u = w + h * k3w;         float k4w = acceleration(u + h * k3u);
        float nextU = u + h / 6.0 * (k1u + 2.0 * k2u + 2.0 * k3u + k4u);
        float nextW = w + h / 6.0 * (k1w + 2.0 * k2w + 2.0 * k3w + k4w);

        if (nextU >= 1.0)
            return vec4(light, 1.0);
        if (nextU <= 0.0) {
            // Out to infinity within this step: leaving straight along its last radius.
            float leaving = phi + h * u / (u - nextU);
            away = e1 * cos(leaving) + e2 * sin(leaving);
            escaped = true;
            break;
        }

        float nextPhi = phi + h;
        vec3 next = (e1 * cos(nextPhi) + e2 * sin(nextPhi)) * (Rs / nextU);
        float stepLength = length(next - position);
        if (!sky && travelled + stepLength >= sceneDistance)
            return vec4(light + (1.0 - opacity) * bentWorld(ray, scene, sceneDistance, along, b), 1.0);

        float nextHeight = dot(next, DiscAxis);
        if (DiscOn > 0.5 && (height > 0.0) != (nextHeight > 0.0)) {
            vec3 crossing = mix(position, next, height / (height - nextHeight));
            vec4 emitted = discLight(crossing, length(crossing) / Rs, normalize(position - next));
            light += (1.0 - opacity) * emitted.rgb;
            opacity += (1.0 - opacity) * emitted.a;
            if (opacity > 0.98)
                return vec4(light, 1.0);
        }

        position = next;
        height = nextHeight;
        travelled += stepLength;
        u = nextU;
        w = nextW;
        phi = nextPhi;

        // Far out and heading away, what bending is left is too small to see.
        if (u < 0.01 && w < 0.0) {
            vec3 outward = e1 * cos(phi) + e2 * sin(phi);
            vec3 across = -e1 * sin(phi) + e2 * cos(phi);
            away = normalize(outward * (-w / (u * u)) + across / u);
            escaped = true;
            break;
        }
    }
    // A photon still circling after all those steps is on the photon sphere: it never gets out.
    if (!escaped)
        return vec4(light, 1.0);
    return vec4(light + (1.0 - opacity) * background(away), 1.0);
}

vec4 lens() {
    vec3 scene = texture(DiffuseSampler, texCoord).rgb;
    float eyeDistance = length(HoleRel);
    if (eyeDistance < 1.5 * Rs)
        return vec4(scene, 1.0);

    // The point this pixel shows, and the ray from the eye that reached it.
    float depth = texture(DiffuseDepthSampler, texCoord).r;
    vec4 point = InvViewProj * vec4(texCoord * 2.0 - 1.0, depth * 2.0 - 1.0, 1.0);
    vec3 seen = point.xyz / point.w;
    float sceneDistance = length(seen);
    vec3 ray = seen / sceneDistance;
    bool sky = depth >= 1.0;

    // Closest approach of the straight ray to the hole: how far along it, and how near.
    float along = dot(HoleRel, ray);
    float b = length(HoleRel - ray * along);
    float x = b / Rs;
    if (x > CUTOFF)
        return vec4(scene, 1.0);

    // Near the hole, trace. Further out a photon only bends a little and misses the disc, so bend it directly.
    float traceLimit = max(14.0, DiscOuter * 1.6);
    if (x < traceLimit)
        return trace(ray, scene, sceneDistance, sky, along, b);
    vec3 bent = sky ? background(bendToward(ray, deflection(x) * pathWeight(along, sceneDistance, b)))
        : bentWorld(ray, scene, sceneDistance, along, b);
    return vec4(mix(scene, bent, 1.0 - smoothstep(CUTOFF * 0.6, CUTOFF, x)), 1.0);
}

vec4 plunge() {
    vec2 offset = texCoord - vec2(HoleX, HoleY);
    offset.x *= Aspect;
    // Falling in, the tides stretch the view along the fall and squeeze it across.
    float stretch = 1.0 + 0.6 * Plunge;
    float r = length(vec2(offset.x * stretch, offset.y / stretch));
    float x = r / RsScreen;
    if (x < SHADOW)
        return vec4(0.0, 0.0, 0.0, 1.0);

    // Lens equation for a far background: the light seen at angle theta came from theta - alpha.
    float source = r - deflection(x) * RadToScreen;
    vec2 direction = offset / length(offset);
    vec2 sampleAt = vec2(HoleX, HoleY) + vec2(direction.x / Aspect, direction.y) * source;
    vec3 lensed = texture(DiffuseSampler, clamp(sampleAt, vec2(0.001), vec2(0.999))).rgb;

    // Light falling in alongside you arrives blueshifted; then the last of it goes out.
    float luma = dot(lensed, vec3(0.299, 0.587, 0.114));
    vec3 blueshifted = luma * vec3(0.6, 0.85, 1.4) + vec3(0.02, 0.05, 0.12) * Plunge;
    lensed = mix(lensed, blueshifted, Plunge);
    lensed *= 1.0 - smoothstep(0.8, 1.0, Plunge);
    return vec4(lensed, 1.0);
}

void main() {
    if (Active < 0.5)
        fragColor = vec4(texture(DiffuseSampler, texCoord).rgb, 1.0);
    else if (Plunge > 0.0)
        fragColor = plunge();
    else
        fragColor = lens();
}
