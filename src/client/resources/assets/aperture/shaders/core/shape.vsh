#version 450

layout(location=0) in vec4 clipBox;
layout(location=1) in vec4 shapeSize;
layout(location=2) in vec3 edgeStyle;
layout(location=3) in vec4 colorTL;
layout(location=4) in vec4 colorTR;
layout(location=5) in vec4 colorBR;
layout(location=6) in vec4 colorBL;
layout(location=7) in vec4 colorEdge;

layout(location=0) out vec2 localPos;
layout(location=1) flat out vec2 halfSize;
layout(location=2) flat out vec3 edge;
layout(location=3) flat out vec4 tl;
layout(location=4) flat out vec4 tr;
layout(location=5) flat out vec4 br;
layout(location=6) flat out vec4 bl;
layout(location=7) flat out vec4 stroke;

vec4 premul(vec4 c) { return vec4(c.rgb*c.a,c.a); }

void main() {
 vec2 side=vec2(gl_VertexIndex&1,gl_VertexIndex>>1)*2.0-1.0;
 gl_Position=vec4(clipBox.xy+side*vec2(1.0,-1.0)*clipBox.zw,0.0,1.0);
 localPos=side*(shapeSize.xy+shapeSize.zw);
 halfSize=shapeSize.xy;edge=edgeStyle;
 tl=premul(colorTL);tr=premul(colorTR);br=premul(colorBR);bl=premul(colorBL);stroke=premul(colorEdge);
}
