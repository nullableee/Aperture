#version 330
#extension GL_ARB_separate_shader_objects : require

#include <aperture:liquid_glass_data.glsl>
layout(location=0) out vec2 local;
layout(location=1) out vec2 screen;

void main() {
 vec2 corner=vec2(gl_VertexIndex & 1,(gl_VertexIndex >> 1) & 1);
 vec2 p=mix(bounds.xy,bounds.zw,corner);
 local=p-panel.xy-panel.zw*0.5;
 screen=vec2(p.x/frame.x,1.0-p.y/frame.y);
 gl_Position=vec4(screen*2.0-1.0,0.0,1.0);
}
