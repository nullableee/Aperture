layout(std140) uniform GenieData {
 vec4 sourceRect;
 vec4 viewport;
 vec4 destination;
 vec4 motion;
 vec4 shadowTint;
 vec4 maskInfo;
 vec4 islands[5];
 vec4 styles[5];
};
