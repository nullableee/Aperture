#version 450

layout(location=0) in vec2 localPos;
layout(location=1) flat in vec4 points;
layout(location=2) flat in vec4 arcDirections;
layout(location=3) flat in vec2 parameters;
layout(location=4) flat in vec4 ink;
layout(location=0) out vec4 fragColor;

float cross2(vec2 a,vec2 b) { return a.x*b.y-a.y*b.x; }

float segmentDistance(vec2 p,vec2 a,vec2 b) {
 vec2 offset=p-a;
 vec2 axis=b-a;
 float square=dot(axis,axis);
 float t=square>1e-12?clamp(dot(offset,axis)/square,0.0,1.0):0.0;
 return length(offset-axis*t);
}

float arcDistance(vec2 p,float radius,vec2 start,vec2 end,float kind) {
 float radial=abs(length(p)-radius);
 if (kind==3.0) return radial;
 if (kind==4.0) return segmentDistance(p,radius*start,radius*end);
 bool after=cross2(start,p)>=0.0;
 bool before=cross2(p,end)>=0.0;
 if (kind==1.0?after&&before:after||before) return radial;
 return min(length(p-radius*start),length(p-radius*end));
}

void main() {
 float distance=parameters.y==0.0
  ? segmentDistance(localPos,points.xy,points.zw)
  : arcDistance(localPos-points.xy,points.z,arcDirections.xy,arcDirections.zw,parameters.y);
 float d=distance-parameters.x;
 fragColor=ink*clamp(0.5-d/max(fwidth(d),1e-6),0.0,1.0);
}
