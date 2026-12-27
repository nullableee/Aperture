#version 330
#extension GL_ARB_separate_shader_objects : require

#include <aperture:glass_data.glsl>
#include <aperture:kawase_filter.glsl>
#include <aperture:continuous_corner.glsl>

uniform sampler2D Sharp;
uniform sampler2D Soft;
layout(location=0) in vec2 local;
layout(location=1) in vec2 screen;
layout(location=0) out vec4 pixel;

void main() {
 float d=apertureCornerDistance(local,panel.zw*0.5,profile.x,profile.y);
 float aa=max(fwidth(d),0.0001);
 float coverage=clamp(0.5-d/aa,0.0,1.0);
 if (coverage<=0.0) discard;
 vec3 low=apertureUpsample(Soft,screen);
 vec3 clear=texture(Sharp,screen).rgb;
 vec3 scene=mix(low,clear,optics.w);
 float luma=dot(scene,vec3(0.2126,0.7152,0.0722));
 vec3 color=mix(vec3(luma),scene,optics.x)*optics.y;
 color=mix(color,tint.rgb,tint.a);
 float rim=1.0-smoothstep(0.0,1.4,max(-d,0.0)/aa);
 vec2 normal=local/max(panel.zw*0.5,vec2(1.0));
 float light=clamp(0.52-0.38*normal.y-0.10*normal.x,0.12,1.0);
 float sheen=pow(clamp(0.5-0.5*normal.y,0.0,1.0),3.0)*0.18;
 color=mix(color,vec3(1.0),profile.z*(rim*light+sheen*(1.0-rim)));
 pixel=vec4(clamp(color,0.0,1.0),coverage*optics.z);
}
