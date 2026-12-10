#version 150

uniform sampler2D DiffuseSampler;
uniform sampler2D HistorySampler;
uniform float Blend;

in vec2 texCoord;
out vec4 fragColor;

void main() {
    vec4 currentFrame = texture(DiffuseSampler, texCoord);
    if (Blend <= 0.00001) {
        fragColor = currentFrame;
        return;
    }
    vec4 previousFrame = texture(HistorySampler, texCoord);
    fragColor = mix(currentFrame, previousFrame, clamp(Blend, 0.0, 0.32));
}
