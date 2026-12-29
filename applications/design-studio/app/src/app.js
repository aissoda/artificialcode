import { addObject, moveObject, resizeObject, renameObject, reorderLayer, updateObject, deserialize, setFrameLayout, layoutObjects, renderOrder, isLayoutManaged, createComponent, addInstance, setComponentVariant, setVariable, setPrototypeLink, exportFrameSvg } from './model.js';
import { beginDrag, updateDrag, finishDrag } from './drag.js';
import { startGesture, gestureMatches, clearGesture } from './gesture.js';
import { DocumentController } from './controller.js';
const requiresMemoryStorage = document.documentElement.hasAttribute('data-require-memory-storage');
const memoryStorage = window.__OPEN_STUDIO_MEMORY_STORAGE__;
if (requiresMemoryStorage && (!memoryStorage || typeof memoryStorage.getItem !== 'function' || typeof memoryStorage.setItem !== 'function')) {
  throw new Error('This editor harness requires an explicit in-memory storage adapter');
}
const controller = DocumentController.restore(() => requiresMemoryStorage ? memoryStorage : localStorage);
let selected = null, drag = null, documentEpoch = 0, previewFrameId = null;
const canvas = document.querySelector('#canvas'), empty = document.querySelector('#empty'), list = document.querySelector('#list');
const status = document.querySelector('#status');
const saveState = document.querySelector('#saveState');
const announce = text => {
  saveState.textContent = controller.state === 'available' ? '● Saved locally' : controller.state === 'damaged' ? '● Damaged autosave · read-only' : '● Memory-only';
  status.textContent = text || (controller.state === 'damaged' ? 'Damaged autosave remains read-only; Import and Reset affect memory only.' : controller.state === 'unavailable' ? 'Storage unavailable; changes are in memory only. Export JSON to keep the current design.' : '');
};
if (controller.state === 'unavailable') announce('Browser storage is inaccessible. Working memory-only; changes will not survive reload. Export JSON to keep the current design.');
else if (controller.state === 'damaged') announce('Saved project is unreadable and preserved. Raw recovery is informational; Import and Reset remain memory-only.');
else announce('');
function reportStorage() { announce(controller.state === 'available' ? '' : controller.state === 'damaged' ? 'Damaged autosave is permanently read-only. Import and Reset affect memory only.' : 'Storage is unavailable; changes are in memory only. Export JSON to keep the current design.'); }
function clearActiveGesture() { controller.clearPreview(); drag = clearGesture(); }
function commit(next) {
  clearActiveGesture(); previewFrameId=null; documentEpoch++;
  try {
    if (controller.apply(next, candidate => render(candidate, false))) reportStorage();
    else render();
  } catch { announce('The design could not be rendered; the previous design and autosave were preserved.'); }
}
function add(type) {
  clearActiveGesture();
  const doc = controller.current;
  const n = doc.objects.filter(o => o.type === type).length + 1;
  const presets = { frame: { name: `Frame ${n}`, x: 100, y: 90, width: 600, height: 400 }, rect: { name: `Rectangle ${n}`, x: 140, y: 130, width: 150, height: 100 }, ellipse: { name: `Ellipse ${n}`, x: 160, y: 150, width: 100, height: 100 }, text: { name: `Text ${n}`, text: 'Your text', x: 160, y: 160, width: 200, height: 35 } };
  try {
    const parent = document.querySelector('#nest').checked ? doc.objects.find(o => o.id === selected && o.type === 'frame') : null;
    const definition = { type, ...presets[type], ...(parent ? { parentId:parent.id, x:20, y:20, local:true } : {}) };
    const next = addObject(doc, definition); selected = next.objects.at(-1).id; commit(next);
  } catch { announce('Could not create that object. Existing work was preserved.'); }
}
function editText(id) { const object = controller.current.objects.find(o => o.id === id); if (!object || object.type !== 'text') return; const value = prompt('Edit text', object.text); if (value !== null) { try { commit(updateObject(controller.current, id, { text: value })); } catch { announce('Text edit is invalid; the previous text was preserved.'); } } }
function render(documentOverride=controller.view, applyNow=true, selectedOverride=selected) {
  const doc = documentOverride;
  let canvasItems = renderOrder(layoutObjects(doc));
  if(previewFrameId) {
    const byId=new Map(canvasItems.map(o=>[o.id,o]));
    canvasItems=canvasItems.filter(object=>{
      let cursor=object,seen=new Set();
      while(cursor&&!seen.has(cursor.id)) {
        if(cursor.id===previewFrameId) return true;
        seen.add(cursor.id);cursor=cursor.parentId?byId.get(cursor.parentId):null;
      }
      return false;
    });
  }
  const canvasFragment=document.createDocumentFragment(),listFragment=document.createDocumentFragment();
  for (const o of canvasItems) {
    let node;
    if (o.type === 'frame' || o.type === 'rect') { node = document.createElementNS('http://www.w3.org/2000/svg', 'rect'); Object.entries({ x:o.x,y:o.y,width:o.width,height:o.height,rx:o.type==='rect'?8:0,fill:o.type==='frame'?'#fff':o.fill,stroke:o.type==='frame'?'#d8d9e2':'none' }).forEach(([k,v])=>node.setAttribute(k,v)); }
    else if (o.type === 'ellipse') { node = document.createElementNS('http://www.w3.org/2000/svg','ellipse'); Object.entries({ cx:o.x+o.width/2,cy:o.y+o.height/2,rx:o.width/2,ry:o.height/2,fill:o.fill }).forEach(([k,v])=>node.setAttribute(k,v)); }
    else { node = document.createElementNS('http://www.w3.org/2000/svg','text'); node.setAttribute('x',o.x);node.setAttribute('y',o.y+24);node.setAttribute('font-size','22');node.setAttribute('font-family','Arial');node.setAttribute('fill',o.fill);node.textContent=o.text||''; }
    const actionId=o.instanceId||o.id;
    node.dataset.id=actionId;node.classList.add('item');if(actionId===selectedOverride)node.classList.add('selected');
    node.addEventListener('click',()=>{if(previewFrameId&&o.prototypeTargetId){previewFrameId=o.prototypeTargetId;render();}});
    node.addEventListener('pointerdown', e=>{e.stopPropagation();if(previewFrameId)return;clearActiveGesture();selected=actionId;const component=o.instanceId&&doc.components?.find(c=>c.id===o.componentId);if((o.instanceId&&o.id!==`${o.instanceId}:${component?.rootId}`)||isLayoutManaged(controller.current,actionId)){announce('This item is positioned by its parent layout. Reorder siblings or change the parent layout instead.');render();return;}documentEpoch++;drag={...beginDrag(controller.current,actionId,e.clientX,e.clientY),...startGesture(e.pointerId)};canvas.setPointerCapture(e.pointerId);render();});
    canvasFragment.append(node);
  }
  [...doc.objects].reverse().forEach((o,reverseIndex)=>{
    const actual=doc.objects.length-1-reverseIndex,row=document.createElement('div');row.className='layer'+(o.id===selectedOverride?' active':'');
    const symbol=document.createElement('span');symbol.className='symbol';symbol.textContent=(o.parentId?'↳ ':'')+{frame:'▱',rect:'▰',ellipse:'◯',text:'T'}[o.type];
    const input=document.createElement('input');input.value=o.name;input.setAttribute('aria-label',`Layer name ${o.name}`);input.addEventListener('change',()=>{try{commit(renameObject(controller.current,o.id,input.value));}catch{announce('Layer name must contain 1–120 characters. The edit was not saved.');}});
    const up=document.createElement('button');up.textContent='↑';up.setAttribute('aria-label',`Move ${o.name} up`);up.onclick=()=>commit(reorderLayer(controller.current,o.id,Math.min(doc.objects.length-1,actual+1)));
    const down=document.createElement('button');down.textContent='↓';down.setAttribute('aria-label',`Move ${o.name} down`);down.onclick=()=>commit(reorderLayer(controller.current,o.id,Math.max(0,actual-1)));
    row.onclick=e=>{if(e.target.closest('input,button'))return;selected=o.id;render();};
    if(o.type==='text'){const edit=document.createElement('button');edit.textContent='Edit';edit.setAttribute('aria-label',`Edit text in ${o.name}`);edit.onclick=()=>editText(o.id);row.append(symbol,input,edit,up,down);}else row.append(symbol,input,up,down);
    listFragment.append(row);
  });
  const frame=doc.objects.find(o=>o.id===selectedOverride&&o.type==='frame');
   const apply=()=>{canvas.replaceChildren(canvasFragment);canvas.setAttribute('viewBox','0 0 900 600');empty.classList.toggle('hidden',doc.objects.length>0);list.replaceChildren(listFragment);document.querySelector('#count').textContent=doc.objects.length;const controls=document.querySelector('#layoutControls');controls.hidden=!frame;if(frame){document.querySelector('#flow').value=frame.layout||'none';document.querySelector('#align').value=frame.align||'start';document.querySelector('#gap').value=frame.gap||0;document.querySelector('#padding').value=frame.padding||0;}document.querySelector('#prototypePreview').textContent=previewFrameId?'Exit preview':'Preview selected frame';};
  if(applyNow){apply();return;}
  return apply;
}
controller.setStageRenderer(candidate=>render(candidate,false));
for(const id of ['flow','align','gap','padding'])document.querySelector(`#${id}`).addEventListener('change',()=>{
  const frame=controller.current.objects.find(o=>o.id===selected&&o.type==='frame');if(!frame)return;
  try{commit(setFrameLayout(controller.current,frame.id,{layout:document.querySelector('#flow').value,align:document.querySelector('#align').value,gap:Number(document.querySelector('#gap').value),padding:Number(document.querySelector('#padding').value)}));}
  catch{announce('Layout values are invalid for this frame; the previous layout remains.');render();}
});
document.querySelector('#componentCreate').onclick=()=>{
  const name=prompt('Component name','Reusable component'), source=controller.current.objects.find(o=>o.id===selected);
  if(!name||!source)return;
  try{const next=createComponent(controller.current,name,source.id);commit(next);announce(`Component “${name}” created.`);}catch{announce('Could not create component from this selection.');}
};
document.querySelector('#componentInsert').onclick=()=>{
  const component=controller.current.components?.at(-1);if(!component){announce('Create a component first.');return;}
  try{const next=addInstance(controller.current,component.id,{x:120,y:100});selected=next.objects.at(-1).id;commit(next);}catch{announce('Could not add component instance.');}
};
document.querySelector('#componentVariant').onclick=()=>{
  const instance=controller.current.objects.find(o=>o.id===selected&&o.type==='instance');
  const component=instance&&controller.current.components.find(c=>c.id===instance.componentId);
  if(!component){announce('Select a component instance first.');return;}
  const name=prompt('Variant name','Compact');if(!name)return;
  const width=Number(prompt('Variant width',String(instance.width)));if(!Number.isFinite(width)||width<=0)return;
  const source=component.sourceObjects.find(o=>o.id===component.rootId);
  try{let next=setComponentVariant(controller.current,component.id,name,{[source.id]:{width}});next=updateObject(next,instance.id,{variantId:name});commit(next);}catch{announce('Could not create or select the variant.');}
};
document.querySelector('#sharedVariable').onclick=()=>{
  const name=prompt('Shared variable name','brand'),value=prompt('Color hex or spacing number','#445566');if(!name||!value)return;
  try{commit(setVariable(controller.current,name,value));announce(`Shared variable “${name}” saved. Use $${name} as a color.`);}catch{announce('Variable is invalid or circular.');}
};
document.querySelector('#applyColorVariable').onclick=()=>{
  const object=controller.current.objects.find(o=>o.id===selected),name=prompt('Color variable name','brand');
  if(!object||!name)return;
  try{commit(updateObject(controller.current,object.id,{fill:`$${name}`}));}catch{announce('Could not apply that color variable.');}
};
document.querySelector('#applySpacingVariable').onclick=()=>{
  const frame=controller.current.objects.find(o=>o.id===selected&&o.type==='frame'),name=prompt('Spacing variable name','space');
  if(!frame||!name)return;
  try{commit(updateObject(controller.current,frame.id,{gap:`$${name}`}));}catch{announce('Could not apply that spacing variable.');}
};
document.querySelector('#prototypeLink').onclick=()=>{
  const source=controller.current.objects.find(o=>o.id===selected);
  const frames=controller.current.objects.filter(o=>o.type==='frame');
  if(!source||!frames.length){announce('Select a click target and create a destination frame first.');return;}
  const targetName=prompt(`Link to frame: ${frames.map(f=>f.name).join(', ')}`,frames.find(f=>f.id!==source.id)?.name||'');
  const target=frames.find(f=>f.name===targetName);
  if(!target){announce('Destination frame not found.');return;}
  try{commit(setPrototypeLink(controller.current,source.id,target.id));announce(`Click target links to “${target.name}”.`);}catch{announce('Could not link that target to the frame.');}
};
document.querySelector('#prototypePreview').onclick=()=>{
  if(previewFrameId){previewFrameId=null;render();return;}
  const frame=controller.current.objects.find(o=>o.id===selected&&o.type==='frame');
  if(!frame){announce('Select a frame to preview.');return;}
  previewFrameId=frame.id;render();
};
canvas.addEventListener('pointermove',e=>{if(!gestureMatches(drag,e.pointerId))return;const box=canvas.getBoundingClientRect();drag=updateDrag(drag,e.clientX,e.clientY,900/box.width,600/box.height);controller.setPreview({...drag.document,objects:drag.document.objects.map(o=>o.id===drag.id?{...o,x:o.x+drag.dx,y:o.y+drag.dy}:o)});render();});
function endDrag(pointerId,cancel=false){if(!gestureMatches(drag,pointerId))return;const d=drag;clearActiveGesture();try{const next=finishDrag(d,cancel);if(controller.apply(next,candidate=>render(candidate,false))){documentEpoch++;reportStorage();}else render();}catch{announce('That move exceeds supported document bounds. The object was restored.');render();}}
canvas.addEventListener('pointerup',e=>endDrag(e.pointerId));canvas.addEventListener('pointercancel',e=>endDrag(e.pointerId,true));canvas.addEventListener('lostpointercapture',e=>endDrag(e.pointerId,true));
canvas.addEventListener('dblclick',e=>{const id=e.target.dataset.id;editText(id);});
document.querySelectorAll('[data-add]').forEach(b=>b.addEventListener('click',()=>add(b.dataset.add)));
document.querySelector('#undo').onclick=()=>{clearActiveGesture();try{if(controller.undo(candidate=>render(candidate,false))){documentEpoch++;reportStorage();}else render();}catch{announce('Undo render failed; design and autosave were preserved.');}};document.querySelector('#redo').onclick=()=>{clearActiveGesture();try{if(controller.redo(candidate=>render(candidate,false))){documentEpoch++;reportStorage();}else render();}catch{announce('Redo render failed; design and autosave were preserved.');}};
document.addEventListener('keydown',e=>{
  const target=e.target, editing=target.isContentEditable||['INPUT','TEXTAREA','SELECT'].includes(target.tagName);
  if((e.metaKey||e.ctrlKey)&&e.key.toLowerCase()==='z'&&!editing){clearActiveGesture();try{const stage=candidate=>render(candidate,false);const changed=e.shiftKey?controller.redo(stage):controller.undo(stage);if(changed){e.preventDefault();documentEpoch++;reportStorage();}else render();}catch{announce('History render failed; design and autosave were preserved.');}return;}
  if(selected&&!editing&&!e.metaKey&&!e.ctrlKey&&['ArrowUp','ArrowDown','ArrowLeft','ArrowRight'].includes(e.key)){
    e.preventDefault();const o=controller.current.objects.find(v=>v.id===selected);if(!o)return;
    try{if(e.shiftKey)commit(updateObject(controller.current,selected,{width:Math.max(8,o.width+(e.key==='ArrowRight'?10:e.key==='ArrowLeft'?-10:0)),height:Math.max(8,o.height+(e.key==='ArrowDown'?10:e.key==='ArrowUp'?-10:0))}));
    else commit(moveObject(controller.current,selected,e.key==='ArrowRight'?1:e.key==='ArrowLeft'?-1:0,e.key==='ArrowDown'?1:e.key==='ArrowUp'?-1:0));}catch{announce('That geometry exceeds supported document bounds. The object was not changed.');}
  }
});
const download=(name,type,data)=>{const a=document.createElement('a');a.href=URL.createObjectURL(new Blob([data],{type}));a.download=name;a.click();setTimeout(()=>URL.revokeObjectURL(a.href),1000);};
document.querySelector('#png').onclick=()=>{
  const frame=layoutObjects(controller.current).find(o=>o.id===selected&&o.type==='frame');
  if(!frame){announce('Select a frame to export PNG.');return;}
  let sourceUrl;
  try{
    const svgBlob=new Blob([exportFrameSvg(controller.current,frame.id)],{type:'image/svg+xml'});
    sourceUrl=URL.createObjectURL(svgBlob);
    const image=new Image();
    image.onload=()=>{
      try{
        const canvas=document.createElement('canvas');
        canvas.width=Math.ceil(frame.width);canvas.height=Math.ceil(frame.height);
        const context=canvas.getContext('2d');
        context.drawImage(image,0,0,canvas.width,canvas.height);
        canvas.toBlob(png=>{if(png)download(`${frame.name}.png`,'image/png',png);else announce('PNG encoding failed.');},'image/png');
      }catch{announce('PNG export failed; the design was not changed.');}
      URL.revokeObjectURL(sourceUrl);
    };
    image.onerror=()=>{URL.revokeObjectURL(sourceUrl);announce('Could not render the selected frame for PNG export.');};
    image.src=sourceUrl;
  }catch{if(sourceUrl)URL.revokeObjectURL(sourceUrl);announce('PNG export failed; the design was not changed.');}
};
document.querySelector('#json').onclick=()=>download('open-studio-project.json','application/json',controller.exportJson());
const rawButton=document.querySelector('#rawRecovery');rawButton.hidden=controller.rawRecovery()===null;
rawButton.onclick=()=>{const bytes=controller.rawRecovery();if(bytes===null)return;download('open-studio-storage-raw.txt','application/octet-stream',bytes);announce('Raw recovery downloaded. Damaged storage remains read-only; import and Reset affect memory only.');};
document.querySelector('#svg').onclick=()=>download('open-studio-design.svg','image/svg+xml',controller.exportSvg());
document.querySelector('#import').onclick=()=>document.querySelector('#file').click();
document.querySelector('#file').onchange=async e=>{const file=e.target.files[0];clearActiveGesture();if(!file)return;const ticket=++documentEpoch;try{const next=deserialize(await file.text());if(ticket!==documentEpoch){announce('Import cancelled because the document changed while the file was being read.');render();return;}const result=controller.recover(next,()=>!controller.dirty||confirm('Replace unsaved in-memory changes with this project?'),candidate=>render(candidate,false,null));if(!result.accepted){announce(result.reason==='render-failed'?'Import could not be rendered; design and autosave were preserved.':'Import cancelled. Your current design and storage are unchanged.');render();return;}documentEpoch++;selected=null;rawButton.hidden=controller.rawRecovery()===null;reportStorage();}catch{announce('That project file is invalid or unreadable. Your current design was not changed.');render();}finally{e.target.value='';}};
document.querySelector('#reset').onclick=()=>{if(confirm('Reset this project? Export a backup first if you want to keep it.')){clearActiveGesture();const saved=controller.recover({version:1,objects:[]});documentEpoch++;selected=null;announce(saved?'':'Reset in memory, but local storage failed. Export a backup to keep it.');render();}};
render();
if (requiresMemoryStorage) document.documentElement.dataset.openStudioStarted = 'true';
