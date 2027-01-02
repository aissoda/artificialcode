// Drive a private Chrome pipe. The page can neither supply JS to this process
// nor decide whether its assertions passed.
import {spawn} from 'node:child_process';
import {createHash} from 'node:crypto';
import {readFileSync, writeFileSync} from 'node:fs';
import {join} from 'node:path';
import {setTimeout as delay} from 'node:timers/promises';

const job = JSON.parse(readFileSync(0, 'utf8'));
// The static server rejects proxy requests and never forwards them. This also
// covers new targets before CDP can attach. Only the preview origin goes direct.
const local = job.url && new URL(job.url).origin;
const chrome = spawn(job.chrome, ['--headless', '--remote-debugging-pipe', '--no-first-run',
  '--disable-background-networking', '--disable-sync', '--disable-extensions', '--disable-gpu',
  ...(local ? [`--proxy-server=${local}`, `--proxy-bypass-list=<-loopback>;${local}`] : []),
  '--force-color-profile=srgb', `--user-data-dir=${job.profile}`, 'about:blank'],
  {stdio: ['ignore', 'ignore', 'ignore', 'pipe', 'pipe']});
const pending = new Map();
const listeners = new Map();
let id = 0, buffer = '';
chrome.stdio[4].setEncoding('utf8');
chrome.stdio[4].on('data', chunk => {
  const messages = (buffer + chunk).split('\0');
  buffer = messages.pop();
  for (const msg of messages) {
    const reply = JSON.parse(msg);
    if (reply.method) {
      listeners.get(reply.sessionId)?.(reply);
      continue;
    }
    pending.get(reply.id)?.(reply);
    pending.delete(reply.id);
  }
});
function send(method, params = {}, sessionId) {
  return new Promise((resolve, reject) => {
    const key = ++id;
    const timer = setTimeout(() => reject(Error(`Timeout ${method}`)), 15000);
    pending.set(key, ({result, error}) => {
      clearTimeout(timer);
      error ? reject(Error(error.message)) : resolve(result);
    });
    chrome.stdio[3].write(JSON.stringify({id:key, method, params, sessionId}) + '\0');
  });
}

class Defect extends Error {}
async function tab() {
  const {browserContextId} = await send('Target.createBrowserContext');
  const {targetId} = await send('Target.createTarget', {url:'about:blank', browserContextId});
  const {sessionId} = await send('Target.attachToTarget', {targetId, flatten:true});
  let failure;
  const call = async (method, params) => {
    if (failure) throw failure;
    try {
      const result = await send(method, params, sessionId);
      if (failure) throw failure;
      return result;
    } catch (e) {
      throw failure || e;
    }
  };
  if (local) {
    listeners.set(sessionId, ({method,params}) => {
      if (method === 'Page.windowOpen') failure = new Defect('Unexpected popup in preview');
      if (method === 'Page.frameNavigated' && !params.frame.url.startsWith(job.url))
        failure = new Defect('Navigation outside the local preview');
      if (method !== 'Fetch.requestPaused') return;
      const {requestId,request} = params;
      const allowed = request.url.startsWith(job.url);
      if (!allowed) failure = new Defect('Navigation outside the local preview');
      const action = allowed ? send('Fetch.continueRequest', {requestId}, sessionId)
        : send('Fetch.failRequest', {requestId,errorReason:'BlockedByClient'}, sessionId);
      action.catch(e => { failure ??= e; });
    });
    await call('Page.enable');
    await call('Fetch.enable', {patterns:[{resourceType:'Document',requestStage:'Request'}]});
    await call('Page.addScriptToEvaluateOnNewDocument', {
      source:'window.open = () => { window.__herdrPopup = true; return null; };'
    });
  }
  const evaluate = async (fn, arg) => {
    const response = await call('Runtime.evaluate', {
      expression:`(${fn})(${JSON.stringify(arg)})`, awaitPromise:true, returnByValue:true});
    if (response.exceptionDetails) throw new Defect(response.exceptionDetails.exception?.description || 'Page error');
    return response.result.value;
  };
  return {call, evaluate, close: async () => {
    await send('Target.disposeBrowserContext', {browserContextId});
    listeners.delete(sessionId);
    if (failure) throw failure;
  }};
}

async function printDocs() {
  const {call, evaluate, close} = await tab();
  for (const [name, source] of Object.entries(job.documents)) {
    await evaluate(html => { document.open(); document.write(html); document.close(); }, source);
    const {data} = await call('Page.printToPDF', {preferCSSPageSize:true, printBackground:true});
    writeFileSync(join(job.target, name), Buffer.from(data, 'base64'));
  }
  await close();
  return {};
}

async function until(test, problem) {
  const end = Date.now() + 3000;
  do {
    const value = await test();
    if (value) return value;
    await delay(45);
  } while (Date.now() < end);
  throw new Defect(problem);
}

function element(step) {
  const selector = step.click || step.fill || step.select || step.visible || step.hidden;
  const node = document.querySelector(selector);
  const shown = node && node.checkVisibility({opacityProperty:true, visibilityProperty:true})
    && node.getBoundingClientRect().width && node.getBoundingClientRect().height;
  if (step.hidden) return !shown;
  if (!shown) return false;
  if (step.visible) return !step.text || node.innerText?.includes(step.text);
  node.scrollIntoView({block:'center', behavior:'instant'});
  const r = node.getBoundingClientRect(), x = r.x + r.width/2, y = r.y + r.height/2;
  if (node.disabled || !node.contains(document.elementFromPoint(x, y))) return false;
  if (step.fill) { node.focus(); node.select?.(); }
  return {x,y};
}

// Match controls across fresh instances of the same page. A selector in an
// unrelated journey is insufficient: the control must actually be exercised.
function inventory({prefix,step}) {
  if (!location.href.startsWith(prefix)) throw Error('Navigation outside the local preview');
  if (window.__herdrPopup) throw Error('Unexpected popup in preview');
  const selector = step.click || step.fill || step.select;
  const target = selector ? document.querySelector(selector)
    : step.press && step.press !== 'Tab' ? document.activeElement : null;
  const controls = [];
  const roles = ['button','link','checkbox','radio','switch','tab','combobox','listbox',
    'menuitem','menuitemcheckbox','menuitemradio','slider','spinbutton','textbox','searchbox'];
  const query = ['button','a[href]','input:not([type=hidden])','select','textarea','summary',
    '[contenteditable]:not([contenteditable=false])','[onclick]',...roles.map(r => `[role="${r}"]`)];
  for (const el of document.querySelectorAll(query.join(','))) {
    if (el.matches(':disabled') || el.closest('[inert],[aria-disabled=true]') ||
        !el.checkVisibility({opacityProperty:true,visibilityProperty:true})) continue;
    if (el.matches('a[href]') && (!el.href.startsWith(prefix) || (el.target && el.target !== '_self')))
      throw Error('Link opens a popup or goes outside the local preview');
    const path = [];
    for (let p = el; p && !p.id; p = p.parentElement)
      path.push(`${p.tagName}:${[...p.parentNode.children].indexOf(p)}`);
    const key = el.id || `${el.closest('[id]')?.id || ''}/${path.reverse().join('/')}`;
    const name = el.id || el.getAttribute('aria-label') || el.innerText?.slice(0,50) || el.tagName;
    controls.push({key,name,used:!!target && (el.contains(target) || target.control === el)});
  }
  return {route:location.href.slice(prefix.length), controls};
}

const offered = new Map(), exercised = new Set();
async function observe(evaluate, width, step = {}) {
  const {route,controls} = await evaluate(inventory, {prefix:job.url,step});
  // A link can land on another approved page. Its own journeys run with
  // that milestone and the final check always includes the entire site.
  if (job.deferred?.includes(route)) return;
  for (const {key,name,used} of controls) {
    const id = JSON.stringify([width,route,key]);
    offered.set(id, `${name} on ${route} at ${width}px`);
    if (used) exercised.add(id);
  }
}

async function interact(call, evaluate, step, width) {
  if (step.press) {
    await observe(evaluate, width, step);
    const key = step.press;
    const code = {Enter:13, Escape:27, Tab:9, Space:32, ArrowDown:40, ArrowUp:38}[key];
    if (!code) throw new Defect(`Unsupported key ${key}`);
    for (const type of ['keyDown','keyUp'])
      await call('Input.dispatchKeyEvent', {type, key:key==='Space'?' ':key, code:key, windowsVirtualKeyCode:code,
        ...(key==='Enter' && type==='keyDown' ? {text:'\r'} : {})});
    return;
  }
  const point = await until(() => evaluate(element, step), `Failed ${JSON.stringify(step)}`);
  await observe(evaluate, width, step);
  if (step.fill) await call('Input.insertText', {text:step.value});
  if (step.select) await evaluate(({select,value}) => {
    const el = document.querySelector(select);
    if (!(el instanceof HTMLSelectElement) ||
        ![...el.options].some(o => !o.matches(':disabled') && o.value === value))
      throw Error(`Unavailable option for ${select}`);
    el.value = value;
    for (const type of ['input','change']) el.dispatchEvent(new Event(type, {bubbles:true}));
  }, step);
  if (step.click) {
    for (const type of ['mousePressed','mouseReleased'])
      await call('Input.dispatchMouseEvent', {type, ...point, button:'left', clickCount:1});
  }
}

async function settle() {
  await document.fonts.ready;
  await Promise.all([...document.images].map(i => i.decode()));
  await new Promise(r => requestAnimationFrame(() => requestAnimationFrame(r)));
  for (const animation of document.getAnimations()) {
    if (animation.effect?.getComputedTiming().endTime === Infinity) {
      animation.pause(); animation.currentTime = 0;
    } else animation.finish();
  }
  await new Promise(r => requestAnimationFrame(() => requestAnimationFrame(r)));
  if (document.documentElement.scrollWidth > innerWidth + 1) throw Error('Horizontal overflow');
  return Math.max(document.documentElement.scrollHeight, innerHeight);
}

// Decode both PNGs in a fresh, empty tab, independent of the tested page.
async function comparePixels({before, after, critical}) {
  async function decode(data) {
    const img = new Image();
    img.src = 'data:image/png;base64,' + data;
    await img.decode();
    const canvas = document.createElement('canvas');
    canvas.width = img.width; canvas.height = img.height;
    const ctx = canvas.getContext('2d');
    ctx.drawImage(img,0,0);
    return ctx.getImageData(0,0,img.width,img.height);
  }
  const a = await decode(before), b = await decode(after);
  if (a.width !== b.width || a.height !== b.height) return false;
  let changed = 0;
  for (let i=0;i<a.data.length;i+=4) {
    const delta = Math.max(...[0,1,2,3].map(k => Math.abs(a.data[i+k]-b.data[i+k])));
    if (!delta) continue;
    const x = (i/4)%a.width, y = Math.floor(i/4/a.width);
    if (critical.some(([l,t,w,h]) => x>=l && x<l+w && y>=t && y<t+h)) return false;
    if (delta>8 && ++changed > a.width*a.height*0.0001) return false;
  }
  return true;
}

async function inspect(page, width) {
  const result = {id:page.id, width, states:[]};
  const flows = page.flows.filter(f => !f.widths || f.widths.includes(width));
  for (const [n,flow] of [null,...flows].entries()) {
    const {call,evaluate,close} = await tab();
    await call('Emulation.setDeviceMetricsOverride', {width,height:900,deviceScaleFactor:1,mobile:false});
    await call('Page.navigate', {url:job.url + page.path});
    await until(() => evaluate(prefix => location.href.startsWith(prefix) && document.readyState === 'complete',
      job.url), `Cannot load ${page.path}`);
    await evaluate(() => { const style = document.createElement('style');
      style.textContent = '* {caret-color:transparent!important}'; document.head.append(style); });
    if (flow) for (const step of flow.steps) await interact(call,evaluate,step,width);
    const height = await evaluate(settle);
    if (job.tokens) await evaluate(tokens => {
      const style = getComputedStyle(document.documentElement);
      for (const [key,value] of Object.entries(tokens))
        if (style.getPropertyValue(key).trim() !== value.trim()) throw Error(`Design token mismatch: ${key}`);
      for (const el of document.querySelectorAll('button,input:not([type=hidden]),select,textarea,a[href]')) {
        if (!el.checkVisibility()) continue;
        if (!(el.innerText?.trim() || el.labels?.length || el.getAttribute('aria-label') ||
              el.getAttribute('aria-labelledby') || el.querySelector('img[alt]') ||
              (['submit','button','reset'].includes(el.type) && el.value)))
          throw Error(`Missing accessible label: ${el.id || el.tagName}`);
      }
    },job.tokens);
    await observe(evaluate, width);
    if (height > 16000) throw new Defect('Split pages taller than 16000px');
    if (!flow) {
      result.height = height;
      result.regions = await evaluate(p => {
        return Object.keys(p.regions).map(selector => {
          const el = document.querySelector(selector);
          if (!el?.checkVisibility()) throw Error(`Missing region ${selector}`);
          const r = el.getBoundingClientRect();
          return [r.x + scrollX,r.y + scrollY,r.width,r.height].map(Math.round);
        });
      }, page);
    }
    const {data} = await call('Page.captureScreenshot',{format:'png',captureBeyondViewport:true,
      clip:{x:0,y:0,width,height,scale:1}});
    const png = Buffer.from(data,'base64');
    const file = `${page.id}-${width}-${n}.png`;
    writeFileSync(join(job.target,file),png);
    result.states.push({name:flow?.name || 'initial',file,sha256:createHash('sha256').update(png).digest('hex')});
    await close();
    const prior = job.baselines?.[file];
    if (prior && prior.sha256 !== result.states.at(-1).sha256) {
      const blank = await tab();
      const same = await blank.evaluate(comparePixels, {
        before: readFileSync(prior.path).toString('base64'), after:data, critical: prior.critical
      });
      await blank.close();
      if (!same) throw new Defect(`visual mismatch: ${file}`);
    }
  }
  return result;
}

async function capture() {
  const browser = (await send('Browser.getVersion')).product;
  const pages = [];
  for (const page of job.pages) for (const width of job.widths) {
    try { pages.push(await inspect(page,width)); }
    catch (e) {
      if (e instanceof Defect) return {failure:`${page.id} ${width}px: ${e.message.slice(0,400)}`};
      throw e;
    }
  }
  // Only compare after every flow: a later journey may use an earlier control.
  const missing = [];
  for (const [key,label] of offered)
    if (!exercised.has(key)) missing.push(label);
  if (!job.sample && missing.length) return {failure:`Missing journey for ${missing.join('; ')}`};
  return {browser,pages};
}
try {
  console.log(JSON.stringify(await (job.documents ? printDocs() : capture())));
} finally {
  await send('Browser.close').catch(() => chrome.kill());
}
