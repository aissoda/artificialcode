// Drive a private Chrome pipe. The page can neither supply JS to this process
// nor decide whether its assertions passed.
import {spawn} from 'node:child_process';
import {createHash} from 'node:crypto';
import {readFileSync, writeFileSync} from 'node:fs';
import {join} from 'node:path';
import {setTimeout as delay} from 'node:timers/promises';

const job = JSON.parse(readFileSync(0, 'utf8'));
const chrome = spawn(job.chrome, ['--headless', '--remote-debugging-pipe', '--no-first-run',
  '--disable-background-networking', '--disable-sync', '--disable-extensions', '--disable-gpu',
  '--force-color-profile=srgb', `--user-data-dir=${job.profile}`, 'about:blank'],
  {stdio: ['ignore', 'ignore', 'ignore', 'pipe', 'pipe']});
const pending = new Map();
let id = 0, buffer = '';
chrome.stdio[4].setEncoding('utf8');
chrome.stdio[4].on('data', chunk => {
  const messages = (buffer + chunk).split('\0');
  buffer = messages.pop();
  for (const msg of messages) {
    const reply = JSON.parse(msg);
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
  const call = (method, params) => send(method, params, sessionId);
  const evaluate = async (fn, arg) => {
    const response = await call('Runtime.evaluate', {
      expression:`(${fn})(${JSON.stringify(arg)})`, awaitPromise:true, returnByValue:true});
    if (response.exceptionDetails) throw new Defect(response.exceptionDetails.exception?.description || 'Page error');
    return response.result.value;
  };
  return {call, evaluate, close: () => send('Target.disposeBrowserContext', {browserContextId})};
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
  const selector = step.click || step.fill || step.visible || step.hidden;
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

async function interact(call, evaluate, step) {
  if (step.press) {
    const key = step.press;
    const code = {Enter:13, Escape:27, Tab:9, Space:32, ArrowDown:40, ArrowUp:38}[key];
    if (!code) throw new Defect(`Unsupported key ${key}`);
    for (const type of ['keyDown','keyUp'])
      await call('Input.dispatchKeyEvent', {type, key:key==='Space'?' ':key, code:key, windowsVirtualKeyCode:code,
        ...(key==='Enter' && type==='keyDown' ? {text:'\r'} : {})});
    return;
  }
  const point = await until(() => evaluate(element, step), `Failed ${JSON.stringify(step)}`);
  if (step.fill) await call('Input.insertText', {text:step.value});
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
    if (flow) for (const step of flow.steps) await interact(call,evaluate,step);
    const height = await evaluate(settle);
    if (height > 16000) throw new Defect('Split pages taller than 16000px');
    if (!flow) {
      result.height = height;
      result.regions = await evaluate(p => {
        const actions = p.flows.flatMap(f => f.steps.map(s => s.click || s.fill).filter(Boolean));
        for (const el of document.querySelectorAll('button:enabled,a[href],input:enabled:not([type=hidden]),[role=button]'))
          if (el.checkVisibility() && !actions.some(s => document.querySelector(s) === el))
            throw Error(`Missing journey for ${el.id || el.textContent.slice(0,50) || el.tagName}`);
        return Object.keys(p.regions).map(selector => {
          const el = document.querySelector(selector);
          if (!el?.checkVisibility()) throw Error(`Missing region ${selector}`);
          const r = el.getBoundingClientRect();
          return [r.x + scrollX,r.y + scrollY,r.width,r.height].map(Math.round);
        });
      }, {...page,flows});
    }
    const {data} = await call('Page.captureScreenshot',{format:'png',captureBeyondViewport:true,
      clip:{x:0,y:0,width,height,scale:1}});
    const png = Buffer.from(data,'base64');
    const file = `${page.id}-${width}-${n}.png`;
    writeFileSync(join(job.target,file),png);
    result.states.push({name:flow?.name || 'initial',file,sha256:createHash('sha256').update(png).digest('hex')});
    await close();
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
  return {browser,pages};
}
try {
  console.log(JSON.stringify(await (job.documents ? printDocs() : capture())));
} finally {
  await send('Browser.close').catch(() => chrome.kill());
}
