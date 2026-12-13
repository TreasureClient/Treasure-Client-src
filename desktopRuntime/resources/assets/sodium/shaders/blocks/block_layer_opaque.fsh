#version 330 core

#ifdef LEGACY
#extension GL_EXT_gpu_shader4 : require
#endif

#import <sodium:include/fog.glsl>

in vec4 v_Color;
in vec4 v_RdhFactor;
in vec2 v_QuadCoord;
in vec2 v_TexCoord;

#if defined(USE_FOG) && defined(CHUNK_FADE_IN_DURATION_MS) && CHUNK_FADE_IN_DURATION_MS > 0
in float v_ChunkAgeMs;
#endif

flat in float v_MaterialMipBias;
#ifdef USE_FRAGMENT_DISCARD
flat in float v_MaterialAlphaCutoff;
#endif

#if defined(USE_FOG_POSTMODERN)
in float v_SphericalFragDistance;
in float v_CylindricalFragDistance;
#elif defined(USE_FOG)
in float v_FragDistance;
#endif

uniform sampler2D u_BlockTex; // The block texture

uniform int u_FogShape;
uniform vec4 u_FogColor; // The color of the shader fog

#ifdef USE_FOG_SMOOTH
uniform float u_FogStart; // The starting position of the shader fog
uniform float u_FogEnd; // The ending position of the shader fog
#endif

#ifdef USE_FOG_POSTMODERN
uniform float u_RenderDistFogStart;
uniform float u_RenderDistFogEnd;
uniform float u_EnvFogStart;
uniform float u_EnvFogEnd;
#endif

#if defined(USE_FOG_EXP) || defined(USE_FOG_EXP2)
uniform float u_FogDensity; // The density of the shader fog
#endif

#ifndef LEGACY
out vec4 fragColor; // The output fragment for the color framebuffer
#else
#define fragColor gl_FragColor
#endif

#ifdef TC_DEPIXELATE
// Leaves and grass: how much of the smaller texture has to be filled to count as solid. Without this
// the holes in far-away leaves would all close at once, along a visible line.
vec4 _tc_holes(vec4 color, float lod) {
#ifdef USE_FRAGMENT_DISCARD
    float need = lod < 1.0 ? lod * 0.38 : mix(0.38, 0.2, min((lod - 1.0) * 0.5, 1.0));
    color.a -= need;
#endif
    return color;
}

// Treasure Client, Depixelate: far away, or seen at a low angle, one screen pixel covers many texture
// pixels. Average a few samples along the direction that is squeezed most, each from the mipmap that
// fits the other direction, instead of picking one texture pixel (shimmer) or one blurry mipmap.
vec4 _tc_sample_terrain(vec2 uv, float bias) {
    vec2 size = vec2(textureSize(u_BlockTex, 0));
    vec2 dx = dFdx(uv) * size;
    vec2 dy = dFdy(uv) * size;
    float lx = dot(dx, dx);
    float ly = dot(dy, dy);
    float longest = sqrt(max(lx, ly));
    if (longest <= 1.0) {
        return textureLod(u_BlockTex, uv, 0.0); // close by: the normal sharp pixels
    }
    float shortest = max(abs(dx.x * dy.y - dx.y * dy.x) / longest, 1.0);
    float n = clamp(ceil(longest / shortest), 1.0, float(TC_DEPIXELATE));
    float lod = max(log2(max(longest / n, 1.0)) + bias, 0.0);
    vec4 middle = textureLod(u_BlockTex, uv, lod);
    if (n < 1.5) {
        return _tc_holes(middle, lod);
    }
    vec2 along = lx > ly ? dx : dy;
    vec2 at = uv * size;
    // every picture in the atlas covers whole squares of this size: stay inside this one
    vec2 low = floor(at / TC_DEPIX_CELL) * TC_DEPIX_CELL + 0.01;
    vec2 high = low + TC_DEPIX_CELL - 0.02;
    vec4 sum = vec4(0.0);
    for (int i = 0; i < TC_DEPIXELATE; i++) {
        if (float(i) >= n) {
            break;
        }
        vec2 p = clamp(at + along * ((float(i) + 0.5) / n - 0.5), low, high);
        vec4 c = textureLod(u_BlockTex, p / size, lod);
        sum += vec4(c.rgb * c.a, c.a); // see-through pixels don't darken the rest
    }
    if (sum.a < 0.001) {
        return _tc_holes(middle, lod);
    }
#ifdef USE_FRAGMENT_DISCARD
    return _tc_holes(vec4(sum.rgb / sum.a, mix(middle.a, sum.a / n, min(lod, 1.0))), lod);
#else
    return vec4(sum.rgb / sum.a, sum.a / n);
#endif
}
#endif

void main() {
#ifdef TC_DEPIXELATE
    vec4 diffuseColor = _tc_sample_terrain(v_TexCoord, v_MaterialMipBias);
#else
    vec4 diffuseColor = texture(u_BlockTex, v_TexCoord, v_MaterialMipBias);
#endif

#ifdef USE_FRAGMENT_DISCARD
    if (diffuseColor.a < v_MaterialAlphaCutoff) {
        discard;
    }
#ifdef TC_DEPIXELATE
    diffuseColor.a = 1.0; // it was only there to choose the holes
#endif
#endif

    vec4 m_color = v_Color;
    // Apply correction factor to make the resulting color very close to what true bilinear interpolation would obtain
    // min(x, y) * (1 - max(x, y)) == min(x, y) - (x * y)
    float correctionWeight = min(v_QuadCoord.x, v_QuadCoord.y)
            - (v_QuadCoord.x * v_QuadCoord.y);
    m_color += v_RdhFactor * correctionWeight;

#ifdef USE_VANILLA_COLOR_FORMAT
    // Apply per-vertex color. AO shade is applied ahead of time on the CPU.
    diffuseColor *= m_color;
#else
    // Apply per-vertex color
    diffuseColor.rgb *= m_color.rgb;

    // Apply ambient occlusion "shade"
    diffuseColor.rgb *= m_color.a;
#endif

#ifdef USE_FOG

#if defined(CHUNK_FADE_IN_DURATION_MS) && CHUNK_FADE_IN_DURATION_MS > 0
    // Make chunk fade in over a short duration
    diffuseColor = vec4(mix(u_FogColor.rgb, diffuseColor.rgb, (clamp(v_ChunkAgeMs, 0.0, float(CHUNK_FADE_IN_DURATION_MS)) / float(CHUNK_FADE_IN_DURATION_MS))), diffuseColor.a);
#endif

#if defined(USE_FOG_POSTMODERN)
    float fogValue = max(_linearFogValue(v_CylindricalFragDistance, u_RenderDistFogStart, u_RenderDistFogEnd),
                         _linearFogValue(v_SphericalFragDistance, u_EnvFogStart, u_EnvFogEnd));

    fragColor = vec4(mix(diffuseColor.rgb, u_FogColor.rgb, fogValue * u_FogColor.a), diffuseColor.a);
#else // Legacy fog
    float fragDistance;
    if (u_FogShape == FOG_SHAPE_PLANAR) {
        fragDistance = gl_FragCoord.z / gl_FragCoord.w;
    } else {
        fragDistance = v_FragDistance;
    }
#if defined(USE_FOG_EXP2)
    fragColor = _exp2Fog(diffuseColor, fragDistance, u_FogColor, u_FogDensity);
#elif defined(USE_FOG_EXP)
    fragColor = _expFog(diffuseColor, fragDistance, u_FogColor, u_FogDensity);
#elif defined(USE_FOG_SMOOTH)
    fragColor = _linearFog(diffuseColor, fragDistance, u_FogColor, u_FogStart, u_FogEnd);
#endif
#endif

#else // No fog
    fragColor = diffuseColor;
#endif
}
