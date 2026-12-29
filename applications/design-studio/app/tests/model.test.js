import test from 'node:test';
import assert from 'node:assert/strict';
import { createDocument, addObject, moveObject, resizeObject, renameObject, reorderLayer, updateObject, undo, redo, serialize, deserialize, exportSvg, exportFrameSvg, saveDocument, loadDocument, createComponent, addInstance, updateComponentObject, setComponentVariant, setVariable, setPrototypeLink, resolveDesign } from '../src/model.js';
import { beginDrag, updateDrag, finishDrag } from '../src/drag.js';
import { startGesture, gestureMatches, clearGesture } from '../src/gesture.js';
import { DocumentController } from '../src/controller.js';
import { setFrameLayout, layoutObjects, renderOrder } from '../src/model.js';
import { isLayoutManaged } from '../src/model.js';

test('components propagate source edits, preserve instance overrides, switch variants, and render identically', () => {
  let doc=createDocument();
  doc=addObject(doc,{type:'rect',name:'Source',x:10,y:20,width:30,height:40,fill:'#112233'});
  const sourceId=doc.objects[0].id;
  doc=createComponent(doc,'Card',sourceId);
  const componentId=doc.components[0].id;
  doc=addInstance(doc,componentId,{x:100,y:80},{fill:'#aabbcc'});
  const instance=doc.objects.at(-1);
  doc=updateComponentObject(doc,componentId,sourceId,{width:50,fill:'#445566'});
  let resolved=resolveDesign(doc).find(o=>o.instanceId===instance.id);
  assert.equal(resolved.width,50);
  assert.equal(resolved.fill,'#aabbcc');
  doc=setComponentVariant(doc,componentId,'Compact',{[sourceId]:{width:20}});
  doc=updateObject(doc,instance.id,{variantId:'Compact'});
  resolved=resolveDesign(doc).find(o=>o.instanceId===instance.id);
  assert.equal(resolved.width,20);
  const svg=exportSvg(doc);
  assert.ok(svg.includes('width="20"'));
  assert.equal((layoutObjects(doc).filter(o=>o.instanceId===instance.id).length),1);
  const reopened=deserialize(serialize(doc));
  assert.deepEqual(resolveDesign(reopened),resolveDesign(doc));
});

test('design system rejects circular links and resolves shared color and spacing variables', () => {
  let doc=createDocument();
  doc=setVariable(doc,'brand','#123456');
  doc=setVariable(doc,'space','16');
  doc=addObject(doc,{type:'frame',name:'Token spacing',x:0,y:0,width:100,height:100,gap:'$space'});
  assert.equal(layoutObjects(doc).find(o=>o.name==='Token spacing').gap,16);
  doc=addObject(doc,{type:'rect',name:'Token user',x:0,y:0,width:20,height:20,fill:'$brand'});
  assert.equal(resolveDesign(doc).find(o=>o.name==='Token user').fill,'#123456');
  doc=setVariable(doc,'brand','$space');
  assert.equal(resolveDesign(doc).find(o=>o.name==='Token user').fill,'16');
  assert.throws(()=>setVariable(setVariable(doc,'space','$brand'),'brand','$space'));
  doc=addObject(doc,{type:'frame',name:'Holder',x:0,y:0,width:100,height:100});
  const frame=doc.objects.at(-1).id;
  doc=createComponent(doc,'Holder component',frame);
  const component=doc.components[0];
  assert.throws(()=>createComponent(doc,'Circular',component.sourceObjects[0].id));
});

test('version-1 legacy projects retain their shape and serialize unchanged', () => {
  const legacy={version:1,objects:[{id:'legacy',type:'rect',name:'Legacy',x:0,y:0,width:20,height:20,fill:'#112233',text:''}]};
  const loaded=deserialize(legacy);
  assert.equal(loaded.components.length,0);
  assert.equal(loaded.variables.length,0);
  assert.equal(serialize(loaded).includes('"components"'),false);
});

test('design-system operations tolerate legacy documents without history arrays', () => {
  const legacy={version:1,objects:[{id:'plain',type:'rect',name:'Plain',x:1,y:2,width:20,height:20,fill:'#112233',text:''}]};
  const componentDoc=createComponent(legacy,'Plain component','plain');
  assert.equal(componentDoc.components.length,1);
  const variantDoc=setComponentVariant(componentDoc,componentDoc.components[0].id,'Wide',{plain:{width:40}});
  assert.equal(variantDoc.components[0].variants[0].name,'Wide');
});

test('frame component instances validate frame overrides and round-trip before persistence', () => {
  let doc=createDocument();
  doc=addObject(doc,{type:'frame',name:'Auto component',x:10,y:20,width:180,height:120,layout:'horizontal',gap:8,padding:10});
  const root=doc.objects[0].id;
  doc=addObject(doc,{type:'rect',name:'Child',x:0,y:0,width:40,height:30,parentId:root});
  doc=createComponent(doc,'Auto component',root);
  const component=doc.components[0];
  const instance=addInstance(doc,component.id,{x:300,y:100});
  assert.doesNotThrow(()=>deserialize(serialize(instance)));
  assert.ok(exportSvg(instance).includes('width="180"'));
  const invalidOverride={...instance,objects:instance.objects.map(o=>o.type==='instance'?{...o,overrides:{padding:99999}}:o)};
  assert.throws(()=>deserialize(serialize(invalidOverride)));
  const storage={writes:0,value:serialize(doc),getItem(){return this.value;},setItem(_key,value){this.writes++;this.value=value;}};
  const before=storage.value;
  assert.throws(()=>addInstance(doc,component.id,{x:0,y:0},{padding:99999}));
  assert.equal(storage.value,before);
  assert.equal(storage.writes,0);
});

test('controller rejects invalid frame variant before changing current document or autosave', () => {
  let doc=createDocument();
  doc=addObject(doc,{type:'frame',name:'Frame component',x:0,y:0,width:180,height:120,layout:'vertical'});
  doc=createComponent(doc,'Frame component',doc.objects[0].id);
  const componentId=doc.components[0].id;
  doc=addInstance(doc,componentId,{x:20,y:30});
  const store={value:serialize(doc),writes:0,getItem(){return this.value;},setItem(_key,value){this.value=value;this.writes++;}};
  const controller=new DocumentController(doc,store);
  const before=store.value;
  const invalid={...doc,components:doc.components.map(c=>c.id===componentId?{...c,variants:[{name:'Too large',overrides:{[c.rootId]:{width:200000}}}]}:c)};
  assert.throws(()=>controller.apply(invalid));
  assert.equal(controller.current,doc);
  assert.equal(store.value,before);
  assert.equal(store.writes,0);
});

test('array instance overrides reject before render, save, or changing the open document', () => {
  let doc=createDocument();
  doc=addObject(doc,{type:'frame',name:'Override guard',x:0,y:0,width:120,height:90});
  doc=createComponent(doc,'Override guard',doc.objects[0].id);
  doc=addInstance(doc,doc.components[0].id,{x:20,y:20});
  const invalid={...doc,objects:doc.objects.map(o=>o.type==='instance'?{...o,overrides:[]}:o)};
  const storage={value:serialize(doc),writes:0,getItem(){return this.value;},setItem(_key,value){this.value=value;this.writes++;}};
  const controller=new DocumentController(doc,storage),before=storage.value;
  assert.throws(()=>serialize(invalid));
  assert.throws(()=>controller.apply(invalid));
  assert.throws(()=>saveDocument(storage,invalid));
  assert.equal(controller.current,doc);
  assert.equal(storage.value,before);
  assert.equal(storage.writes,0);
});

test('unused invalid variable names reject before render/save without changing document or autosave', () => {
  let doc=createDocument();
  doc=addObject(doc,{type:'rect',name:'Still open',x:1,y:2,width:20,height:20});
  doc=setVariable(doc,'brand','#123456');
  const invalid={...doc,variables:[{name:'bad name',value:'#123456'}]};
  const storage={value:serialize(doc),writes:0,getItem(){return this.value;},setItem(_key,value){this.value=value;this.writes++;}};
  const controller=new DocumentController(doc,storage),before=storage.value;
  assert.throws(()=>serialize(invalid),/variable name/i);
  assert.throws(()=>resolveDesign(invalid),/variable name/i);
  assert.throws(()=>controller.apply(invalid),/variable name/i);
  assert.throws(()=>saveDocument(storage,invalid),/variable name/i);
  assert.equal(controller.current,doc);
  assert.equal(storage.value,before);
  assert.equal(storage.writes,0);
  const reopened=deserialize(serialize(doc));
  assert.deepEqual(reopened.objects,doc.objects);
  assert.deepEqual(reopened.components,doc.components);
  assert.deepEqual(reopened.variables,doc.variables);
});

test('prototype click targets persist as validated frame links and frame export clips to its artboard', () => {
  let doc=createDocument();
  doc=addObject(doc,{type:'frame',name:'Start',x:100,y:70,width:240,height:160});
  const start=doc.objects[0].id;
  doc=addObject(doc,{type:'rect',name:'Go to end',x:120,y:90,width:60,height:30,fill:'#123456',parentId:start});
  const hotspot=doc.objects.at(-1).id;
  doc=addObject(doc,{type:'rect',name:'Overflow art',x:330,y:90,width:80,height:40,fill:'#abcdef',parentId:start});
  doc=addObject(doc,{type:'frame',name:'End',x:500,y:80,width:320,height:180});
  const end=doc.objects.at(-1).id;
  doc=setPrototypeLink(doc,hotspot,end);
  const reopened=deserialize(serialize(doc));
  assert.equal(reopened.objects.find(o=>o.id===hotspot).prototypeTargetId,end);
  assert.throws(()=>setPrototypeLink(doc,hotspot,'missing-frame'));
  const pngSource=exportFrameSvg(reopened,start);
  assert.match(pngSource,/width="240" height="160" viewBox="100 70 240 160"/);
  assert.match(pngSource,/fill="#123456"/);
  assert.match(pngSource,/fill="#abcdef"/);
  assert.match(pngSource,/clipPath/);
  assert.doesNotMatch(pngSource,/x="500" y="80" width="320"/);
});

test('PNG frame SVG uses resolved Stretch dimensions and clips overflowing descendants', () => {
  let doc=createDocument();
  doc=addObject(doc,{type:'frame',name:'Outer',x:20,y:30,width:200,height:140});
  const outer=doc.objects[0].id;
  doc=addObject(doc,{type:'frame',name:'Export target',x:0,y:0,width:80,height:80,parentId:outer});
  const target=doc.objects.at(-1).id;
  doc=addObject(doc,{type:'rect',name:'Visible color',x:0,y:0,width:30,height:30,fill:'#123456',parentId:target});
  doc=addObject(doc,{type:'rect',name:'Overflow color',x:75,y:10,width:40,height:30,fill:'#ff0000',parentId:target});
  doc=setFrameLayout(doc,outer,{layout:'vertical',align:'stretch',gap:0,padding:5});
  const resolved=layoutObjects(doc).find(object=>object.id===target);
  assert.equal(resolved.width,190);
  const svg=exportFrameSvg(doc,target);
  assert.match(svg,/width="190" height="80" viewBox="25 35 190 80"/);
  assert.match(svg,/fill="#ff0000"/);
  assert.match(svg,/clip-path="url\(#frame-clip\)"/);
});

test('frame instance color token must exist before instance commit', () => {
  let doc=createDocument();
  doc=addObject(doc,{type:'frame',name:'Token frame',x:0,y:0,width:100,height:80});
  doc=createComponent(doc,'Token frame',doc.objects[0].id);
  const id=doc.components[0].id;
  assert.throws(()=>addInstance(doc,id,{x:10,y:10},{fill:'$brand'}),/Unknown variable: brand/);
  doc=setVariable(doc,'brand','#123456');
  assert.doesNotThrow(()=>addInstance(doc,id,{x:10,y:10},{fill:'$brand'}));
});

test('variant and instance frame overrides are validated as one effective geometry', () => {
  let doc=createDocument();
  doc=addObject(doc,{type:'frame',name:'Source frame',x:0,y:0,width:100,height:100,layout:'none'});
  const root=doc.objects[0].id;
  doc=createComponent(doc,'Source frame',root);
  const componentId=doc.components[0].id;
  doc=addInstance(doc,componentId,{x:120,y:20},{padding:20});
  const instanceId=doc.objects.at(-1).id;
  doc=setComponentVariant(doc,componentId,'Narrow',{[root]:{width:30}});
  assert.throws(()=>updateObject(doc,instanceId,{variantId:'Narrow'}),/frame|spacing|padding/i);
});

test('free-layout frame component instances render without original-object lookup', () => {
  let doc=createDocument();
  doc=addObject(doc,{type:'frame',name:'Free source',x:10,y:10,width:100,height:80,layout:'none'});
  const root=doc.objects[0].id;
  doc=addObject(doc,{type:'rect',name:'Local child',x:20,y:25,width:20,height:20,parentId:root,local:true});
  doc=addObject(doc,{type:'rect',name:'Legacy child',x:40,y:40,width:20,height:20,parentId:root});
  doc=createComponent(doc,'Free component',root);
  doc=addInstance(doc,doc.components[0].id,{x:200,y:150});
  const laid=layoutObjects(doc), instance=doc.objects.at(-1);
  assert.equal(laid.find(o=>o.name==='Local child'&&o.instanceId===instance.id).x,220);
  assert.equal(laid.find(o=>o.name==='Local child'&&o.instanceId===instance.id).y,175);
  assert.equal(laid.find(o=>o.name==='Legacy child'&&o.instanceId===instance.id).x,230);
  const svg=exportSvg(doc);
  assert.match(svg,/x="220" y="175"/);
  assert.match(svg,/x="230" y="180"/);
});

test('edits, history and reorder are immutable document operations', () => {
  let doc = createDocument();
  doc = addObject(doc, { type: 'frame', name: 'Page', x: 0, y: 0, width: 640, height: 420 });
  doc = addObject(doc, { type: 'rect', name: 'Card', x: 30, y: 40, width: 150, height: 90 });
  doc = moveObject(doc, doc.objects[1].id, 12, 8);
  doc = resizeObject(doc, doc.objects[1].id, 170, 100);
  doc = renameObject(doc, doc.objects[1].id, 'Feature card');
  doc = reorderLayer(doc, doc.objects[1].id, 0);
  assert.equal(doc.objects[0].name, 'Feature card');
  assert.equal(undo(doc).objects[0].type, 'frame');
  assert.deepEqual(redo(undo(doc)).objects, doc.objects);
});

test('persistence and validated JSON round trips; invalid input rejected', () => {
  const store = { value: null, setItem(_k, v) { this.value = v; }, getItem() { return this.value; } };
  const doc = addObject(createDocument(), { type: 'text', name: 'Hello', text: 'Welcome', x: 4, y: 8, width: 100, height: 30 });
  saveDocument(store, doc);
  assert.deepEqual(loadDocument(store).objects, doc.objects);
  assert.deepEqual(deserialize(serialize(doc)).objects, doc.objects);
  for (const value of ['nope', '{"version":77,"objects":[]}', '{"version":1,"objects":[{"type":"script"}]}']) assert.throws(() => deserialize(value));
});

test('standalone SVG renders design elements, not editor selection', () => {
  let doc = addObject(createDocument(), { type: 'frame', name: 'Frame', x: 0, y: 0, width: 320, height: 200 });
  doc = addObject(doc, { type: 'ellipse', name: 'Dot', x: 20, y: 20, width: 40, height: 40 });
  const svg = exportSvg(doc);
  assert.match(svg, /<ellipse/);
  assert.doesNotMatch(svg, /selection|handles/);
  assert.match(svg, /viewBox="0 0 900 600"/);
});

test('strict validation rejects unsafe, unbounded, duplicate and malformed records', () => {
  const base = { id: 'a', type: 'text', name: 'Safe', x: 0, y: 0, width: 50, height: 20, fill: '#112233', text: 'hello' };
  for (const patch of [{ x: Infinity }, { x: 1e9 }, { width: 1e7 }, { fill: 'red;url(javascript:x)' }, { name: ' ' }, { text: 'x'.repeat(20001) }]) {
    assert.throws(() => deserialize({ version: 1, objects: [{ ...base, ...patch }] }));
  }
  assert.throws(() => deserialize({ version: 1, objects: [base, base] }));
  assert.match(exportSvg({ version: 1, objects: [{ ...base, text: '<script>' }] }), /&lt;script&gt;/);
});

test('failed import validation does not touch the stored or current project', () => {
  const original = addObject(createDocument(), { type: 'rect', name: 'Kept', x: 1, y: 2, width: 30, height: 40 });
  const store = { value: serialize(original), getItem() { return this.value; }, setItem(_k, v) { this.value = v; } };
  const before = store.value;
  assert.throws(() => deserialize('{"version":1,"objects":[{"type":"rect"}]}'));
  assert.equal(store.value, before);
  assert.equal(loadDocument(store).objects[0].name, 'Kept');
});

test('drag click, cancellation and movement produce exactly zero or one history entries', () => {
  const initial = addObject(createDocument(), { type: 'rect', name: 'Drag', x: 10, y: 10, width: 30, height: 30 });
  const id = initial.objects[0].id;
  const click = finishDrag(beginDrag(initial, id, 1, 1));
  assert.equal(click, initial);
  const cancelled = finishDrag(updateDrag(beginDrag(initial, id, 1, 1), 30, 40, 1, 1), true);
  assert.equal(cancelled, initial);
  const moved = finishDrag(updateDrag(beginDrag(initial, id, 1, 1), 11, 21, 1, 1));
  assert.equal(moved.past.length, initial.past.length + 1);
  assert.equal(undo(moved).objects[0].x, 10);
});

test('invalid rename and geometry cannot commit or persist; bad storage is reported', () => {
  const doc = addObject(createDocument(), { type: 'rect', name: 'Valid', x: 10, y: 10, width: 20, height: 20 });
  assert.throws(() => renameObject(doc, doc.objects[0].id, '   '));
  assert.throws(() => moveObject(doc, doc.objects[0].id, Infinity, 0));
  const store = { value: serialize(doc), writes: 0, getItem() { return this.value; }, setItem(_k,v) { this.writes++; this.value=v; } };
  assert.throws(() => saveDocument(store, renameObject(doc, doc.objects[0].id, '  ')));
  assert.throws(() => saveDocument(store, moveObject(doc, doc.objects[0].id, Infinity, 0)));
  assert.equal(store.writes, 0);
  store.value = '{"version":1,"objects":[{}]}';
  assert.throws(() => loadDocument(store));
  assert.equal(store.writes, 0);
});

test('SVG strips XML-illegal code points and escapes text', () => {
  const obj = { id:'x', type:'text', name:'text', x:0, y:0, width:10, height:10, fill:'#112233', text:'A\u0000B\uFFFE<&' };
  const svg = exportSvg({ version:1, objects:[obj] });
  assert.doesNotMatch(svg, /[\u0000\uFFFE]/);
  assert.match(svg, /AB&lt;&amp;/);
});

test('cleared gesture ignores stale pointer events after import', () => {
  let gesture = startGesture(24);
  assert.equal(gestureMatches(gesture, 24), true);
  gesture = clearGesture();
  assert.equal(gestureMatches(gesture, 24), false);
  const imported = addObject(createDocument(), { type:'rect', name:'Imported', x:0, y:0, width:10, height:10 });
  assert.equal(finishDrag(beginDrag(imported, imported.objects[0].id, 0, 0)), imported);
});

test('shared controller keeps preview out of undo, redo, export and persistence', () => {
  const store = { writes: 0, value: null, getItem() { return this.value; }, setItem(_k,v) { this.writes++; this.value=v; } };
  const base = addObject(createDocument(), { type:'rect', name:'Base', x:10, y:10, width:30, height:30 });
  const controller = new DocumentController(base, store);
  const changed = moveObject(base, base.objects[0].id, 5, 0);
  controller.apply(changed);
  const writes = store.writes;
  controller.setPreview(moveObject(changed, changed.objects[0].id, 90, 0));
  controller.undo();
  assert.equal(controller.current.objects[0].x, 10);
  assert.equal(controller.view.objects[0].x, 10);
  controller.redo();
  assert.equal(controller.current.objects[0].x, 15);
  assert.equal(controller.exportJson().includes('"x": 15'), true);
  assert.equal(store.writes, writes + 2);
});

test('no-op history does not write damaged storage; explicit recovery and 10000 boundary', () => {
  const storage = { writes: 0, value: 'broken', getItem() { return this.value; }, setItem(_k,v) { this.writes++; this.value=v; } };
  const controller = DocumentController.restore(storage);
  assert.equal(controller.state, 'damaged');
  controller.undo(); controller.redo();
  assert.equal(storage.writes, 0);
  const objects = Array.from({ length:10000 }, (_, i) => ({ id:`id-${i}`, type:'rect', name:'layer', x:0, y:0, width:1, height:1, fill:'#112233', text:'' }));
  const full = deserialize({ version:1, objects });
  assert.equal(controller.recover(full, () => true).accepted, true);
  assert.equal(controller.state, 'damaged');
  assert.equal(storage.value, 'broken');
  assert.equal(storage.writes, 0);
  controller.rawRecovery();
  controller.apply(moveObject(controller.current, controller.current.objects[0].id, 1, 0));
  assert.equal(storage.value, 'broken');
  assert.equal(storage.writes, 0);
  assert.equal(controller.current.objects.length, 10000);
  assert.equal(controller.reset(() => true).accepted, true);
  assert.equal(controller.current.objects.length, 0);
  assert.equal(storage.value, 'broken');
  assert.equal(storage.writes, 0);
  assert.throws(() => addObject(full, { type:'rect', name:'overflow', x:0, y:0, width:1, height:1 }));
  assert.throws(() => deserialize({ version:1, objects:[...objects, { ...objects[0], id:'id-10000' }] }));
  assert.equal(storage.writes, 0);
});

test('SVG declares explicit artboard clipping for shared viewport', () => {
  const svg = exportSvg(createDocument());
  assert.match(svg, /clipPath/);
  assert.match(svg, /<rect x="0" y="0" width="900" height="600"/);
});

test('controller protects provider access, confirms recovery, and separates raw from current backup', () => {
  const denied = DocumentController.restore(() => { throw new Error('SecurityError'); });
  assert.equal(denied.state, 'unavailable');
  assert.equal(denied.write(), false);
  assert.doesNotThrow(() => denied.exportJson());
  denied.setPreview(addObject(createDocument(), { type:'rect', name:'Transient', x:0, y:0, width:1, height:1 }));
  assert.equal(denied.undo(), false);
  assert.equal(denied.view, denied.current);
  assert.equal(denied.dirty, false);

  const storage = { value:'{broken bytes', writes:0, getItem() { return this.value; }, setItem(_k,v) { this.value=v; this.writes++; } };
  const controller = DocumentController.restore(() => storage);
  const currentBefore = controller.current;
  const candidate = addObject(createDocument(), { type:'rect', name:'Replacement', x:0, y:0, width:10, height:10 });
  assert.equal(controller.recover(candidate, () => false).accepted, false);
  assert.equal(controller.current, currentBefore);
  assert.equal(storage.value, '{broken bytes');
  assert.equal(controller.exportJson().includes('Replacement'), false);
  assert.equal(controller.rawRecovery(), '{broken bytes');
  assert.equal(controller.recover(candidate, () => false).accepted, false);
  assert.equal(storage.value, '{broken bytes');
  assert.equal(controller.recover(candidate, () => true).accepted, true);
  assert.equal(controller.state, 'damaged');
  assert.equal(storage.writes, 0);
  assert.equal(storage.value, '{broken bytes');
  assert.equal(controller.exportJson().includes('Replacement'), true);
});

test('three storage states and actions write at most once', () => {
  const store = { value:null, writes:0, getItem(){return this.value;}, setItem(_k,v){this.value=v;this.writes++;} };
  const controller = DocumentController.restore(()=>store);
  assert.equal(controller.state,'available');
  const next = addObject(controller.current,{type:'rect',name:'Once',x:0,y:0,width:4,height:4});
  assert.equal(controller.apply(next),true);
  assert.equal(store.writes,1);
  store.setItem = () => { throw new Error('QuotaExceededError'); };
  const next2 = addObject(controller.current,{type:'rect',name:'Memory',x:0,y:0,width:4,height:4});
  controller.apply(next2);
  assert.equal(controller.state,'unavailable');
  assert.equal(controller.exportJson().includes('Memory'),true);
  const damaged = DocumentController.restore({getItem(){return '{bad';},setItem(){}});
  assert.equal(damaged.state,'damaged');
});

test('nested frame auto layout reflows on resize and reorder, with undo and SVG parity', () => {
  let doc = createDocument();
  doc = addObject(doc,{type:'frame',name:'Outer',x:10,y:20,width:300,height:200});
  const outer = doc.objects[0].id;
  doc = addObject(doc,{type:'rect',name:'First',x:0,y:0,width:80,height:30,parentId:outer});
  const first = doc.objects.at(-1).id;
  doc = addObject(doc,{type:'frame',name:'Nested',x:0,y:0,width:100,height:80,parentId:outer});
  const nested = doc.objects.at(-1).id;
  doc = addObject(doc,{type:'ellipse',name:'Nested child',x:0,y:0,width:20,height:20,parentId:nested});
  doc = setFrameLayout(doc,outer,{layout:'horizontal',align:'center',gap:10,padding:20});
  let positioned = layoutObjects(doc);
  assert.equal(positioned.find(o=>o.id===first).x,30);
  assert.equal(positioned.find(o=>o.id===nested).x,120);
  assert.equal(positioned.find(o=>o.id===first).y,105);
  doc = resizeObject(doc,outer,400,300);
  positioned = layoutObjects(doc);
  assert.equal(positioned.find(o=>o.id===first).x,30);
  assert.equal(positioned.find(o=>o.id===nested).x,120);
  assert.equal(positioned.find(o=>o.id===first).y,155);
  doc = reorderLayer(doc,nested,1);
  positioned = layoutObjects(doc);
  assert.equal(positioned.find(o=>o.id===nested).x,30);
  assert.equal(positioned.find(o=>o.id===first).x,140);
  assert.equal(layoutObjects(undo(doc)).find(o=>o.id===nested).x,120);
  const svg=exportSvg(doc);
  assert.match(svg,/x="30" y="130" width="100" height="80"/);
  assert.deepEqual(deserialize(serialize(doc)).objects,doc.objects);
  doc = setFrameLayout(doc,outer,{layout:'vertical',align:'stretch',gap:6,padding:12});
  positioned=layoutObjects(doc);
  assert.equal(positioned.find(o=>o.id===first).width,376);
  assert.equal(positioned.find(o=>o.id===first).y,118);
});

test('legacy version-1 projects deserialize with no layout behavior change', () => {
  const old = {version:1,objects:[{id:'legacy',type:'frame',name:'Old frame',x:0,y:0,width:100,height:80,fill:'#ffffff',text:''}]};
  const loaded = deserialize(old);
  assert.equal(loaded.objects[0].layout,undefined);
  assert.equal(layoutObjects(loaded)[0].x,0);
});

test('layer reorder stays among siblings and renderer keeps parents before children', () => {
  let doc=createDocument();
  doc=addObject(doc,{type:'frame',name:'Parent',x:0,y:0,width:200,height:120});
  const parent=doc.objects[0].id;
  doc=addObject(doc,{type:'rect',name:'Child',x:10,y:10,width:30,height:20,parentId:parent});
  const child=doc.objects.at(-1).id;
  doc=addObject(doc,{type:'rect',name:'Root sibling',x:0,y:0,width:20,height:20});
  const before=doc;
  assert.equal(reorderLayer(doc,child,0),doc);
  doc=reorderLayer(doc,parent,2);
  const ordered=renderOrder(layoutObjects(doc));
  assert.ok(ordered.findIndex(o=>o.id===parent)<ordered.findIndex(o=>o.id===child));
  const svg=exportSvg(doc);
  assert.ok(svg.indexOf('<rect x="0" y="0" width="200" height="120"') < svg.indexOf('width="30" height="20"'));
  assert.equal(before.objects.find(o=>o.id===child).parentId,parent);
});

test('stretch keeps nested frame padding valid and nested content measurable', () => {
  let doc=createDocument();
  doc=addObject(doc,{type:'frame',name:'Outer',x:0,y:0,width:40,height:100});
  const outer=doc.objects[0].id;
  doc=addObject(doc,{type:'frame',name:'Inner',x:0,y:0,width:80,height:80,padding:30,parentId:outer});
  const inner=doc.objects.at(-1).id;
  doc=addObject(doc,{type:'rect',name:'Inside',x:0,y:0,width:10,height:10,parentId:inner});
  doc=setFrameLayout(doc,outer,{layout:'vertical',align:'stretch',gap:0,padding:5});
  const laid=layoutObjects(doc), frame=laid.find(o=>o.id===inner);
  assert.ok(frame.width>2*frame.padding);
  assert.equal(frame.width,61);
  assert.ok(laid.find(o=>o.name==='Inside').width>0);
  assert.doesNotThrow(()=>deserialize(serialize(doc)));
});

test('free nested frame descendants follow auto-layout parent and use displayed frame origin', () => {
  let doc=createDocument();
  doc=addObject(doc,{type:'frame',name:'Outer',x:100,y:50,width:300,height:180});
  const outer=doc.objects[0].id;
  doc=addObject(doc,{type:'frame',name:'Free inner',x:0,y:0,width:120,height:100,parentId:outer});
  const inner=doc.objects.at(-1).id;
  doc=addObject(doc,{type:'rect',name:'Legacy child',x:7,y:9,width:30,height:20,parentId:inner});
  const legacy=doc.objects.at(-1).id;
  doc=addObject(doc,{type:'ellipse',name:'New local child',x:5,y:6,width:10,height:10,parentId:inner,local:true});
  const local=doc.objects.at(-1).id;
  doc=setFrameLayout(doc,outer,{layout:'horizontal',align:'start',gap:0,padding:20});
  let positions=layoutObjects(doc);
  assert.equal(positions.find(o=>o.id===inner).x,120);
  assert.equal(positions.find(o=>o.id===legacy).x,127);
  assert.equal(positions.find(o=>o.id===local).x,125);
  doc=setFrameLayout(doc,outer,{layout:'horizontal',align:'start',gap:0,padding:30});
  positions=layoutObjects(doc);
  assert.equal(positions.find(o=>o.id===legacy).x,137);
  assert.equal(positions.find(o=>o.id===local).x,135);
  doc=moveObject(doc,outer,10,5);
  positions=layoutObjects(doc);
  assert.equal(positions.find(o=>o.id===inner).x,140);
  assert.equal(positions.find(o=>o.id===legacy).x,147);
  assert.equal(positions.find(o=>o.id===legacy).y,94);
  assert.equal(positions.find(o=>o.id===local).x,145);
});

test('dragging layout-managed objects is a no-op with no committed history', () => {
  let doc=createDocument();
  doc=addObject(doc,{type:'frame',name:'Flow',x:100,y:50,width:300,height:180});
  const parent=doc.objects[0].id;
  doc=addObject(doc,{type:'frame',name:'Managed free frame',x:0,y:0,width:120,height:100,parentId:parent});
  const frame=doc.objects.at(-1).id;
  doc=addObject(doc,{type:'rect',name:'Legacy child',x:7,y:9,width:30,height:20,parentId:frame});
  doc=setFrameLayout(doc,parent,{layout:'horizontal',align:'start',gap:10,padding:20});
  assert.equal(isLayoutManaged(doc,frame),true);
  assert.equal(moveObject(doc,frame,50,60),doc);
  const moved=finishDrag(updateDrag(beginDrag(doc,frame,10,10),60,70,1,1));
  assert.equal(moved,doc);
  assert.equal(moved.past.length,doc.past.length);
});

test('stretch-controlled cross-axis resize is a no-op without history', () => {
  let doc=createDocument();
  doc=addObject(doc,{type:'frame',name:'Vertical',x:0,y:0,width:200,height:200});
  const parent=doc.objects[0].id;
  doc=addObject(doc,{type:'rect',name:'Child',x:0,y:0,width:60,height:30,parentId:parent});
  const child=doc.objects.at(-1).id;
  doc=setFrameLayout(doc,parent,{layout:'vertical',align:'stretch',gap:0,padding:10});
  const before=doc, past=doc.past.length;
  assert.equal(resizeObject(doc,child,90,30),before);
  assert.equal(updateObject(doc,child,{width:90}),before);
  assert.equal(before.past.length,past);
  assert.notEqual(resizeObject(doc,child,60,45),before);
});

test('10,000 nested frames traverse iteratively with deterministic SVG order', () => {
  const objects=Array.from({length:10000},(_,i)=>({id:`deep-${i}`,type:'frame',name:`F${i}`,x:i,y:i,width:120,height:100,fill:'#ffffff',text:'',parentId:i?`deep-${i-1}`:undefined,layout:i===9999?'horizontal':'none',align:'start',gap:0,padding:0}));
  const doc=deserialize({version:1,objects});
  const laid=layoutObjects(doc), painted=renderOrder(laid), svg=exportSvg(doc);
  assert.equal(laid.length,10000);
  assert.equal(painted.length,10000);
  assert.equal(painted[0].id,'deep-0');
  assert.equal(painted.at(-1).id,'deep-9999');
  assert.equal((svg.match(/<rect /g)||[]).length,10001);
  assert.ok(svg.indexOf('x="0" y="0" width="120"')<svg.indexOf('x="9999" y="9999" width="120"'));
});

test('failed, invalid, or cancelled render staging preserves document and autosave', () => {
  const store={writes:0,value:null,getItem(){return this.value;},setItem(_key,value){this.value=value;this.writes++;}};
  const initial=createDocument(),controller=new DocumentController(initial,store);
  const savedDoc=addObject(initial,{type:'rect',name:'Saved',x:1,y:2,width:30,height:40});
  controller.apply(savedDoc);
  const saved=store.value,writes=store.writes,current=controller.current;
  const candidate=addObject(createDocument(),{type:'frame',name:'Import',x:0,y:0,width:200,height:100});
  assert.equal(controller.recover(candidate,()=>true,()=>{throw new Error('render failed');}).reason,'render-failed');
  assert.equal(controller.current,current);
  assert.equal(store.value,saved);
  assert.equal(store.writes,writes);
  assert.equal(controller.recover(candidate,()=>true,()=>()=>{throw new Error('commit render failed');}).reason,'render-failed');
  assert.equal(controller.current,current);
  assert.equal(store.value,saved);
  assert.equal(store.writes,writes);
  let staged=false;
  assert.equal(controller.recover(candidate,()=>false,()=>{staged=true;}).reason,'cancelled');
  assert.equal(staged,false);
  assert.equal(controller.current,current);
  assert.equal(store.value,saved);
  assert.equal(store.writes,writes);
  assert.throws(()=>controller.recover({version:1,objects:[{type:'rect'}]},()=>true,()=>{staged=true;}));
  assert.equal(staged,false);
  assert.equal(store.writes,writes);
});

test('failed autosave writes keep original bytes, retain memory edits and allow JSON export', () => {
  const original = 'unreadable-but-preserved';
  const storage = { value: original, getItem() { return this.value; }, setItem() { throw new Error('QuotaExceededError'); } };
  const controller = DocumentController.restore(() => storage);
  assert.equal(controller.rawRecovery(), original);
  const valid = addObject(createDocument(), { type:'rect', name:'Valid recovery', x:0, y:0, width:10, height:10 });
  assert.equal(controller.recover(valid, () => true).saved, false);
  assert.equal(controller.dirty, true);
  assert.equal(controller.exportJson().includes('Valid recovery'), true);
  assert.equal(storage.value, original);
});

test('cancelled dirty import preserves committed document and autosave', () => {
  const store = { writes:0, value:null, getItem() { return this.value; }, setItem(_k,v) { this.value=v; this.writes++; } };
  let doc = addObject(createDocument(), { type:'rect', name:'Saved', x:0, y:0, width:10, height:10 });
  const controller = new DocumentController(doc, store);
  controller.apply(addObject(doc, { type:'ellipse', name:'Unsaved', x:5, y:5, width:5, height:5 }));
  const before = controller.current, raw = store.value, writes = store.writes;
  const imported = addObject(createDocument(), { type:'text', name:'Import', text:'Hi', x:0, y:0, width:20, height:20 });
  const result = controller.recover(imported, () => false);
  assert.equal(result.reason, 'cancelled');
  assert.equal(controller.current, before);
  assert.equal(store.value, raw);
  assert.equal(store.writes, writes);
});
