vec3 apertureUpsample(sampler2D source,vec2 uv) {
 vec2 d=0.5/vec2(textureSize(source,0));
 vec2 a=vec2(d.x,d.y);
 vec2 b=vec2(d.x,-d.y);
 vec3 corners=texture(source,uv+a).rgb+texture(source,uv-a).rgb;
 corners+=texture(source,uv+b).rgb+texture(source,uv-b).rgb;
 vec3 axes=texture(source,uv+vec2(2.0*d.x,0.0)).rgb+texture(source,uv-vec2(2.0*d.x,0.0)).rgb;
 axes+=texture(source,uv+vec2(0.0,2.0*d.y)).rgb+texture(source,uv-vec2(0.0,2.0*d.y)).rgb;
 return (2.0*corners+axes)/12.0;
}
