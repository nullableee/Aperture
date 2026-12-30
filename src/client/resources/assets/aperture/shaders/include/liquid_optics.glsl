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

vec2 glassCornerProfile(float delta,float r,float power) {
 if (delta>=r) return vec2(0.0,1.0);
 float u=delta/r;
 float x;
 float weight;
 if (power<=2.0) {
  x=0.5*(u+sqrt(2.0-u*u));
  weight=(x-u)/x;
 } else if (power==4.0) {
  float v=u*0.5;
  float v2=v*v;
  x=v+sqrt(sqrt(0.5+8.0*v2*v2)-3.0*v2);
  float q=(x-u)/x;
  weight=q*q*q;
 } else {
  x=1.0;
  for (int i=0;i<3;i++) {
   float y=max(x-u,0.0);
   vec2 deriv=pow(vec2(x,y),vec2(power-1.0));
   x-=(dot(vec2(x,y),deriv)-1.0)/(power*(deriv.x+deriv.y));
  }
  weight=pow(max(x-u,0.0)/x,power-1.0);
 }
 return vec2(r*(1.0-x),1.0/(1.0+weight));
}

vec3 glassBevelField(vec2 p,vec2 halfSize,float radius,float power,float width,float depth) {
 float extent=min(halfSize.x,halfSize.y);
 float r=clamp(radius,0.0,extent);
 float blend=r>0.0?smoothstep(0.65*r,r,width):0.0;
 if (blend<=0.0 || width<=0.0 || r==extent)
  return vec3(glassBevelNormal(p,halfSize,r,power,width),depth);
 vec2 side=halfSize-abs(p);
 float delta=abs(side.x-side.y);
 float e=min(side.x,side.y);
 float inner=min(max(r,width),extent-width);
 vec2 outerProfile=glassCornerProfile(delta,r,power);
 vec2 innerProfile=glassCornerProfile(delta,inner,power);
 float opticalDepth=max(0.0,(e-outerProfile.x)*width/(width+innerProfile.x-outerProfile.x));
 float nearest=mix(outerProfile.y,innerProfile.y,clamp(opticalDepth/width,0.0,1.0));
 if (inner<r && delta<r) {
  float taper=(inner-r)/width;
  opticalDepth=min(opticalDepth,width);
  for (int i=0;i<2;i++) {
   float cr=max(r+taper*opticalDepth,0.0);
   vec2 c=glassCornerProfile(delta,cr,power);
   float derivative=(c.x+delta*(1.0-c.y))/max(cr,1e-6);
   opticalDepth=clamp(opticalDepth+(e-c.x-opticalDepth)/(1.0+taper*derivative),0.0,width);
  }
  nearest=glassCornerProfile(delta,max(r+taper*opticalDepth,0.0),power).y;
 }
 vec2 n=side.x<side.y?vec2(nearest,1.0-nearest):vec2(1.0-nearest,nearest);
 n=normalize(n)*sign(p);
 if (blend<1.0) {
  n=mix(glassBevelNormal(p,halfSize,r,power,width),n,blend);
  n/=max(length(n),1e-6);
  opticalDepth=mix(depth,opticalDepth,blend);
 }
 return vec3(n,opticalDepth);
}

vec3 glassSurfaceNormal(vec2 outward,vec2 position,float depth,float bevel,float thickness) {
 float t=clamp(depth/max(bevel,1e-5),0.0,1.0);
 float rim=bevel>0.0?mix(1.0-smoothstep(0.0,1.0,t),1.0-t,0.65*thickness):0.0;
 vec2 dome=clamp(position,-1.0,1.0)*(0.18*thickness);
 vec2 lateral=outward*rim+dome*(1.0-rim);
 float limit=mix(1.0,0.985,thickness);
 lateral*=min(1.0,limit/max(length(lateral),1e-5));
 return vec3(lateral,sqrt(max(1.0-dot(lateral,lateral),0.0)));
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
