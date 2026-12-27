#version 330
#extension GL_ARB_separate_shader_objects : require

#include <aperture:kawase_filter.glsl>

uniform sampler2D Backdrop;
layout(location=0) in vec2 uv;
layout(location=0) out vec4 pixel;

void main() { pixel=vec4(apertureUpsample(Backdrop,uv),1.0); }
