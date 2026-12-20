import assert from "node:assert/strict";
import {readFileSync} from "node:fs";
import {createVoice} from "../app/src/offline/assets/mt/voice.js";
const voice = await createVoice(name => readFileSync(new URL("../app/src/offline/assets/mt/"+name, import.meta.url)));
for (const text of ["river","A small river runs through our town.","different","The city is changing. ".repeat(9)]) {
  const pcm = voice(text);
  assert.ok(pcm.length > 1600 && pcm.some(x => Math.abs(x) > .05));
  console.log(text.length, "characters", pcm.length/16000, "seconds");
}
