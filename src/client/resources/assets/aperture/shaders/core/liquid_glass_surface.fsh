#version 330
#extension GL_ARB_separate_shader_objects : require

#include <aperture:liquid_glass_data.glsl>
#include <aperture:kawase_filter.glsl>
#include <aperture:continuous_corner.glsl>
#include <aperture:liquid_optics.glsl>

uniform sampler2D Sharp;
uniform sampler2D Soft;
layout(location=0) in vec2 local;
layout(location=1) in vec2 screen;
layout(location=0) out vec4 pixel;

vec3 softSample(vec2 uv) {
 if (blurControl.x<=0.0) return texture(Sharp,uv).rgb;
 vec3 soft=texture(Soft,uv).rgb;
 return blurControl.x>=1.0?soft:mix(texture(Sharp,uv).rgb,soft,blurControl.x);
}

vec3 blurredSample(vec2 uv) {
 if (blurControl.x<=0.0) return texture(Sharp,uv).rgb;
 vec3 soft=apertureUpsample(Soft,uv);
 return blurControl.x>=1.0?soft:mix(texture(Sharp,uv).rgb,soft,blurControl.x);
}

void main() {
 vec2 halfSize=panel.zw*0.5;
 float d=apertureCornerDistance(local,halfSize,profile.x,profile.y);
 float aa=max(fwidth(d),0.0001);
 float coverage=clamp(0.5-d/aa,0.0,1.0);
 if (lighting.w>1.5) {
  if (coverage<=0.0) discard;
  pixel=vec4(blurredSample(screen),coverage*optics.z);
  return;
 }

 vec2 neutralLight=vec2(-0.56,-0.86);
 vec2 light=frame.w<0.0?frame.zw:neutralLight;
 vec2 tilt=light-neutralLight;
 float depth=max(-d,0.0);
 float extent=min(halfSize.x,halfSize.y);
 float bevel=min(lens.z,extent);
 float shadow=0.0;
 vec3 shadowColor=vec3(0.0);
 if (profile.w>0.0 && bevel>0.0 && coverage<1.0) {
  float spread=bevel*0.9;
  vec2 castDirection=normalize(vec2(-0.8*tilt.x,1.0-0.45*tilt.y));
  float shadowDistance=apertureCornerDistance(local-castDirection*(bevel*0.16),halfSize,profile.x,profile.y);
  float falloff=1.0-smoothstep(0.0,spread,max(shadowDistance,0.0));
  if (falloff>0.0) {
   vec3 underneath=softSample(screen);
   float adaptive=mix(0.68,1.0,smoothstep(0.12,0.65,glassLuma(underneath)));
   shadow=profile.w*falloff*falloff*adaptive*(1.0-coverage)*optics.z;
   shadowColor=underneath*0.10;
  }
 }
 if (coverage<=0.0) {
  if (shadow<=0.0) discard;
  pixel=vec4(shadowColor,shadow);
  return;
 }

 float refraction=min(lens.x,extent*0.85);
 float thickness=bevel>0.0?blurControl.y:0.0;
 float travel=min(refraction*(1.0+0.66*thickness),extent*0.85);
 float mode=lighting.w;
 vec3 optical=glassBevelField(local,halfSize,profile.x,profile.y,bevel,depth);
 vec2 outward=optical.xy;
 vec2 position=local/max(halfSize,vec2(1e-5));
 float t=clamp(optical.z/max(bevel,aa),0.0,1.0);
 float shoulderBand=smoothstep(0.02,0.16,t)*(1.0-smoothstep(0.55,1.0,t));
 float innerReturn=smoothstep(0.30,0.48,t)*(1.0-smoothstep(0.64,0.88,t));
 vec3 normal=glassSurfaceNormal(outward,position,optical.z,bevel,thickness);
 float slope=length(normal.xy);
 float activity=1.0-exp(-travel*0.42);

 vec2 field=glassBend(normal,1.46)*travel;
 vec2 magnification=-position*refraction*mix(0.08,0.18,mode)*(1.0+3.0*thickness);
 vec2 shift=mix(magnification,field,smoothstep(0.0,0.5,slope));
 vec2 uv=screen+glassScreenOffset(shift);
 float lip=smoothstep(0.08,0.78,slope);
 float lipMask=1.0-smoothstep(0.0,max(aa,min(bevel,18.0)),optical.z);
 lip*=mix(1.0,lipMask,smoothstep(18.0,32.0,bevel)*(1.0-mode));
 float clarity=mix(optics.w,1.0,clamp(lip*activity*mix(0.56,0.40,mode)*(1.0+0.25*thickness),0.0,1.0));

 vec3 clear=texture(Sharp,uv).rgb;
 if (lens.y>0.0 && refraction>0.0 && slope>0.015) {
  float separation=lens.y*0.10;
  vec2 red=glassBend(normal,1.46-separation)*travel;
  vec2 blue=glassBend(normal,1.46+separation)*travel;
  float blend=smoothstep(0.0,0.5,slope);
  clear.r=texture(Sharp,uv+glassScreenOffset((red-field)*blend)).r;
  clear.b=texture(Sharp,uv+glassScreenOffset((blue-field)*blend)).b;
 }

 vec3 scene=clear;
 if (blurControl.x>0.0 && clarity<0.9999) {
  float effectiveClarity=blurControl.x>=1.0?clarity:1.0-(1.0-clarity)*blurControl.x;
  scene=mix(apertureUpsample(Soft,uv),clear,effectiveClarity);
 }
 vec3 ambient=scene;
 if (lighting.x>0.0 && slope>0.015) {
  float reach=depth+min(bevel*0.6+travel*0.4,18.0+6.0*thickness);
  ambient=softSample(screen+glassScreenOffset(outward*reach));
 }
 float spill=lighting.x*smoothstep(0.02,0.78,slope);
 vec3 tintColor=clamp(tint.rgb+(ambient-vec3(glassLuma(ambient)))*spill*0.3,0.0,1.0);
 vec3 color=mix(vec3(glassLuma(scene)),scene,optics.x)*optics.y;
 color=mix(color,tintColor,tint.a*(1.0-0.23*thickness*shoulderBand));
 color=mix(color,ambient,spill*mix(0.15,0.10,mode));
 color=glassAdapt(color,lighting.y,mode);

 float fresnel=lens.w*pow(clamp(1.0-normal.z,0.0,1.0),3.0);
 float rimWidth=max(1.4*aa,min(0.07*bevel,1.35));
 float rim=1.0-smoothstep(0.18*aa,rimWidth,depth);
 float facing=dot(outward,light)/max(abs(outward.x)+abs(outward.y),1e-5);
 float key=clamp(facing*0.5+0.5,0.0,1.0);
 float lightWidth=max(aa,min(bevel*0.76,8.0));
 float shoulder=1.0-smoothstep(0.0,lightWidth,optical.z);
 float inner=smoothstep(0.02,0.22,t)*(1.0-smoothstep(0.44,1.0,t));
 float faceHeight=clamp(0.5+0.5*(position.y*(1.0-0.28*tilt.y)-0.36*position.x*tilt.x),0.0,1.0);
 float shade=profile.z*(inner*(0.018+0.24*(1.0-key))+0.055*faceHeight+rim*0.08*(1.0-key));
 shade+=thickness*(0.13*shoulderBand*(1.0-key)*(1.0-key)+0.03*innerReturn*key+0.025*faceHeight*smoothstep(0.7,1.0,t));
 color*=1.0-shade;

 vec3 reflected=mix(vec3(1.0),clamp(ambient*0.62+0.40,0.0,1.0),lighting.x*0.63);
 float gloss=lighting.z*shoulder*(0.012+0.11*key);
 float edgeLight=profile.z*rim*(0.14+0.92*key);
 float reflection=fresnel*(0.10+0.15*key)*(1.0-smoothstep(0.0,max(aa,min(bevel,12.0)),optical.z));
 reflection+=thickness*lens.w*(shoulderBand*(0.09+0.16*key*key)+0.09*innerReturn*(1.0-key));
 float lift=lighting.z*(1.0-faceHeight)*(0.024+0.05*thickness*smoothstep(0.68,1.0,t));
 color=mix(color,reflected,clamp(gloss+edgeLight+reflection+lift,0.0,0.72));
 float alpha=coverage*optics.z;
 float shadowUnder=shadow*(1.0-alpha);
 float combined=alpha+shadowUnder;
 color=(clamp(color,0.0,1.0)*alpha+shadowColor*shadowUnder)/max(combined,1e-6);
 pixel=vec4(color,combined);
}
