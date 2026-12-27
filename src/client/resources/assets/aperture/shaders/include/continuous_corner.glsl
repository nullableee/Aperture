#ifndef APERTURE_CONTINUOUS_CORNER
#define APERTURE_CONTINUOUS_CORNER

float apertureCornerDistance(vec2 p,vec2 halfSize,float radius,float power) {
 float r=clamp(radius,0.0,min(halfSize.x,halfSize.y));
 vec2 q=abs(p)-halfSize+r;
 vec2 v=max(q,0.0);
 float n;
 if (power<=2.0) n=length(v);
 else {
  float m=max(v.x,v.y);
  vec2 u=v/max(m,1e-8);
  if (power==4.0) { u*=u;n=m*sqrt(sqrt(dot(u,u))); }
  else {
   float k=clamp(power,2.0,8.0);
   n=m*pow(dot(pow(u,vec2(k)),vec2(1.0)),1.0/k);
  }
 }
 return min(max(q.x,q.y),0.0)+n-r;
}

#endif
