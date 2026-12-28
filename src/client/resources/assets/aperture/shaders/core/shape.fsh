#version 450

#include <aperture:continuous_corner.glsl>

layout(location=0) in vec2 localPos;
layout(location=1) flat in vec2 halfSize;
layout(location=2) flat in vec3 edge;
layout(location=3) flat in vec4 tl;
layout(location=4) flat in vec4 tr;
layout(location=5) flat in vec4 br;
layout(location=6) flat in vec4 bl;
layout(location=7) flat in vec4 stroke;
layout(location=0) out vec4 fragColor;

float coverage(float d) { return clamp(0.5-d/max(fwidth(d),1e-6),0.0,1.0); }

void main() {
 float d=apertureCornerDistance(localPos,halfSize,edge.x,edge.y);
 if (edge.z<0.0) {
  float t=clamp(d/-edge.z,-3.5,3.5);
  float falloff=(1.0-smoothstep(3.0,3.5,t))/(1.0+exp(t*(1.5976+0.07056*t*t)));
  fragColor=tl*falloff;
  return;
 }
 float outer=coverage(d);
 vec2 uv=clamp(0.5+0.5*localPos/max(halfSize,vec2(1e-6)),0.0,1.0);
 vec4 fill=mix(mix(tl,tr,uv.x),mix(bl,br,uv.x),uv.y);
 fragColor=fill*outer;
 if (edge.z>0.0 && stroke.a>0.0) {
  vec2 innerHalf=max(halfSize-edge.z,vec2(0.0));
  float inner=min(innerHalf.x,innerHalf.y)>0.0
   ? coverage(apertureCornerDistance(localPos,innerHalf,max(edge.x-edge.z,0.0),edge.y))
   : 0.0;
  float ring=clamp(outer-inner,0.0,outer);
  fragColor+=(stroke-fill*stroke.a)*ring;
 }
}
