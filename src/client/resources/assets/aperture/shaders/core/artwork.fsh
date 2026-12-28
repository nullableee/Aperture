#version 450

#include <aperture:continuous_corner.glsl>

uniform sampler2D Artwork;
layout(location=0) in vec2 localPos;
layout(location=1) flat in vec2 halfSize;
layout(location=2) flat in vec4 uvBounds;
layout(location=3) flat in vec2 material;
layout(location=0) out vec4 pixel;

void main() {
 float d=apertureCornerDistance(localPos,halfSize,material.x,2.0);
 float coverage=clamp(0.5-d/max(fwidth(d),1e-6),0.0,1.0);
 vec2 p=clamp(0.5+0.5*localPos/max(halfSize,vec2(1e-6)),0.0,1.0);
 pixel=texture(Artwork,mix(uvBounds.xy,uvBounds.zw,p))*(coverage*material.y);
}
