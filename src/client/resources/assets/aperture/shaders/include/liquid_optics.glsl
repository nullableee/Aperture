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

vec4 glassBevelField(vec2 p,vec2 halfSize,float radius,float power,float width,float depth) {
 float extent=min(halfSize.x,halfSize.y);
 float r=clamp(radius,0.0,extent);
 float k=clamp(power,2.0,8.0);
 if (width<=1e-5) return vec4(glassBevelNormal(p,halfSize,r,k,width),depth,r);
 vec2 side=halfSize-abs(p);
 float delta=abs(side.x-side.y);
 float e=min(side.x,side.y);
 float inner=min(max(r,width*0.55),extent-width);
 float taper=(inner-r)/width;
 vec2 outerProfile=glassCornerProfile(delta,r,k);
 vec2 innerProfile=glassCornerProfile(delta,inner,k);
 float opticalDepth=clamp((e-outerProfile.x)*width/max(width+innerProfile.x-outerProfile.x,1e-5),0.0,width);
 for (int i=0;i<3;i++) {
  float cr=max(r+taper*opticalDepth,0.0);
  vec2 c=glassCornerProfile(delta,cr,k);
  float derivative=(c.x+delta*(1.0-c.y))/max(cr,1e-6);
  opticalDepth=clamp(opticalDepth+(e-c.x-opticalDepth)/max(1.0+taper*derivative,1e-4),0.0,width);
 }
 float cr=max(r+taper*opticalDepth,0.0);
 float nearest=glassCornerProfile(delta,cr,k).y;
 vec2 n=side.x<side.y?vec2(nearest,1.0-nearest):vec2(1.0-nearest,nearest);
 n*=sign(p);
 n/=max(length(n),1e-6);
 return vec4(n,opticalDepth,cr);
}

vec3 glassSurfaceNormal(vec2 outward,float depth,float bevel) {
 float rise=bevel>0.0?1.0-smoothstep(0.0,bevel,depth):0.0;
 return vec3(outward*rise,sqrt(max(1.0-rise*rise,0.0)));
}

vec2 glassBend(vec4 optical,vec2 local,vec2 halfSize,float power,float bevel,float refraction,float indexOfRefraction,vec2 magnification) {
 if (bevel<=1e-5) return magnification;
 float strength=min(refraction*sqrt(max(indexOfRefraction*indexOfRefraction-1.0,0.0)),bevel*0.55);
 vec2 side=halfSize-abs(local);
 float delta=abs(side.x-side.y);
 float cornerStrength=min(strength,optical.w*0.72/max(power-1.0,1.0));
 float corner=1.0-smoothstep(optical.w,optical.w+max(max(2.0*strength,bevel*0.5),1e-4),delta);
 float shoulder=1.0-clamp(optical.z/bevel,0.0,1.0);
 float slope=mix(pow(shoulder,1.30),1.0-smoothstep(0.0,bevel,optical.z),corner);
 return mix(magnification,-optical.xy*mix(strength,cornerStrength,corner),slope);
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
