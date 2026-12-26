#version 150

// COPY DH DEPTH INTO THE MAIN Z-BUFFER.
// The DH composite (apply.frag) transfers only the COLOR of LODs into the main
// FBO; depth there remains sky (1.0), so distant geometry (missile meshes)
// always tests "closer" than LODs in the native depth test. This pass reads
// the DH DEPTH32F texture and writes it into gl_FragDepth of the MAIN buffer.
//
// Conversion: DH projection window-Z -> distance -> window-Z of our extended
// projection (near=0.05, far=8e6 => ndcZ ~= 1 - 0.1/dist) so that comparisons
// against already-written vanilla geometry and subsequent far content are correct.
//
uniform sampler2D Sampler0;
uniform vec4 DhDepthRow;
uniform float DhFar;
// Clip planes of OUR extended projection (where depth is encoded to).
uniform float OutNear;
uniform float OutFar;
// Lower bound of DH depth validity: mirrors the dither-fade zone of
// "Fade Nearby DH LODs". Inside it the DEPTH32F is stochastic noise
// (bayer-discard in the DH terrain shader) and must not be copied.
uniform float DhFadeMaskDist;
// LOD depth convention: > 0.5 = REVERSE_Z, otherwise FORWARD_Z.
uniform float DhReverseZ;
// LOD NDC Z range: > 0.5 = [0, 1] (e.g. Voxy ZeroToOne / Blaze3D), otherwise [-1, 1] (OpenGL).
uniform float DhZeroToOne;

in vec2 uv;
out vec4 fragColor;

void main() {
    float d = texture(Sampler0, uv).r;
    bool reverseZ = DhReverseZ > 0.5;
    // The clear value is not geometry. Bob can move valid reverse-Z below 0.5.
    if (reverseZ ? d <= 0.0 : d >= 1.0) discard;
    float ndcZ = (DhZeroToOne > 0.5) ? d : (d * 2.0 - 1.0);
    float invW = dot(DhDepthRow, vec4(uv * 2.0 - 1.0, ndcZ, 1.0));
    if (invW <= 1.0 / DhFar) discard;
    float dist = 1.0 / invW;
    if (dist < DhFadeMaskDist) discard;
    // Exact window of OUR projection: window = 1 - fnEff/dist, fnEff = F*N/(F-N).
    // IMPORTANT: this used to be "1 - 0.1/dist" - wrong fnEff (correct is 0.05
    // for N=0.05/F=8e6), which made every occluder look twice as close and cut
    // the mushroom while being BEHIND it ("the mushroom slides back on fly-away").
    float fnEff = (OutFar * OutNear) / (OutFar - OutNear);
    float biasedDist = dist * 1.0001;
    gl_FragDepth = clamp(1.0 - fnEff / biasedDist, 0.0, 1.0);
    fragColor = vec4(0.0);
}
