#version 330
#extension GL_ARB_separate_shader_objects : require

#include <aperture:kawase_filter.glsl>

uniform sampler2D Backdrop;
uniform sampler2D Original;
layout(std140) uniform BlurData { vec4 blendData; };
layout(location=0) in vec2 uv;
layout(location=0) out vec4 pixel;

void main() { pixel=vec4(mix(texture(Original,uv).rgb,apertureUpsample(Backdrop,uv),blendData.x),1.0); }
