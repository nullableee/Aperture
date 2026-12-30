#version 450

uniform sampler2D Backdrop;

layout(location=0) in vec2 localPos;
layout(location=1) flat in vec4 shape;
layout(location=2) flat in vec4 top;
layout(location=3) flat in vec4 bottom;
layout(location=4) flat in vec4 rim;
layout(location=5) in vec2 screenUv;
layout(location=6) flat in vec2 uvPerUnit;
layout(location=7) flat in float opticalOpacity;
layout(location=0) out vec4 fragColor;

float capsule(vec2 p,vec2 span,float radius) {
 return length(p-clamp(p,-span,span))-radius;
}

float liquidDistance(vec2 p) {
 float r=min(shape.x,shape.y);
 float amount=shape.z;
 vec2 span=shape.xy-r;
 if (amount<=0.0) return capsule(p,span,r);
 float skew=shape.w;
 float stretch=min(shape.x*1.08,r*1.52)*amount*0.58;
 float left=-span.x-stretch*(0.5+0.12*skew);
 float right=span.x+stretch*(0.5-0.12*skew);
 vec2 axis=clamp(p,vec2(left,-span.y),vec2(right,span.y));
 float t=smoothstep(0.0,1.0,(axis.x-left)/max(right-left,1e-5));
 float profile=r*(1.0-0.055*amount+0.035*amount*skew*(2.0*t-1.0));
 return length(p-axis)-profile;
}

vec2 opticalBend(vec3 normal,float indexOfRefraction) {
 vec3 ray=refract(vec3(0.0,0.0,-1.0),normal,1.0/indexOfRefraction);
 return ray.xy/max(-ray.z,0.35);
}

void main() {
 float d=liquidDistance(localPos);
 float aa=max(fwidth(d),1e-5);
 float coverage=clamp(0.5-d/aa,0.0,1.0);
 if (coverage<=0.0) discard;
 float radius=min(shape.x,shape.y);
 float depth=max(-d,0.0);
 float e=max(radius*0.015,0.001);
 vec2 grad=vec2(liquidDistance(localPos+vec2(e,0.0))-liquidDistance(localPos-vec2(e,0.0)),
  liquidDistance(localPos+vec2(0.0,e))-liquidDistance(localPos-vec2(0.0,e)))/(2.0*e);
 vec2 outward=grad/max(1.0,length(grad));
 float morph=shape.z;
 float bevel=radius*(0.52+0.12*morph);
 float t=clamp(depth/max(bevel,1e-5),0.0,1.0);
 float curvature=1.0-smoothstep(0.0,1.0,t);
 vec2 position=clamp(localPos/max(shape.xy,vec2(1e-5)),vec2(-1.25),vec2(1.25));
 vec2 lateral=outward*curvature*(0.9+0.045*morph)+position*0.12*(1.0-curvature);
 lateral*=min(1.0,0.98/max(length(lateral),1e-5));
 vec3 normal=vec3(lateral,sqrt(max(1.0-dot(lateral,lateral),1e-5)));
 float thickness=radius*(1.04+0.30*morph);
 vec2 magnification=-position*radius*(0.13+0.055*morph)*(1.0-0.65*curvature);
 float spread=0.012+0.010*morph;
 vec2 greenShift=opticalBend(normal,1.46)*thickness+magnification;
 vec2 redShift=opticalBend(normal,1.46-spread)*thickness+magnification;
 vec2 blueShift=opticalBend(normal,1.46+spread)*thickness+magnification;
 vec3 scene;
 scene.r=texture(Backdrop,screenUv+redShift*uvPerUnit).r;
 scene.g=texture(Backdrop,screenUv+greenShift*uvPerUnit).g;
 scene.b=texture(Backdrop,screenUv+blueShift*uvPerUnit).b;

 vec4 tint=mix(top,bottom,clamp(localPos.y/max(shape.y*2.0,1e-5)+0.5,0.0,1.0));
 scene=scene*(1.0-tint.a)+tint.rgb;
 float facing=dot(outward,vec2(-0.385,-0.923));
 float illumination=pow(max(facing,0.0),2.0);
 float against=pow(max(-facing,0.0),2.0);
 float shoulder=smoothstep(0.02,0.18,t)*(1.0-smoothstep(0.55,1.0,t));
 float innerReturn=smoothstep(0.30,0.48,t)*(1.0-smoothstep(0.65,0.90,t));
 float fresnel=0.035+0.965*pow(1.0-normal.z,5.0);
 float specular=illumination*(0.025+0.22*fresnel)*curvature+0.075*illumination*shoulder+0.035*against*innerReturn;
 scene*=1.0-0.085*against*shoulder;
 scene=mix(scene,vec3(1.0),specular);
 float rimWidth=max(0.60*aa,radius*0.038);
 float inner=clamp(0.5-(d+rimWidth)/aa,0.0,1.0);
 float ring=clamp(coverage-inner,0.0,coverage);
 vec4 edge=rim*(0.24+0.60*illumination);
 float alpha=coverage*opticalOpacity;
 fragColor=vec4((scene*(coverage-edge.a*ring)+edge.rgb*ring)*opticalOpacity,alpha);
}
