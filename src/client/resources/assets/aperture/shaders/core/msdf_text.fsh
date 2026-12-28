#version 450

uniform sampler2D Atlas;
layout(location=0) in vec2 uv;
layout(location=1) flat in vec2 distanceField;
layout(location=2) flat in vec4 color;
layout(location=0) out vec4 pixel;

void main() {
 vec3 value=texture(Atlas,uv).rgb;
 float median=max(min(value.r,value.g),min(max(value.r,value.g),value.b));
 vec2 unitRange=distanceField.x/vec2(textureSize(Atlas,0));
 vec2 screenTexSize=1.0/max(fwidth(uv),vec2(1e-8));
 float screenRange=max(0.5*dot(unitRange,screenTexSize),max(1.0,0.5/max(distanceField.y,0.1)));
 float coverage=clamp(screenRange*(median-distanceField.y)+0.5,0.0,1.0);
 pixel=color*coverage;
}
