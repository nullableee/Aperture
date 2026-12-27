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

vec3 apertureReadableBlur(vec2 uv) {
  vec3 blurred=apertureUpsample(Soft,uv);
  vec2 texel=1.0/vec2(textureSize(Sharp,0));
  vec2 logical=max(frame.zw,vec2(0.01));
  vec2 radius=texel*clamp(vec2(0.42)/logical,vec2(0.80),vec2(2.6));
  vec2 diag=vec2(radius.x,-radius.y);
  vec3 medium=0.25*(texture(Sharp,uv+radius).rgb+texture(Sharp,uv-radius).rgb
   +texture(Sharp,uv+diag).rgb+texture(Sharp,uv-diag).rgb);
  float saturation=max(medium.r,max(medium.g,medium.b))-min(medium.r,min(medium.g,medium.b));
  float preserve=0.06+0.58/(1.0+60.0*saturation*saturation);
  return mix(blurred,medium,preserve);
}

void main() {
 vec2 halfSize=panel.zw*0.5;
 float d=apertureCornerDistance(local,halfSize,profile.x,profile.y);
 float aa=max(fwidth(d),0.0001);
 float coverage=clamp(0.5-d/aa,0.0,1.0);
 if (lighting.w>1.5) {
  if (coverage<=0.0) discard;
  pixel=vec4(apertureReadableBlur(screen),coverage*optics.z);
  return;
 }

 float depth=max(-d,0.0);
 float extent=min(halfSize.x,halfSize.y);
 float bevel=min(lens.z,extent);
 float shadow=0.0;
 vec3 shadowColor=vec3(0.0);
 if (profile.w>0.0 && bevel>0.0 && coverage<1.0) {
  float spread=bevel*0.9;
  float shadowDistance=apertureCornerDistance(local-vec2(0.0,bevel*0.16),halfSize,profile.x,profile.y);
  float falloff=1.0-smoothstep(0.0,spread,max(shadowDistance,0.0));
  if (falloff>0.0) {
   vec3 underneath=texture(Soft,screen).rgb;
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
 float mode=lighting.w;
 vec2 outward=glassBevelNormal(local,halfSize,profile.x,profile.y,max(bevel,aa));
 vec3 normal=glassSurfaceNormal(outward,depth,bevel);
 float slope=length(normal.xy);
 float activity=1.0-exp(-refraction*0.42);

 vec2 field=glassBend(normal,1.46)*refraction;
 vec2 magnification=-local/max(halfSize,vec2(1e-5))*refraction*mix(0.08,0.18,mode);
 vec2 shift=mix(magnification,field,smoothstep(0.0,0.5,slope));
 vec2 uv=screen+glassScreenOffset(shift);
 float lip=smoothstep(0.08,0.78,slope);
 float clarity=mix(optics.w,1.0,lip*activity*mix(0.56,0.40,mode));

 vec3 clear=texture(Sharp,uv).rgb;
 if (lens.y>0.0 && refraction>0.0 && slope>0.015) {
  float separation=lens.y*0.10;
  vec2 red=glassBend(normal,1.46-separation)*refraction;
  vec2 blue=glassBend(normal,1.46+separation)*refraction;
  float blend=smoothstep(0.0,0.5,slope);
  clear.r=texture(Sharp,uv+glassScreenOffset((red-field)*blend)).r;
  clear.b=texture(Sharp,uv+glassScreenOffset((blue-field)*blend)).b;
 }

 vec3 scene=clear;
 if (clarity<0.9999) {
  vec3 backdrop=mode<0.5?apertureReadableBlur(uv):apertureUpsample(Soft,uv);
  scene=mix(backdrop,clear,clarity);
 }
 vec3 ambient=scene;
 if (lighting.x>0.0 && slope>0.015) {
  float reach=depth+min(bevel*0.6+refraction*0.4,18.0);
  ambient=texture(Soft,screen+glassScreenOffset(outward*reach)).rgb;
 }
 float spill=lighting.x*smoothstep(0.02,0.78,slope);
 vec3 tintColor=clamp(tint.rgb+(ambient-vec3(glassLuma(ambient)))*spill*0.3,0.0,1.0);
 vec3 color=mix(vec3(glassLuma(scene)),scene,optics.x)*optics.y;
 color=mix(color,tintColor,tint.a);
 color=mix(color,ambient,spill*mix(0.15,0.10,mode));
 color=glassAdapt(color,lighting.y,mode);

 float fresnel=lens.w*pow(clamp(1.0-normal.z,0.0,1.0),4.0);
 float rim=1.0-smoothstep(0.25,1.6,depth/aa);
 float facing=dot(outward,vec2(-0.56,-0.828493));
 float falloff=smoothstep(0.01,0.76,slope);
 float shade=profile.z*max(-facing,0.0)*falloff*0.32;
 color*=1.0-shade;

 vec3 reflected=mix(vec3(1.0),clamp(ambient*0.85+0.20,0.0,1.0),lighting.x*0.73);
 float key=pow(max(dot(normal,vec3(-0.32,-0.48,0.816823)),0.0),32.0);
 float fill=pow(max(dot(normal,vec3(0.36,0.24,0.901554)),0.0),44.0);
 float specular=lighting.z*falloff*(0.23*key+0.065*fill);
 float edgeLight=profile.z*rim*(0.12+0.68*max(facing,0.0));
 float reflection=fresnel*(0.17+0.25*max(facing,0.0));
 color=mix(color,reflected,clamp(specular+edgeLight+reflection,0.0,0.66));
 float alpha=coverage*optics.z;
 float shadowUnder=shadow*(1.0-alpha);
 float combined=alpha+shadowUnder;
 color=(clamp(color,0.0,1.0)*alpha+shadowColor*shadowUnder)/max(combined,1e-6);
 pixel=vec4(color,combined);
}
