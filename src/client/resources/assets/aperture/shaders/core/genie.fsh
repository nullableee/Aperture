#version 450

#include <aperture:genie_data.glsl>
#include <aperture:continuous_corner.glsl>

uniform sampler2D Window;
layout(location=0) in vec2 localPos;
layout(location=1) in vec2 sampleUv;
layout(location=0) out vec4 pixel;

void main() {
 vec2 halfSize=sourceRect.zw*0.5;
 float d=apertureCornerDistance(localPos,halfSize,viewport.z,viewport.w);
 float coverage=clamp(0.5-d/max(fwidth(d),1e-5),0.0,1.0);
 float shadow=0.0;
 if (motion.y>0.0 && coverage<1.0 && shadowTint.a>0.0) {
  float sd=apertureCornerDistance(localPos-vec2(0.0,motion.z),halfSize,viewport.z,viewport.w);
  float q=clamp(sd/motion.y,-3.5,3.5);
  shadow=shadowTint.a*(1.0-smoothstep(3.0,3.5,q))/(1.0+exp(q*(1.5976+0.07056*q*q)));
 }
 float a=coverage+shadow*(1.0-coverage);
 if (a<=0.0) discard;
 vec3 content=vec3(0.0);
 if (coverage>0.0) {
  vec2 point=localPos;
  vec2 texel=viewport.xy/vec2(textureSize(Window,0));
  float margin=min(min(halfSize.x,halfSize.y)*0.35,max(texel.x,texel.y)*1.25);
  if (d>-margin) {
   float e=max(0.001,margin*0.35);
   for (int i=0;i<2;++i) {
    float sd=apertureCornerDistance(point,halfSize,viewport.z,viewport.w);
    if (sd<=-margin) break;
    vec2 grad=vec2(apertureCornerDistance(point+vec2(e,0.0),halfSize,viewport.z,viewport.w)-apertureCornerDistance(point-vec2(e,0.0),halfSize,viewport.z,viewport.w),
     apertureCornerDistance(point+vec2(0.0,e),halfSize,viewport.z,viewport.w)-apertureCornerDistance(point-vec2(0.0,e),halfSize,viewport.z,viewport.w))/(2.0*e);
    point-=grad*(sd+margin)/max(dot(grad,grad),1e-5);
   }
  }
  vec2 delta=(point-localPos)/viewport.xy;
  content=texture(Window,sampleUv+vec2(delta.x,-delta.y)).rgb;
 }
 vec3 color=content*coverage+shadowTint.rgb*shadow*(1.0-coverage);
 float fade=1.0-smoothstep(0.90,1.0,motion.x);
 pixel=vec4(color,a)*fade;
}
