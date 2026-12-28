#version 450

layout(location=0) in vec2 localPos;
layout(location=1) flat in vec4 shape;
layout(location=2) flat in vec4 top;
layout(location=3) flat in vec4 bottom;
layout(location=4) flat in vec4 rim;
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
 float separation=min(shape.x*1.08,r*1.52)*amount;
 vec2 core=span*(1.0-amount);
 float leftR=r*(1.0-amount*(0.14+0.12*skew));
 float rightR=r*(1.0-amount*(0.14-0.12*skew));
 float left= capsule(p+vec2(separation*(0.5+0.18*skew),0.0),core,leftR);
 float right=capsule(p-vec2(separation*(0.5-0.18*skew),0.0),core,rightR);
 float k=max(r*0.44*amount,1e-5);
 float blend=max(k-abs(left-right),0.0)/k;
 return min(left,right)-0.25*k*blend*blend;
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
  liquidDistance(localPos+vec2(0.0,e))-liquidDistance(localPos-vec2(0.0,e)));
 vec2 normal=grad/max(length(grad),1e-5);
 float illumination=pow(max(dot(normal,vec2(-0.385,-0.923)),0.0),2.0);
 vec4 fill=mix(top,bottom,clamp(localPos.y/max(shape.y*2.0,1e-5)+0.5,0.0,1.0));
 float sheen=illumination*0.085*exp(-depth/max(radius*0.22,1e-5));
 fill.rgb=mix(fill.rgb,vec3(fill.a),sheen);
 float rimWidth=max(0.60*aa,radius*0.038);
 float inner=clamp(0.5-(d+rimWidth)/aa,0.0,1.0);
 float ring=clamp(coverage-inner,0.0,coverage);
 vec4 edge=rim*(0.52+0.48*illumination);
 fragColor=fill*coverage+(edge-fill*edge.a)*ring;
}
