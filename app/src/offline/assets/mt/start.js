"use strict";
(async()=>{
 const read=async name=>{
   const res=await fetch(name);
   if(!res.ok)throw Error(name);
   return res.arrayBuffer();
 };
 const script=async name=>URL.createObjectURL(new Blob([await read(name)],{type:'application/javascript'}));
 const [workerURL,glue,binary,model,lex,srcvocab,trgvocab]=await Promise.all([
    script('worker.js'),script('glue.js'),read('engine.wasm'),read('model.bin'),
    read('lex.bin'),read('srcvocab.bin'),read('trgvocab.bin')
 ]);
 const runner=new Worker(workerURL);
 runner.onerror=ev=>LeafBridge.reply(0,'',String(ev.message||'worker'));
 runner.onmessage=({data})=>{
    if(data.id===0){URL.revokeObjectURL(workerURL);URL.revokeObjectURL(glue);}
    LeafBridge.reply(data.id,data.result||'',data.error||'');
 };
 window.translateLocal=(id,texts)=>runner.postMessage({id,texts});
 runner.postMessage({id:0,glue,binary,model,lex,srcvocab,trgvocab},[binary,model,lex,srcvocab,trgvocab]);
})().catch(e=>LeafBridge.reply(0,'',String(e)));
