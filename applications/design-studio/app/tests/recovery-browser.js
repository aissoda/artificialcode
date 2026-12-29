import { DocumentController } from '../src/controller.js';
import { createDocument, addObject, deserialize, layoutObjects, renderOrder, exportSvg, serialize, createComponent, addInstance, updateObject, updateComponentObject, setComponentVariant, setVariable, resolveDesign } from '../src/model.js';

const output = document.querySelector('#output');
const check = (condition, message) => { if (!condition) throw new Error(message); };
function downloadRaw(bytes) {
  const link = document.createElement('a');
  const url = URL.createObjectURL(new Blob([bytes], { type:'application/octet-stream' }));
  link.href = url;
  link.download = 'open-studio-storage-raw.txt';
  link.click();
  setTimeout(() => URL.revokeObjectURL(url), 1000);
}
async function testOpenHandler(lines) {
  const indexUrl = new URL('../index.html', location.href);
  const appUrl = new URL('../src/app.js', location.href);
  const bootUrl = new URL('./open-storage-bootstrap.js', location.href);
  const response = await fetch(indexUrl);
  check(response.ok, 'Could not load the editor shell for the Open regression');
  const shell = await response.text();
  const makeShell = withAdapter => {
    let result = shell.replace('<html lang="en">', '<html lang="en" data-require-memory-storage>');
    result = result.replace('</head>', `<base href="${indexUrl.href}"><meta http-equiv="Content-Security-Policy" content="default-src 'self'; script-src 'self'; style-src 'self' 'unsafe-inline'; img-src 'self' blob:"><script>window.__inlineCspCanary = true;</script></head>`);
    return result.replace(
      '<script type="module" src="./src/app.js"></script>',
      `${withAdapter ? `<script src="${bootUrl.href}"></script>` : ''}<script type="module" src="${appUrl.href}"></script>`
    );
  };
  const missingAdapter = document.createElement('iframe');
  missingAdapter.hidden = true;
  document.body.append(missingAdapter);
  missingAdapter.srcdoc = makeShell(false);
  await new Promise(resolve => missingAdapter.addEventListener('load', resolve, { once:true }));
  check(missingAdapter.contentWindow.__inlineCspCanary !== true,
    'Inline script ran despite the harness CSP');
  check(missingAdapter.contentDocument.documentElement.dataset.openStudioStarted !== 'true',
    'Editor started without the required explicit in-memory adapter');
  missingAdapter.remove();

  const frame = document.createElement('iframe');
  frame.hidden = true;
  document.body.append(frame);
  const win = frame.contentWindow;
  try {
    frame.srcdoc = makeShell(true);
    await new Promise((resolve, reject) => {
      frame.addEventListener('load', resolve, { once:true });
      frame.addEventListener('error', reject, { once:true });
    });
    const doc = frame.contentDocument;
    check(win.__inlineCspCanary !== true, 'Inline script ran despite the harness CSP');
    check(doc.querySelector('meta[http-equiv="Content-Security-Policy"]').content.includes('img-src \'self\' blob:'),
      'Harness CSP does not explicitly permit blob images');
    check(win.__isolatedAutosave && doc.documentElement.dataset.openStudioStarted === 'true',
      'Editor did not start with the explicit in-memory adapter');
    win.confirm = () => true;
    doc.querySelector('[data-add="rect"]').click();
    const objects = Array.from({ length:10000 }, (_, i) => ({
      id:`open-deep-${i}`, type:'frame', name:`Frame ${i}`, x:i, y:i,
      width:100, height:80, fill:'#ffffff', text:'',
      ...(i ? { parentId:`open-deep-${i-1}` } : {})
    }));
    const project = JSON.stringify({ version:1, objects });
    const input = doc.querySelector('#file');
    const actualOpenHandler = input.onchange;
    let openCompletion = null;
    input.onchange = function(event) {
      openCompletion = actualOpenHandler.call(this, event);
      return openCompletion;
    };
    const open = async bytes => {
      doc.querySelector('#import').click();
      const transfer = new DataTransfer();
      transfer.items.add(new File([bytes], 'project.json', { type:'application/json' }));
      Object.defineProperty(input, 'files', { configurable:true, value:transfer.files });
      const event = new win.Event('change', { bubbles:true });
      openCompletion = null;
      input.dispatchEvent(event);
      check(openCompletion && typeof openCompletion.then === 'function',
        'Dispatched Open change did not invoke its async handler');
      await openCompletion;
    };
    await open(project);
    check(doc.querySelector('#count').textContent === '10000', 'Open handler did not mount the deep project');
    check(doc.querySelector('#canvas').children.length === 10000, 'Open handler did not paint every deep frame');
    check(JSON.parse(win.__isolatedAutosave.value).objects.length === 10000, 'Open handler did not persist the deep project');

    const mountedCanvas = doc.querySelector('#canvas').innerHTML;
    const mountedAutosave = win.__isolatedAutosave.value;
    const writesBeforeFault = win.__isolatedAutosave.writes;
    const createElementNS = doc.createElementNS.bind(doc);
    let renderFaults = 0, recoveryRenderRects = 0;
    doc.createElementNS = (...args) => {
      if (args[1] === 'rect' && renderFaults === 0) {
        renderFaults++;
        throw new Error('simulated staging render failure');
      }
      if (args[1] === 'rect' && renderFaults === 1) recoveryRenderRects++;
      return createElementNS(...args);
    };
    await open(JSON.stringify({ version:1, objects:[{
      id:'render-failure', type:'frame', name:'Failure candidate',
      x:0, y:0, width:100, height:80, fill:'#ffffff', text:''
    }] }));
    doc.createElementNS = createElementNS;
    check(renderFaults === 1, 'Injected render fault did not fire exactly once');
    check(recoveryRenderRects === 10000, 'Open recovery redraw did not recreate all prior rectangles');
    check(doc.querySelector('#canvas').innerHTML === mountedCanvas, 'Failed Open changed the visible design');
    check(win.__isolatedAutosave.value === mountedAutosave, 'Failed Open changed autosave');
    check(win.__isolatedAutosave.writes === writesBeforeFault, 'Failed Open performed an autosave write');
    const recoveryProject = JSON.stringify({ version:1, objects:[{
      id:'recovered-after-fault', type:'rect', name:'Recovered',
      x:4, y:5, width:20, height:20, fill:'#123456', text:''
    }] });
    await open(recoveryProject);
    check(doc.querySelector('#count').textContent === '1', 'Open did not render successfully after staging fault');
    check(win.__isolatedAutosave.writes === writesBeforeFault + 1, 'Successful recovery import did not write exactly once');
    doc.querySelector('[data-add="frame"]').click();
    const flow=doc.querySelector('#flow');
    flow.value='vertical';
    flow.dispatchEvent(new win.Event('change',{bubbles:true}));
    doc.querySelector('#nest').checked=true;
    doc.querySelector('[data-add="rect"]').click();
    [...doc.querySelectorAll('#list input')].find(input=>input.value==='Frame 1').closest('.layer').click();
    win.prompt=()=> 'Auto Component';
    doc.querySelector('#componentCreate').click();
    doc.querySelector('#componentInsert').click();
    const prompts=['Compact','150','Wide','240','Compact','150'];
    win.prompt=()=>prompts.shift();
    doc.querySelector('#componentVariant').click();
    doc.querySelector('#componentVariant').click();
    doc.querySelector('#componentVariant').click();
    const systemAutosave=win.__isolatedAutosave.value;
    const systemDoc=JSON.parse(systemAutosave);
    const instance=systemDoc.objects.find(object=>object.type==='instance');
    check(instance&&instance.variantId==='Compact'&&systemDoc.components[0].sourceObjects[0].layout==='vertical',
      'Editor controls did not create an auto-layout component and switch variants');
    check(doc.querySelector('#canvas').children.length>=5,'Component instance did not render on canvas');
    const writesBeforeReject=win.__isolatedAutosave.writes;
    const rejectPrompts=['Broken','200000'];
    win.prompt=()=>rejectPrompts.shift();
    doc.querySelector('#componentVariant').click();
    check(win.__isolatedAutosave.writes===writesBeforeReject&&win.__isolatedAutosave.value===systemAutosave,
      'Rejected frame variant changed autosave');
    const canvasBeforeBadToken=doc.querySelector('#canvas').innerHTML;
    const writesBeforeBadToken=win.__isolatedAutosave.writes;
    const badTokenDoc=structuredClone(systemDoc);
    badTokenDoc.variables ||= [];
    badTokenDoc.variables.push({name:'bad name',value:'#123456'});
    await open(JSON.stringify(badTokenDoc));
    check(doc.querySelector('#canvas').innerHTML===canvasBeforeBadToken&&
      win.__isolatedAutosave.value===systemAutosave&&win.__isolatedAutosave.writes===writesBeforeBadToken,
      'Unused invalid variable Open changed design or autosave');
    const visibleBeforeInvalidOpen=doc.querySelector('#canvas').innerHTML;
    const writesBeforeInvalidOpen=win.__isolatedAutosave.writes;
    const invalidProject=structuredClone(systemDoc);
    invalidProject.objects.find(object=>object.type==='instance').overrides=[];
    await open(JSON.stringify(invalidProject));
    check(doc.querySelector('#canvas').innerHTML===visibleBeforeInvalidOpen&&
      win.__isolatedAutosave.value===systemAutosave&&win.__isolatedAutosave.writes===writesBeforeInvalidOpen,
      'Invalid override Open changed visible design or autosave');
    const reopenDoc=structuredClone(systemDoc);
    reopenDoc.objects.find(object=>object.id===instance.id).variantId='Wide';
    const reopenBytes=serialize(reopenDoc);
    await open(reopenBytes);
    check(doc.querySelector('#count').textContent===String(systemDoc.objects.length),
      'Open did not install the distinct variant project');
    check(doc.querySelector(`#canvas [data-id="${instance.id}"]`)?.getAttribute('width')==='240',
      'Open did not render the reopened Wide variant');
    check(win.__isolatedAutosave.value===reopenBytes&&JSON.parse(win.__isolatedAutosave.value).components[0].variants.length===2,
      'Open did not persist the reopened component links');
    const protoBase=JSON.parse(win.__isolatedAutosave.value);
    const sourceFrame=protoBase.objects.find(object=>object.type==='frame'&&object.name==='Frame 1');
    const clickTarget=protoBase.objects.find(object=>object.type==='rect'&&object.parentId===sourceFrame.id);
    doc.querySelector('[data-add="frame"]').click();
    const targetFrame=JSON.parse(win.__isolatedAutosave.value).objects.find(object=>object.type==='frame'&&object.name==='Frame 2');
    [...doc.querySelectorAll('#list input')].find(input=>input.value===clickTarget.name).closest('.layer').click();
    win.prompt=()=>targetFrame.name;
    doc.querySelector('#prototypeLink').click();
    const linkedDoc=JSON.parse(win.__isolatedAutosave.value);
    check(linkedDoc.objects.find(object=>object.id===clickTarget.id).prototypeTargetId===targetFrame.id,
      'Editor link control did not persist the frame target');
    const linkedBytes=serialize(linkedDoc);
    await open(linkedBytes);
    check(win.__isolatedAutosave.value===linkedBytes&&
      JSON.parse(win.__isolatedAutosave.value).objects.find(object=>object.id===clickTarget.id).prototypeTargetId===targetFrame.id,
      'Prototype target did not survive real editor reopen');
    [...doc.querySelectorAll('#list input')].find(input=>input.value===sourceFrame.name).closest('.layer').click();
    const writesBeforePreview=win.__isolatedAutosave.writes, savedBeforePreview=win.__isolatedAutosave.value;
    doc.querySelector('#prototypePreview').click();
    check(win.__isolatedAutosave.writes===writesBeforePreview,'Starting preview wrote autosave');
    const hotspotNode=doc.querySelector(`#canvas [data-id="${clickTarget.id}"]`);
    check(hotspotNode,'Prototype click target is missing from the preview canvas');
    hotspotNode.dispatchEvent(new win.MouseEvent('click',{bubbles:true}));
    check(doc.querySelector(`#canvas [data-id="${targetFrame.id}"]`),'Prototype click did not navigate to destination frame');
    doc.querySelector('#prototypePreview').click();
    check(win.__isolatedAutosave.writes===writesBeforePreview&&win.__isolatedAutosave.value===savedBeforePreview,
      'Preview navigation changed design or autosave');
    const pngProject={version:1,objects:[
      {id:'png-outer',type:'frame',name:'PNG parent',x:20,y:30,width:200,height:140,fill:'#ffffff',text:'',layout:'vertical',align:'stretch',gap:0,padding:5},
      {id:'png-target',type:'frame',name:'PNG target',x:0,y:0,width:80,height:80,fill:'#ffffff',text:'',parentId:'png-outer'},
      {id:'png-visible',type:'rect',name:'Visible color',x:10,y:10,width:30,height:30,fill:'#123456',text:'',parentId:'png-target',local:true},
      {id:'png-overflow',type:'rect',name:'Overflow color',x:175,y:10,width:40,height:30,fill:'#ff0000',text:'',parentId:'png-target',local:true}
    ]};
    await open(JSON.stringify(pngProject));
    [...doc.querySelectorAll('#list input')].find(input=>input.value==='PNG target').closest('.layer').click();
    const nativeCreate=win.URL.createObjectURL.bind(win.URL),blobByUrl=new Map();
    win.URL.createObjectURL=blob=>{const url=nativeCreate(blob);blobByUrl.set(url,blob);return url;};
    let pngResolve;
    const pngReady=new Promise(resolve=>{pngResolve=resolve;});
    const anchorClick=win.HTMLAnchorElement.prototype.click;
    win.HTMLAnchorElement.prototype.click=function(){
      if(this.download.endsWith('.png')){pngResolve(blobByUrl.get(this.href));return;}
      return anchorClick.call(this);
    };
    doc.querySelector('#png').click();
    const pngBlob=await Promise.race([
      pngReady,
      new Promise((_,reject)=>setTimeout(()=>reject(new Error('PNG export stalled before producing a blob')),5000))
    ]);
    check(pngBlob instanceof win.Blob&&pngBlob.type==='image/png','PNG export did not produce an image/png blob');
    const pngBytes=await pngBlob.arrayBuffer(),pngView=new DataView(pngBytes);
    check(pngView.getUint32(16)===190&&pngView.getUint32(20)===80,
      'PNG dimensions do not match the layout-resolved Stretch frame artboard');
    const bitmap=await createImageBitmap(pngBlob),pixelCanvas=document.createElement('canvas');
    pixelCanvas.width=bitmap.width;pixelCanvas.height=bitmap.height;
    const pixelContext=pixelCanvas.getContext('2d');pixelContext.drawImage(bitmap,0,0);
    const contentPixel=pixelContext.getImageData(15,15,1,1).data;
    const overflowPixel=pixelContext.getImageData(188,15,1,1).data;
    const outsidePixel=pixelContext.getImageData(bitmap.width-10,bitmap.height-10,1,1).data;
    bitmap.close();
    check(contentPixel[0]===18&&contentPixel[1]===52&&contentPixel[2]===86,
      'PNG content color differs from the canvas object');
    check(overflowPixel[0]===255&&overflowPixel[1]===0&&overflowPixel[2]===0&&
      outsidePixel[0]===255&&outsidePixel[1]===255&&outsidePixel[2]===255,
      'PNG did not retain the clipped overflow slice at the artboard edge');
    win.URL.createObjectURL=nativeCreate;win.HTMLAnchorElement.prototype.click=anchorClick;
    lines.push('PASS: editor prototype links persist, preview navigates with zero writes, and frame PNG matches artboard dimensions/color/clipping');
    lines.push('PASS: invalid overrides are rejected by real Open without changing design/autosave');
    lines.push('PASS: unused invalid variable is rejected by real Open with unchanged design/autosave');
    lines.push('PASS: editor controls create auto-layout component, instance, switch variants, reopen valid project, and reject invalid override without writes');
    lines.push('PASS: CSP-blocked-inline harness requires memory adapter; Open deep import, one staging fault, zero failed writes, then recovery render');
  } finally {
    frame.remove();
  }
}

document.querySelector('#run').addEventListener('click', async () => {
  const lines = [];
  try {
    const key = `open-studio-recovery-harness:${crypto.randomUUID()}`;
    let writes = 0;
    const adapter = { getItem() { return localStorage.getItem(key); }, setItem(_k, value) { writes++; localStorage.setItem(key, value); } };
    try {
      const damaged = '{"version":1,"objects":[{"type":';
      localStorage.setItem(key, damaged);
      const controller = DocumentController.restore(() => adapter);
      check(controller.state === 'damaged', 'Malformed bytes were not marked damaged');
      const candidate = addObject(createDocument(), { type:'rect', name:'Replacement', x:0, y:0, width:10, height:10 });
      check(controller.rawRecovery() === damaged, 'Raw recovery did not expose original bytes');
      downloadRaw(controller.rawRecovery());
      check(writes === 0, 'Reading raw recovery wrote storage');
      controller.apply(candidate);
      controller.undo(); controller.redo();
      check(localStorage.getItem(key) === damaged && writes === 0, 'Edit/history action wrote damaged storage');
      const beforeCancel = controller.current;
      check(controller.recover(candidate, () => false).reason === 'cancelled', 'Cancel was not honored');
      check(controller.current === beforeCancel && localStorage.getItem(key) === damaged && writes === 0, 'Cancel changed project or storage');
      check(controller.recover(candidate, () => true).accepted, 'Confirmed in-memory recovery failed');
      check(controller.state === 'damaged' && localStorage.getItem(key) === damaged && writes === 0, 'Import overwrote permanently read-only storage');
      check(controller.reset(() => true).accepted, 'In-memory Reset failed');
      check(controller.state === 'damaged' && localStorage.getItem(key) === damaged && writes === 0, 'Reset overwrote permanently read-only storage');
      lines.push('PASS: raw download, import, and Reset preserve original damaged autosave bytes');
      check(DocumentController.restore(() => { throw Error('denied'); }).state === 'unavailable', 'Denied storage was not isolated');
      lines.push('PASS: denied provider is classified unavailable');
      const deepObjects=Array.from({length:10000},(_,i)=>({id:`browser-deep-${i}`,type:'frame',name:`Frame ${i}`,x:i,y:i,width:100,height:80,fill:'#ffffff',text:'',...(i?{parentId:`browser-deep-${i-1}`}:{})}));
      const deep=deserialize({version:1,objects:deepObjects});
      check(layoutObjects(deep).length===10000&&renderOrder(layoutObjects(deep)).at(-1).id==='browser-deep-9999','Deep frame traversal failed');
      check((exportSvg(deep).match(/<rect /g)||[]).length===10001,'Deep SVG output failed');
      lines.push('PASS: 10,000-deep layout and SVG traversal');
      let system=createDocument();
      system=addObject(system,{type:'rect',name:'Source card',x:10,y:20,width:30,height:40,fill:'#112233'});
      const sourceId=system.objects[0].id;
       system=createComponent(system,'Browser Card',sourceId);
       const componentId=system.components[0].id;
       system=setVariable(system,'brand','#abcdef');
       system=addInstance(system,componentId,{x:100,y:80},{fill:'$brand'});
       const instanceId=system.objects.at(-1).id;
      system=updateComponentObject(system,componentId,sourceId,{width:55});
      system=setComponentVariant(system,componentId,'Compact',{[sourceId]:{width:18}});
      system=updateObject(system,instanceId,{variantId:'Compact'});
      const persisted=deserialize(serialize(system));
      const resolved=resolveDesign(persisted).find(o=>o.instanceId===instanceId);
      check(resolved.width===18&&resolved.fill==='#abcdef','Component source/variant/token propagation failed after reopen');
      check(exportSvg(persisted).includes('width="18"')&&layoutObjects(persisted).some(o=>o.instanceId===instanceId),
        'Canvas/SVG component resolution differs');
      check(JSON.stringify(persisted.components)===JSON.stringify(system.components),'Component links did not survive save/reopen');
      lines.push('PASS: component source, variant, override, variable and link persistence resolve consistently');
      const stable=addObject(createDocument(),{type:'rect',name:'Before failed render',x:0,y:0,width:10,height:10});
      localStorage.setItem(key,serialize(stable));
      writes=0;
      const stableController=DocumentController.restore(()=>adapter),stableRaw=localStorage.getItem(key),stableDoc=stableController.current;
      const badRender=stableController.recover(candidate,()=>true,()=>{throw Error('simulated renderer failure');});
      check(badRender.reason==='render-failed'&&stableController.current===stableDoc&&localStorage.getItem(key)===stableRaw&&writes===0,'Failed render changed document or autosave');
      lines.push('PASS: failed render leaves document and autosave unchanged');
      await testOpenHandler(lines);
    } finally { localStorage.removeItem(key); }
    output.textContent = lines.join('\n');
  } catch (error) { output.textContent = `FAIL: ${error.message}`; }
});
