#version 330
#extension GL_ARB_separate_shader_objects : require

uniform sampler2D Background;
uniform sampler2D Composed;
layout(std140) uniform BlurData { vec4 sampleStep; };
layout(location=0) in vec2 uv;
layout(location=0) out vec4 pixel;

const float weights[5]=float[5](1.0,4.0,6.0,4.0,1.0);

void main() {
 vec4 original=texture(Background,uv);
 vec4 delta=vec4(0.0);
 for (int y=0;y<5;++y) for (int x=0;x<5;++x) {
  vec2 p=uv+vec2(float(x-2),float(y-2))*sampleStep.xy;
  delta+=(texture(Composed,p)-texture(Background,p))*weights[x]*weights[y];
 }
 pixel=max(original+delta/256.0,vec4(0.0));
}
