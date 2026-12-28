#version 450

layout(location=0) in vec4 clipBox;
layout(location=1) in vec4 strokeSize;
layout(location=2) in vec4 geometry;
layout(location=3) in vec4 directions;
layout(location=4) in vec2 style;
layout(location=5) in vec4 color;

layout(location=0) out vec2 localPos;
layout(location=1) flat out vec4 points;
layout(location=2) flat out vec4 arcDirections;
layout(location=3) flat out vec2 parameters;
layout(location=4) flat out vec4 ink;

void main() {
 vec2 side=vec2(gl_VertexIndex&1,gl_VertexIndex>>1)*2.0-1.0;
 gl_Position=vec4(clipBox.xy+side*vec2(1.0,-1.0)*clipBox.zw,0.0,1.0);
 localPos=side*(strokeSize.xy+strokeSize.zw);
 points=geometry;arcDirections=directions;parameters=style;
 ink=vec4(color.rgb*color.a,color.a);
}
