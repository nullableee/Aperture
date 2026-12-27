float glassLuma(vec3 color) {
 return dot(color,vec3(0.2126,0.7152,0.0722));
}

vec2 glassScreenOffset(vec2 displacement) {
 return vec2(displacement.x,-displacement.y)/max(frame.xy,vec2(1e-5));
}

vec2 glassBevelNormal(vec2 p,vec2 halfSize,float radius,float power,float width) {
 float r=clamp(radius,0.0,min(halfSize.x,halfSize.y));
 vec2 q=abs(p)-halfSize+r;
 vec2 v=max(q,0.0);
 float m=max(v.x,v.y);
 vec2 n;
 if (m>1e-5) {
  vec2 u=v/m;
  n=power==4.0?u*u*u:pow(u,vec2(clamp(power,2.0,8.0)-1.0));
 } else {
  float spread=max(width*0.16,1e-4);
  float side=smoothstep(-spread,spread,q.x-q.y);
  n=vec2(side,1.0-side);
 }
 vec2 orientation=mix(vec2(-1.0),vec2(1.0),step(vec2(0.0),p));
 return normalize(n)*orientation;
}

vec3 glassSurfaceNormal(vec2 outward,float depth,float bevel) {
 float rise=bevel>0.0?1.0-smoothstep(0.0,bevel,depth):0.0;
 return vec3(outward*rise,sqrt(max(1.0-rise*rise,0.0)));
}

vec2 glassBend(vec3 normal,float indexOfRefraction) {
 vec3 ray=refract(vec3(0.0,0.0,-1.0),normal,1.0/indexOfRefraction);
 return ray.xy/max(-ray.z,0.35);
}

vec3 glassAdapt(vec3 color,float strength,float mode) {
 float luma=glassLuma(color);
 float amount=1.0-pow(1.0-strength,2.0);
 float knee=mix(0.28,0.46,mode);
 float excess=max(luma-knee,0.0);
 float shoulder=knee+excess/(1.0+6.5*excess);
 float leveled=mix(luma,min(luma,shoulder),amount);
 float chroma=1.0-0.18*amount*smoothstep(0.5,0.9,luma);
 return mix(vec3(luma),color,chroma)*(luma>1e-5?leveled/luma:1.0);
}
