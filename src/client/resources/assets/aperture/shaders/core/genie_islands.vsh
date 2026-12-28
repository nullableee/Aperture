#version 450

#include <aperture:genie_islands_data.glsl>

layout(location=0) out vec2 localPos;
layout(location=1) out vec2 sampleUv;

void main() {
 float t=clamp(motion.x,0.0,1.0);
 float row=float(gl_VertexIndex>>1)/96.0;
 float side=float(gl_VertexIndex&1);
 vec2 padding=motion.w/max(sourceRect.zw,vec2(1e-5));
 vec2 uv=mix(-padding,vec2(1.0)+padding,vec2(side,row));
 float bottomPull=smoothstep(0.0,0.42,t);
 float upperFlow=smoothstep(0.24,1.0,t);
 float anchorBottom=destination.y+destination.w*0.5;
 float anchorTop=destination.y-destination.w*0.5;
 float bottomY=mix(sourceRect.y+sourceRect.w,anchorBottom,bottomPull);
 float topY=min(mix(sourceRect.y,anchorTop,upperFlow),bottomY-max(1e-4,min(sourceRect.w,destination.w)*0.25));
 float rowY=mix(topY,bottomY,clamp(uv.y,0.0,1.0));
 float tunnelLength=anchorBottom-sourceRect.y;
 float path=tunnelLength>1e-5?clamp((rowY-sourceRect.y)/tunnelLength,0.0,1.0):mix(clamp(uv.y,0.0,1.0),1.0,upperFlow);
 float taper=bottomPull*smoothstep(0.0,1.0,path);
 float suction=mix(taper,1.0,smoothstep(0.82,1.0,t));
 float center=mix(sourceRect.x+sourceRect.z*0.5,destination.x,suction);
 float width=mix(sourceRect.z,destination.z,suction);
 vec2 pixel=vec2(center+(uv.x-0.5)*width,mix(topY,bottomY,uv.y));
 gl_Position=vec4(pixel.x/viewport.x*2.0-1.0,1.0-pixel.y/viewport.y*2.0,0.0,1.0);
 localPos=(uv-0.5)*sourceRect.zw;
 vec2 original=(sourceRect.xy+uv*sourceRect.zw)/viewport.xy;
 sampleUv=vec2(original.x,1.0-original.y);
}
