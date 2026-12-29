export const STORAGE_KEY = 'design-studio.document.v1';
const clone = value => structuredClone(value);
export function createDocument() { return { version: 1, objects: [], past: [], future: [], components: [], variables: [] }; }
function commit(doc, objects) {
  if (objects.length > 10000) throw new Error('Projects are limited to 10,000 layers');
  if (objects.length === doc.objects.length && objects.every((o, i) => JSON.stringify(o) === JSON.stringify(doc.objects[i]))) return doc;
  const ids = new Set();
  for (const object of objects) { validObject(object); if (ids.has(object.id)) throw new Error('Duplicate object id'); ids.add(object.id); }
  validateParents(objects);
  const candidate={...doc,version:1,objects};
  validateDesignSystem(candidate);
  return { ...candidate, past: [...(doc.past || []), clone(doc.objects)], future: [] };
}
function validObject(o) {
  if (!o || !['frame', 'rect', 'ellipse', 'text', 'instance'].includes(o.type)) throw new Error('Unsupported object type');
  const allowed = new Set(['id', 'type', 'name', 'x', 'y', 'width', 'height', 'fill', 'text', 'parentId', 'local', 'layout', 'align', 'gap', 'padding', 'componentId', 'variantId', 'overrides', 'prototypeTargetId']);
  if (Object.keys(o).some(key => !allowed.has(key))) throw new Error('Unsupported object field');
  for (const k of ['x', 'y', 'width', 'height']) if (!Number.isFinite(o[k]) || Math.abs(o[k]) > 1e6 || (['width', 'height'].includes(k) && (o[k] <= 0 || o[k] > 1e5))) throw new Error('Invalid dimensions');
  if (typeof o.name !== 'string' || !o.name.trim() || o.name.length > 120) throw new Error('Invalid name');
  if (typeof o.id !== 'string' || !/^[\w-]{1,100}$/.test(o.id)) throw new Error('Invalid object id');
  if (typeof o.fill !== 'string' || (!/^\$[\w-]+$/.test(o.fill) && !/^#[0-9a-fA-F]{6}$/.test(o.fill))) throw new Error('Invalid fill color');
  if (typeof o.text !== 'string' || o.text.length > 20000) throw new Error('Invalid text field');
  if (o.parentId !== undefined && (typeof o.parentId !== 'string' || !/^[\w-]{1,100}$/.test(o.parentId))) throw new Error('Invalid parent frame');
  if (o.local !== undefined && (typeof o.local !== 'boolean' || (o.local && o.parentId === undefined))) throw new Error('Local coordinates require a parent frame');
  if (o.type === 'instance' && (typeof o.componentId !== 'string' || !o.overrides || typeof o.overrides !== 'object' || Array.isArray(o.overrides) || (o.variantId !== null && typeof o.variantId !== 'string'))) throw new Error('Invalid component instance');
  if (o.type === 'frame') {
    if (o.layout !== undefined && !['none', 'horizontal', 'vertical'].includes(o.layout)) throw new Error('Invalid frame layout');
    if (o.align !== undefined && !['start', 'center', 'end', 'stretch'].includes(o.align)) throw new Error('Invalid frame alignment');
    for (const key of ['gap', 'padding']) if (o[key] !== undefined && !(typeof o[key]==='string' && /^\$[\w-]+$/.test(o[key])) && (!Number.isFinite(o[key]) || o[key] < 0 || o[key] > 10000)) throw new Error('Invalid frame spacing');
    if (typeof o.padding === 'number' && o.padding * 2 >= Math.min(o.width, o.height)) throw new Error('Frame padding must leave inner space');
  } else if (['layout', 'align', 'gap', 'padding'].some(key => o[key] !== undefined)) throw new Error('Layout settings belong to frames');
}
function validateParents(objects) {
  const byId = new Map(objects.map(o => [o.id, o]));
  for (const o of objects) {
    if (o.parentId === undefined) continue;
    const parent = byId.get(o.parentId);
    if (!parent || parent.type !== 'frame' || parent.id === o.id) throw new Error('Parent must be another frame');
  }
  const finished = new Set();
  for (const object of objects) {
    const chain = [], active = new Set();
    let cursor = object;
    while (cursor && !finished.has(cursor.id)) {
      if (active.has(cursor.id)) throw new Error('Frame nesting cycle');
      active.add(cursor.id); chain.push(cursor.id);
      cursor = cursor.parentId ? byId.get(cursor.parentId) : null;
    }
    for (const id of chain) finished.add(id);
  }
}
export function addObject(doc, input) {
  const item = { id: crypto.randomUUID(), name: input.name || input.type, fill: input.type === 'text' ? '#242733' : '#a5a7f5', text: '', ...(input.type === 'frame' ? { layout:'none', align:'start', gap:0, padding:0 } : {}), ...input };
  validObject(item); return commit(doc, [...doc.objects, item]);
}
function edit(doc, id, fn) {
  if (!doc.objects.some(o => o.id === id)) return doc;
  const next = commit(doc, doc.objects.map(o => o.id === id ? fn({ ...o }) : o));
  if (next === doc || !doc.components?.some(c => c.sourceIds?.includes(id))) return next;
  const components = doc.components.map(c => c.sourceIds?.includes(id) ? { ...c, sourceObjects: next.objects.filter(o => c.sourceIds.includes(o.id)).map(clone) } : c);
  const candidate={ ...next, components };
  validateProject(candidate);
  return candidate;
}
export const moveObject = (d, id, dx, dy) => isLayoutManaged(d, id) ? d : edit(d, id, o => ({ ...o, x: o.x + dx, y: o.y + dy }));
export const resizeObject = (d, id, width, height) => updateObject(d, id, { width: Math.max(8, width), height: Math.max(8, height) });
export const renameObject = (d, id, name) => edit(d, id, o => ({ ...o, name: String(name) }));
export const updateObject = (d, id, patch) => edit(d, id, o => {
  for (const dimension of ['width', 'height']) if (dimension in patch && !Number.isFinite(patch[dimension])) throw new Error('Invalid dimension');
  const next = { ...o, ...patch, id: o.id, type: o.type };
  if (isDimensionManaged(d, id, 'width')) next.width = o.width;
  if (isDimensionManaged(d, id, 'height')) next.height = o.height;
  validObject(next); return next;
});
export function reorderLayer(doc, id, index) {
  const objects = [...doc.objects], at = objects.findIndex(o => o.id === id);
  if (at < 0) return doc;
  const parentId = objects[at].parentId;
  const siblings = objects.map((o, i) => o.parentId === parentId ? i : -1).filter(i => i >= 0);
  const siblingIndex = siblings.indexOf(at);
  const direction = Math.sign(Math.max(0, Math.min(objects.length - 1, index)) - at);
  const targetSibling = Math.max(0, Math.min(siblings.length - 1, siblingIndex + direction));
  if (targetSibling === siblingIndex) return doc;
  const target = siblings[targetSibling];
  [objects[at], objects[target]] = [objects[target], objects[at]];
  return commit(doc, objects);
}
export function setFrameLayout(doc, id, config) {
  return edit(doc, id, o => {
    if (o.type !== 'frame') throw new Error('Only frames have layout settings');
    return { ...o, layout: config.layout, align: config.align, gap: config.gap, padding: config.padding };
  });
}
export function setPrototypeLink(doc, sourceId, targetFrameId) {
  const target=doc.objects.find(o=>o.id===targetFrameId);
  if(!target||target.type!=='frame') throw new Error('Prototype destination must be a frame');
  if(sourceId===targetFrameId) throw new Error('A frame cannot link to itself');
  return updateObject(doc,sourceId,{prototypeTargetId:targetFrameId});
}
export function createComponent(doc, name, rootId) {
  const root = doc.objects.find(o => o.id === rootId);
  if (!root || root.type === 'instance') throw new Error('Component source must be a regular object');
  const byParent = new Map();
  for (const o of doc.objects) if (o.parentId) byParent.set(o.parentId, [...(byParent.get(o.parentId) || []), o]);
  const ids = [], stack = [root];
  while (stack.length) {
    const object = stack.pop();
    if (ids.includes(object.id)) throw new Error('Circular component source');
    ids.push(object.id);
    for (const child of byParent.get(object.id) || []) stack.push(child);
  }
  if (doc.components?.some(c => c.sourceIds?.some(id => ids.includes(id)))) throw new Error('Nested/circular component links are not supported');
  const component = { id:crypto.randomUUID(), name:String(name).trim(), rootId, sourceIds:ids, sourceObjects:doc.objects.filter(o => ids.includes(o.id)).map(clone), variants:[] };
  if (!component.name) throw new Error('Component name is required');
  return { ...doc, components:[...(doc.components || []), component], past:[...(doc.past || [])], future:[] };
}
export function updateComponentObject(doc, componentId, sourceId, patch) {
  const component = doc.components?.find(c => c.id === componentId);
  if (!component || !component.sourceIds.includes(sourceId)) throw new Error('Unknown component source object');
  return updateObject(doc, sourceId, patch);
}
export function addInstance(doc, componentId, placement = {}, overrides = {}) {
  const component = doc.components?.find(c => c.id === componentId);
  if (!component) throw new Error('Unknown component');
  const source = component.sourceObjects.find(o => o.id === component.rootId);
  const {layout,align,gap,padding,local,...base}=clone(source);
  const item = { ...base, id:crypto.randomUUID(), name:`${component.name} instance`, x:placement.x ?? source.x, y:placement.y ?? source.y, type:'instance', componentId, variantId:null, overrides:clone(overrides) };
  return commitInstance(doc,item);
}
function commitInstance(doc, item) {
  if (doc.objects.length >= 10000) throw new Error('Projects are limited to 10,000 layers');
  validObject(item);
  const candidate={...doc,objects:[...doc.objects,item]};
  validateDesignSystem(candidate);
  return { ...candidate, past:[...(doc.past || []),clone(doc.objects)], future:[] };
}
export function setComponentVariant(doc, componentId, name, overrides) {
  const components = [...(doc.components || [])], index=components.findIndex(c=>c.id===componentId);
  if(index<0) throw new Error('Unknown component');
  const component={...components[index]}, variants=[...(component.variants || [])], vi=variants.findIndex(v=>v.name===name);
  const variant={name:String(name),overrides:clone(overrides)};
  if(vi<0) variants.push(variant); else variants[vi]=variant;
  component.variants=variants; components[index]=component;
  const candidate={...doc,components};
  validateDesignSystem(candidate);
  return {...candidate,past:[...(doc.past || [])],future:[]};
}
export function setVariable(doc, name, value) {
  name=String(name).trim();
  validateVariableName(name);
  const variables=[...(doc.variables || []).filter(v=>v.name!==name),{name,value:String(value)}];
  const map=new Map(variables.map(v=>[v.name,v.value]));
  for(const tokenName of map.keys()) {
    const seen=new Set(); let current=tokenName;
    while(typeof map.get(current)==='string' && map.get(current).startsWith('$')) {
      if(seen.has(current)) throw new Error('Circular variable link');
      seen.add(current); current=map.get(current).slice(1);
      if(!map.has(current)) throw new Error(`Unknown variable: ${current}`);
    }
  }
  const candidate={...doc,variables};
  validateDesignSystem(candidate);
  return {...candidate,past:[...(doc.past || [])],future:[]};
}
function resolveToken(value, variables) {
  if(typeof value!=='string' || !value.startsWith('$')) return value;
  const token=variables.find(v=>v.name===value.slice(1));
  if(!token) throw new Error(`Unknown variable: ${value.slice(1)}`);
  return resolveToken(token.value,variables);
}
function validateVariableName(name) {
  if(typeof name!=='string'||!/^[\w-]{1,80}$/.test(name)) throw new Error('Invalid variable name');
}
export function resolveDesign(doc) {
  validateProject(doc);
  const variables=doc.variables || [], ordinary=doc.objects.filter(o=>o.type!=='instance').map(o=>({
    ...o,fill:resolveToken(o.fill,variables),
    ...(o.type==='frame'?{gap:Number(resolveToken(o.gap ?? 0,variables)),padding:Number(resolveToken(o.padding ?? 0,variables))}:{})
  }));
  const byInstance=[];
  for(const instance of doc.objects.filter(o=>o.type==='instance')) {
    const component=doc.components?.find(c=>c.id===instance.componentId);
    if(!component) throw new Error('Instance references missing component');
    const variant=component.variants?.find(v=>v.name===instance.variantId);
    const rootSource=component.sourceObjects.find(o=>o.id===component.rootId);
    for(const source of component.sourceObjects) {
      const inherited=variant?.overrides?.[source.id] || {};
      const over=source.id===component.rootId ? instance.overrides || {} : {};
      byInstance.push({...source,...inherited,...over,id:`${instance.id}:${source.id}`,instanceId:instance.id,componentId:component.id,
        parentId:source.id===component.rootId ? instance.parentId : `${instance.id}:${source.parentId}`,
        x:source.id!==component.rootId && source.local ? source.x : source.x+(instance.x-rootSource.x),
        y:source.id!==component.rootId && source.local ? source.y : source.y+(instance.y-rootSource.y),
        fill:resolveToken(over.fill ?? inherited.fill ?? source.fill,variables),
        ...(source.type==='frame'?{gap:Number(resolveToken(over.gap ?? inherited.gap ?? source.gap ?? 0,variables)),padding:Number(resolveToken(over.padding ?? inherited.padding ?? source.padding ?? 0,variables))}:{})});
    }
  }
  return [...ordinary,...byInstance];
}
function validateProject(doc) {
  if(!doc||doc.version!==1||!Array.isArray(doc.objects)||doc.objects.length>10000) throw new Error('Unsupported or invalid project file');
  const ids=new Set();
  for(const object of doc.objects) {
    validObject(object);
    if(ids.has(object.id)) throw new Error('Duplicate object id');
    ids.add(object.id);
  }
  validateParents(doc.objects);
  const frameIds=new Set(doc.objects.filter(o=>o.type==='frame').map(o=>o.id));
  for(const object of doc.objects) if(object.prototypeTargetId!==undefined &&
    (typeof object.prototypeTargetId!=='string'||!frameIds.has(object.prototypeTargetId)||object.prototypeTargetId===object.id))
    throw new Error('Prototype links must target another existing frame');
  validateDesignSystem(doc);
}
function validateDesignSystem(doc) {
  const components=doc.components===undefined?[]:doc.components, variables=doc.variables===undefined?[]:doc.variables;
  if(!Array.isArray(components)||!Array.isArray(variables)) throw new Error('Invalid design-system data');
  const names=new Set();
  for(const token of variables) {
    if(!token||typeof token.name!=='string'||names.has(token.name)||typeof token.value!=='string') throw new Error('Invalid shared variable');
    validateVariableName(token.name);
    names.add(token.name);
  }
  for(const token of variables) resolveToken(`$${token.name}`,variables);
  const componentsById=new Map(), sources=new Set();
  for(const component of components) {
    if(!component||typeof component.id!=='string'||componentsById.has(component.id)||typeof component.name!=='string'||!component.name.trim()||!Array.isArray(component.sourceIds)||!Array.isArray(component.sourceObjects)||!Array.isArray(component.variants)) throw new Error('Invalid component');
    componentsById.set(component.id,component);
    if(!component.sourceIds.includes(component.rootId)||new Set(component.sourceIds).size!==component.sourceIds.length) throw new Error('Invalid component root/source links');
    for(const source of component.sourceObjects) {
      validObject(source);
      if(source.type==='instance'||!component.sourceIds.includes(source.id)||sources.has(source.id)) throw new Error('Circular or overlapping component source');
      sources.add(source.id);
    }
    validateParents(component.sourceObjects);
    if(!component.sourceObjects.some(o=>o.id===component.rootId)) throw new Error('Component root missing');
    const variantNames=new Set();
    for(const variant of component.variants) {
      if(!variant||typeof variant.name!=='string'||!variant.name.trim()||variantNames.has(variant.name)||!variant.overrides||typeof variant.overrides!=='object'||Array.isArray(variant.overrides)) throw new Error('Invalid component variant');
      variantNames.add(variant.name);
      for(const [sourceId,patch] of Object.entries(variant.overrides)) validateOverride(component,sourceId,patch,variables);
    }
  }
  for(const object of doc.objects) if(object.type==='instance') {
    const component=componentsById.get(object.componentId);
    if(!component) throw new Error('Instance references missing component');
    if(object.variantId && !component.variants.some(v=>v.name===object.variantId)) throw new Error('Instance references missing variant');
    const variant=component.variants.find(v=>v.name===object.variantId);
    const combined={...(variant?.overrides?.[component.rootId] || {}),...object.overrides};
    validateOverride(component,component.rootId,combined,variables);
  }
}
function validateOverride(component, sourceId, patch, variables) {
  const source=component.sourceObjects.find(o=>o.id===sourceId);
  if(!source||!patch||typeof patch!=='object'||Array.isArray(patch)) throw new Error('Invalid component override target');
  const allowed=new Set(['name','x','y','width','height','fill','text',...(source.type==='frame'?['layout','align','gap','padding']:[])]);
  if(Object.keys(patch).some(key=>!allowed.has(key))) throw new Error('Unsupported component override');
  const effective={...source,...patch};
  validObject(effective);
  const fill=resolveToken(effective.fill,variables);
  if(typeof fill!=='string'||!/^#[0-9a-fA-F]{6}$/.test(fill)) throw new Error('Component fill variable must resolve to a color');
  if(source.type==='frame') for(const key of ['gap','padding']) {
    const value=Number(resolveToken(effective[key] ?? 0,variables));
    if(!Number.isFinite(value)||value<0||value>10000||(key==='padding'&&value*2>=Math.min(effective.width,effective.height))) throw new Error('Invalid resolved frame instance spacing');
  }
}
export function isLayoutManaged(doc, id) {
  const object = doc.objects.find(o => o.id === id);
  const parent = object?.parentId ? doc.objects.find(o => o.id === object.parentId) : null;
  return Boolean(parent && (parent.layout || 'none') !== 'none');
}
export function isDimensionManaged(doc, id, dimension) {
  const object = doc.objects.find(o => o.id === id);
  const parent = object?.parentId ? doc.objects.find(o => o.id === object.parentId) : null;
  return Boolean(parent?.align === 'stretch' && ((parent.layout === 'vertical' && dimension === 'width') || (parent.layout === 'horizontal' && dimension === 'height')));
}
export function layoutObjects(doc) {
  const result = resolveDesign(doc).map(o => ({ ...o }));
  const original = new Map(result.map(o => [o.id, { ...o }]));
  const children = new Map();
  for (const o of result) if (o.parentId) children.set(o.parentId, [...(children.get(o.parentId) || []), o]);
  const stack = result.filter(o => o.type === 'frame' && !o.parentId).reverse();
  while (stack.length) {
    const frame = stack.pop();
    const list = children.get(frame.id) || [];
    const layout = frame.layout || 'none', gap = frame.gap || 0, padding = frame.padding || 0, align = frame.align || 'start';
    if (layout !== 'none') {
      let cursor = layout === 'horizontal' ? frame.x + padding : frame.y + padding;
      const crossStart = layout === 'horizontal' ? frame.y + padding : frame.x + padding;
      const crossSize = layout === 'horizontal' ? frame.height - 2 * padding : frame.width - 2 * padding;
      for (const child of list) {
        const main = layout === 'horizontal' ? child.width : child.height;
        const cross = layout === 'horizontal' ? child.height : child.width;
        const placedCross = align === 'center' ? crossStart + (crossSize - cross) / 2 : align === 'end' ? crossStart + crossSize - cross : crossStart;
        const minCross = child.type === 'frame' ? 2 * (child.padding || 0) + 1 : 1;
        const stretched = Math.max(crossSize, minCross);
        if (layout === 'horizontal') { child.x = cursor; child.y = align === 'stretch' ? crossStart : placedCross; if (align === 'stretch') child.height = stretched; }
        else { child.y = cursor; child.x = align === 'stretch' ? crossStart : placedCross; if (align === 'stretch') child.width = stretched; }
        cursor += main + gap;
      }
    } else {
      const base = original.get(frame.id);
      const dx = frame.x - base.x, dy = frame.y - base.y;
      for (const child of list) {
        if (child.local) { child.x += frame.x; child.y += frame.y; }
        else { child.x += dx; child.y += dy; }
      }
    }
    for (let i = list.length - 1; i >= 0; i--) if (list[i].type === 'frame') stack.push(list[i]);
  }
  return result;
}
export function renderOrder(objects) {
  const children = new Map();
  for (const o of objects) if (o.parentId) children.set(o.parentId, [...(children.get(o.parentId) || []), o]);
  const result = [];
  const stack = objects.filter(o => !o.parentId).reverse();
  while (stack.length) {
    const object = stack.pop();
    result.push(object);
    const list = children.get(object.id) || [];
    for (let i = list.length - 1; i >= 0; i--) stack.push(list[i]);
  }
  return result;
}
export function undo(doc) {
  const past=doc.past || [], future=doc.future || [];
  if (!past.length) return doc;
  return { ...doc, version: 1, objects: past.at(-1), past: past.slice(0, -1), future: [clone(doc.objects), ...future] };
}
export function redo(doc) {
  const past=doc.past || [], future=doc.future || [];
  if (!future.length) return doc;
  return { ...doc, version: 1, objects: future[0], past: [...past, clone(doc.objects)], future: future.slice(1) };
}
export function serialize(doc) {
  validateProject(doc);
  const data={version:1,objects:doc.objects};
  if(doc.components?.length) data.components=doc.components;
  if(doc.variables?.length) data.variables=doc.variables;
  return JSON.stringify(data,null,2);
}
export function deserialize(raw) {
  const data = typeof raw === 'string' ? JSON.parse(raw) : raw;
  if (!data || data.version !== 1 || !Array.isArray(data.objects) || data.objects.length > 10000) throw new Error('Unsupported or invalid project file');
  if ((data.components !== undefined && !Array.isArray(data.components)) || (data.variables !== undefined && !Array.isArray(data.variables))) throw new Error('Invalid design-system data');
  const ids = new Set();
  for (const o of data.objects) { validObject(o); if (ids.has(o.id)) throw new Error('Invalid object id'); ids.add(o.id); }
  validateParents(data.objects);
  const components=Array.isArray(data.components)?clone(data.components):[];
  const variables=Array.isArray(data.variables)?clone(data.variables):[];
  const componentIds=new Set(), linkedSources=new Set();
  for(const c of components) {
    if(!c || typeof c.id!=='string' || componentIds.has(c.id) || typeof c.name!=='string' || !Array.isArray(c.sourceIds) || !Array.isArray(c.sourceObjects) || !Array.isArray(c.variants)) throw new Error('Invalid component');
    componentIds.add(c.id);
    if(new Set(c.sourceIds).size!==c.sourceIds.length || !c.sourceIds.includes(c.rootId) || c.sourceObjects.some(o=>!c.sourceIds.includes(o.id))) throw new Error('Invalid component source');
    for(const o of c.sourceObjects) {
      validObject(o);
      if(o.type==='instance' || linkedSources.has(o.id)) throw new Error('Circular or overlapping component link');
      linkedSources.add(o.id);
    }
    validateParents(c.sourceObjects);
    const sourceSet=new Set(c.sourceIds);
    for(const o of c.sourceObjects) if(o.parentId && !sourceSet.has(o.parentId)) throw new Error('Component source escapes component');
  }
  for(const object of data.objects) if(object.type==='instance' && !componentIds.has(object.componentId)) throw new Error('Instance references missing component');
  let checked={...data,variables};
  for(const v of variables) checked=setVariable(checked,v.name,v.value);
  for(const c of components) for(const variant of c.variants) {
    if(!variant || typeof variant.name!=='string' || !variant.overrides || typeof variant.overrides!=='object') throw new Error('Invalid component variant');
  }
  const result={ version: 1, objects: clone(data.objects), components, variables, past: [], future: [] };
  validateProject(result);
  return result;
}
export function saveDocument(storage, doc) { storage.setItem(STORAGE_KEY, serialize(doc)); }
export function loadDocument(storage) {
  const raw = storage.getItem(STORAGE_KEY);
  if (!raw) return createDocument();
  return deserialize(raw);
}
const esc = s => String(s).replace(/[&<>"']/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&apos;' }[c]));
const xmlText = s => [...String(s)].filter(ch => {
  const cp = ch.codePointAt(0);
  return cp === 0x9 || cp === 0xa || cp === 0xd || (cp >= 0x20 && cp <= 0xd7ff) || (cp >= 0xe000 && cp <= 0xfffd) || (cp >= 0x10000 && cp <= 0x10ffff);
}).join('');
export function exportSvg(doc) {
  const elements = renderOrder(layoutObjects(doc)).map(o => {
    const fill = esc(o.fill || '#a5a7f5');
    if (o.type === 'frame') return `<rect x="${o.x}" y="${o.y}" width="${o.width}" height="${o.height}" fill="#ffffff" stroke="#d8d9e2"/>`;
    if (o.type === 'rect') return `<rect x="${o.x}" y="${o.y}" width="${o.width}" height="${o.height}" rx="8" fill="${fill}"/>`;
    if (o.type === 'ellipse') return `<ellipse cx="${o.x + o.width / 2}" cy="${o.y + o.height / 2}" rx="${o.width / 2}" ry="${o.height / 2}" fill="${fill}"/>`;
    return `<text x="${o.x}" y="${o.y + 24}" font-family="Arial,sans-serif" font-size="22" fill="${fill}">${esc(xmlText(o.text || ''))}</text>`;
  }).join('\n');
  return `<svg xmlns="http://www.w3.org/2000/svg" width="900" height="600" viewBox="0 0 900 600"><defs><clipPath id="artboard-clip"><rect x="0" y="0" width="900" height="600"/></clipPath></defs><g clip-path="url(#artboard-clip)">${elements}</g></svg>`;
}
export function exportFrameSvg(doc, frameId) {
  const laid=layoutObjects(doc), frame=laid.find(o=>o.id===frameId&&o.type==='frame');
  if(!frame) throw new Error('Select a frame for PNG export');
  const descendants=new Set([frame.id]), children=new Map();
  for(const object of laid) if(object.parentId) children.set(object.parentId,[...(children.get(object.parentId)||[]),object]);
  const stack=[frame];
  while(stack.length) for(const child of children.get(stack.pop().id)||[]) if(!descendants.has(child.id)) { descendants.add(child.id); stack.push(child); }
  const elements=renderOrder(laid).filter(o=>descendants.has(o.id)).map(o=>{
    const fill=esc(o.fill||'#a5a7f5');
    if(o.type==='frame') return `<rect x="${o.x}" y="${o.y}" width="${o.width}" height="${o.height}" fill="#ffffff" stroke="#d8d9e2"/>`;
    if(o.type==='rect') return `<rect x="${o.x}" y="${o.y}" width="${o.width}" height="${o.height}" rx="8" fill="${fill}"/>`;
    if(o.type==='ellipse') return `<ellipse cx="${o.x+o.width/2}" cy="${o.y+o.height/2}" rx="${o.width/2}" ry="${o.height/2}" fill="${fill}"/>`;
    return `<text x="${o.x}" y="${o.y+24}" font-family="Arial,sans-serif" font-size="22" fill="${fill}">${esc(xmlText(o.text||''))}</text>`;
  }).join('\n');
  return `<svg xmlns="http://www.w3.org/2000/svg" width="${frame.width}" height="${frame.height}" viewBox="${frame.x} ${frame.y} ${frame.width} ${frame.height}"><defs><clipPath id="frame-clip"><rect x="${frame.x}" y="${frame.y}" width="${frame.width}" height="${frame.height}"/></clipPath></defs><g clip-path="url(#frame-clip)">${elements}</g></svg>`;
}
