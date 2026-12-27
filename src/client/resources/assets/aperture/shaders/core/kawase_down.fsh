#version 330
#extension GL_ARB_separate_shader_objects : require

uniform sampler2D Backdrop;
layout(location=0) in vec2 uv;
layout(location=0) out vec4 pixel;

void main() {
 vec2 d=0.5/vec2(textureSize(Backdrop,0));
 vec2 b=vec2(d.x,-d.y);
 vec3 sum=texture(Backdrop,uv).rgb*4.0;
 sum+=texture(Backdrop,uv+d).rgb+texture(Backdrop,uv-d).rgb;
 sum+=texture(Backdrop,uv+b).rgb+texture(Backdrop,uv-b).rgb;
 pixel=vec4(sum*0.125,1.0);
}
