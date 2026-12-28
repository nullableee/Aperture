#version 450

layout(location=0) in vec4 clipBox;
layout(location=1) in vec4 uvBox;
layout(location=2) in vec2 field;
layout(location=3) in vec4 tint;

layout(location=0) out vec2 uv;
layout(location=1) flat out vec2 distanceField;
layout(location=2) flat out vec4 color;

void main() {
 vec2 side=vec2(gl_VertexIndex&1,(gl_VertexIndex>>1)&1);
 gl_Position=vec4(mix(clipBox.xy,clipBox.zw,side),0.0,1.0);
 uv=mix(uvBox.xy,uvBox.zw,side);
 distanceField=field;color=vec4(tint.rgb*tint.a,tint.a);
}
