import Pico from "./svoxpico.js";

export async function createVoice(read) {
  const [m, ta, sg] = await Promise.all([Pico(), read("analysis.bin"), read("voice.bin")]);
  const alloc = n => m._malloc(n);
  const pointer = p => m.HEAPU32[p >> 2];
  const check = code => { if (code !== 0) throw Error("Pico " + code); };
  const input = alloc(2048), output = alloc(16384), slot = alloc(4), kind = alloc(4);
  function put(s) {
    const bytes = new TextEncoder().encode(s + "\0");
    if (bytes.length > 2048) throw Error("Oversized chunk");
    m.HEAPU8.set(bytes, input);
    return bytes.length;
  }
  check(m._pico_initialize(alloc(2500000), 2500000, slot));
  const sys = pointer(slot);
  function resource(name, data) {
    m.FS.writeFile(name, new Uint8Array(data));
    put(name);
    check(m._pico_loadResource(sys, input, slot));
    const label = alloc(256);
    check(m._pico_getResourceName(sys, pointer(slot), label));
    return label;
  }
  const resources = [resource("ta.bin", ta), resource("sg.bin", sg)];
  put("English");
  check(m._pico_createVoiceDefinition(sys, input));
  for (const label of resources) check(m._pico_addResourceToVoiceDefinition(sys, input, label));
  check(m._pico_newEngine(sys, input, slot));
  const engine = pointer(slot);
  return text => {
    const size = put(text.replace(/[<>\x00]/g," "));
    const pieces = [];
    let samples = 0;
    for (let offset = 0; offset < size;) {
      check(m._pico_putTextUtf8(engine, input + offset, size - offset, slot));
      const count = m.HEAPU16[slot >> 1];
      if (!count) throw Error("Input stalled");
      offset += count;
      for (let i = 0;; i++) {
        const status = m._pico_getData(engine, output, 16384, slot, kind);
        if (status === 200) break;
        if (status !== 201 || i > 200000) throw Error("Synthesis failed "+status+" "+i);
        const n = m.HEAPU16[slot >> 1] / 2;
        if (n) pieces.push(m.HEAP16.slice(output >> 1, (output >> 1) + n));
        samples += n;
      }
    }
    if (!samples) throw Error("Silent voice");
    const pcm = new Float32Array(samples);
    let pos = 0;
    for (const part of pieces) for (const v of part) pcm[pos++] = v / 32768;
    return pcm;
  };
}


