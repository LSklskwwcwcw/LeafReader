"use strict";
let audio, active, voicePromise, epoch = 0;

window.stopReading = () => {
  epoch++;
  if (active) { active.onended = null; active.stop(); active.disconnect(); active = null; }
};

function loadVoice() {
  return import("./voice.js").then(module => module.createVoice(async name => {
    const r = await fetch(name);
    if (!r.ok) throw Error(name);
    return r.arrayBuffer();
  }));
}

window.readEnglish = async (id, text, speed) => {
  stopReading();
  const token = epoch;
  try {
    if (!audio) audio = new AudioContext();
    await audio.resume();
    if (!voicePromise) voicePromise = loadVoice();
    const synthesize = await voicePromise;
    let rest = text.replace(/\s+/g," ").trim();
    function next() {
      if (token !== epoch) return;
      if (!rest) { active = null; LeafBridge.speech(id, false); return; }
      let end = rest.length;
      if (end > 210) {
        const prefix = rest.slice(0,210);
        end = Math.max(...[". ","? ","! ","; ",", "].map(s=>prefix.lastIndexOf(s))) + 1;
        if (end < 50) end = prefix.lastIndexOf(" ");
        if (end < 1) end = 210;
      }
      const pcm = synthesize(rest.slice(0,end));
      rest = rest.slice(end).trim();
      const buffer = audio.createBuffer(1, pcm.length, 16000);
      buffer.copyToChannel(pcm, 0);
      active = audio.createBufferSource();
      active.buffer = buffer;
      active.playbackRate.value = speed;
      active.connect(audio.destination);
      active.onended = () => { try { next(); } catch (_) { fail(); } };
      active.start();
    }
    next();
  } catch (_) { fail(); }
  function fail() {
    if (token !== epoch) return;
    voicePromise = null;
    LeafBridge.speech(id, true);
  }
};
