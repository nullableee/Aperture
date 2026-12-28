#version 450

layout(location=0) in vec4 clipBox;
layout(location=1) in vec4 geometry;
layout(location=2) in vec2 extent;
layout(location=3) in vec4 colorTop;
layout(location=4) in vec4 colorBottom;
layout(location=5) in vec4 colorRim;

layout(location=0) out vec2 localPos;
layout(location=1) flat out vec4 shape;
layout(location=2) flat out vec4 top;
layout(location=3) flat out vec4 bottom;
layout(location=4) flat out vec4 rim;

vec4 premul(vec4 c) { return vec4(c.rgb*c.a,c.a); }

void main() {
 vec2 side=vec2(gl_VertexIndex&1,gl_VertexIndex>>1)*2.0-1.0;
 gl_Position=vec4(clipBox.xy+side*vec2(1.0,-1.0)*clipBox.zw,0.0,1.0);
 localPos=side*extent;
 shape=geometry;top=premul(colorTop);bottom=premul(colorBottom);rim=premul(colorRim);
}
