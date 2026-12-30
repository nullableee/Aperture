#version 330
#extension GL_ARB_separate_shader_objects : require

#include <minecraft:dynamictransforms.glsl>

uniform sampler2D Sampler0;
layout(location=0) in vec2 texCoord0;
layout(location=1) in vec4 vertexColor;
layout(location=0) out vec4 fragColor;

void main() {
 vec3 value=texture(Sampler0,texCoord0).rgb;
 float median=max(min(value.r,value.g),min(max(value.r,value.g),value.b));
 float edge=APERTURE_MSDF_EDGE;
 vec2 unitRange=float(APERTURE_MSDF_RANGE)/vec2(textureSize(Sampler0,0));
 vec2 screenTexSize=1.0/max(fwidth(texCoord0),vec2(1e-8));
 float screenRange=max(0.5*dot(unitRange,screenTexSize),max(1.0,0.5/max(edge,0.1)));
 float coverage=clamp(screenRange*(median-edge)+0.5,0.0,1.0);
 vec4 color=vertexColor*ColorModulator;
 fragColor=vec4(color.rgb*color.a,color.a)*coverage;
}
