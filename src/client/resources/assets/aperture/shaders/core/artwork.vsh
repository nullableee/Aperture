#version 450

layout(location=0) in vec4 clipBox;
layout(location=1) in vec4 imageSize;
layout(location=2) in vec4 uvBox;
layout(location=3) in vec2 style;

layout(location=0) out vec2 localPos;
layout(location=1) flat out vec2 halfSize;
layout(location=2) flat out vec4 uvBounds;
layout(location=3) flat out vec2 material;

void main() {
 vec2 side=vec2(gl_VertexIndex&1,gl_VertexIndex>>1)*2.0-1.0;
 gl_Position=vec4(clipBox.xy+side*vec2(1.0,-1.0)*clipBox.zw,0.0,1.0);
 localPos=side*(imageSize.xy+imageSize.zw);
 halfSize=imageSize.xy;uvBounds=uvBox;material=style;
}
