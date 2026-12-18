import { createRequire } from 'node:module';
import { copyFileSync, mkdirSync, readFileSync, writeFileSync } from 'node:fs';
import { spawn } from 'node:child_process';
import { createInterface } from 'node:readline';
import assert from 'node:assert/strict';
import { resolve } from 'node:path';
const require = createRequire(resolve(process.env.CND_REPO || '../copeanddrag', 'package.json'));
const { JSDOM, VirtualConsole } = require('jsdom');
const wait = ms => new Promise(r=>setTimeout(r, ms));
const offline = process.argv.includes('--offline');
const live = process.argv.includes('--http');
const filtered = process.argv.includes('--filter');
const modular = process.argv.includes('--modular') || offline || live || filtered;
let model = modular ? 'examples/placement.als' : 'examples/storage.als';
const viewerCase = ['sat','trace','meta','xml'].find(name => process.argv.includes('--' + name));
if (viewerCase) {
  model = 'build/fixtures/viewer/' + {sat:'next.als', trace:'trace.als', meta:'m.xml', xml:'saved.xml'}[viewerCase];
}
if (filtered) {
  const source = readFileSync(model, 'utf8');
  const dir = 'build/fixtures/filter';
  mkdirSync(dir, { recursive: true });
  copyFileSync('examples/disks.als', dir + '/disks.als');
  model = dir + '/placement.als';
  writeFileSync(model, source.replace('{ allStored }', '{ allStored some Disk some Replica some copies }'));
}
const proc = offline ? null : spawn('java', [
  '-Dorg.slf4j.simpleLogger.defaultLogLevel=warn','-cp',
  process.env.ALLOY_CP || 'dist/Malatium.jar',
  'org.alloytools.counterfactual.Explore', model, '0', ...(live ? [] : ['--stdio'])
], { stdio: ['pipe', 'pipe', 'inherit'] });
const lines = offline ? null : createInterface({input:proc.stdout})[Symbol.asyncIterator]();
const vc = new VirtualConsole();
const errors = [];
vc.on('jsdomError', e => { if (!e.message.includes('Could not parse CSS stylesheet')) errors.push(e.message.slice(0,280)); });
vc.on('error', (...a) => errors.push(a.map(e=>e?.stack||e).join(' ').slice(0,550)));
const base = live ? (await lines.next()).value : 'http://127.0.0.1:9900/test/';
if (live) assert.match(base ?? '', /^http:\/\/127\.0\.0\.1:\d+\/[a-f0-9-]+\/$/);
const resource = async path => {
  if (!live) return readFileSync('build/web/' + path, 'utf8');
  const response = await fetch(new URL(path, base));
  assert.ok(response.ok);
  return response.text();
};
const dom = new JSDOM(offline ? readFileSync('dist/storage-demo.html', 'utf8') : await resource('index.html'), {
  url:base,runScripts:'outside-only',pretendToBeVisual:true,virtualConsole:vc
});
const {window:win} = dom;
// jsdom has no layout engine. Supply only browser measurement and observer APIs.
const doc=win.document;
doc.queryCommandSupported=()=>false;
win.matchMedia = () => ({matches:false, addListener(){}, removeListener(){},addEventListener(){},removeEventListener(){}});
win.ResizeObserver = class {observe(){} unobserve(){} disconnect(){}};
win.IntersectionObserver = win.ResizeObserver;
win.TextEncoder=TextEncoder; win.TextDecoder=TextDecoder; win.structuredClone=structuredClone;
win.HTMLCanvasElement.prototype.getContext=()=>({measureText:t=>({width:t.length*7})});
win.SVGElement.prototype.getBBox=()=>({x:0,y:0,width:100,height:36});
win.SVGElement.prototype.getComputedTextLength=()=>60;
win.SVGElement.prototype.getTotalLength=()=>90;
win.SVGElement.prototype.getPointAtLength=n=>({x:n,y:n});
win.SVGElement.prototype.getScreenCTM=()=>({inverse(){return this}});
for (const dim of ['width','height']) Object.defineProperty(win.SVGSVGElement.prototype,dim,{get:()=>({baseVal:{value:720}})});
Object.defineProperty(win.SVGSVGElement.prototype,'viewBox',{get:()=>({baseVal:{x:0,y:0,width:960,height:640}})});
Object.defineProperty(win.SVGElement.prototype,'transform',{get:()=>({baseVal:{consolidate:()=>null}})});
win.URL.createObjectURL=()=> 'blob:local';
win.fetch=async (url, opts) => {
  assert.equal(url,'./message');
  if (live) return fetch(new URL(url, base), {
    ...opts, headers: {...opts.headers, Origin: new URL(base).origin}
  });
  const sent = JSON.parse(opts.body);
  if (sent.type==='eval' || sent.payload?.onClick==='fork') {
    assert.equal(sent.type==='eval' ? sent.payload.state : sent.payload.context.state,1);
  }
  proc.stdin.write(opts.body+'\n');
  const reply = (await lines.next()).value;
  if (!reply) throw Error("Alloy stopped");
  return {ok:true,text:async()=>reply};
};
const click = label => {
  const b = [...doc.querySelectorAll('button')].find(el=>el.textContent.trim()===label);
  assert.ok(b && !b.disabled, label);
  b.click();
};
const until = async pred=>{for(let i=0;i<160;i++){if(pred())return;await wait(50);} throw Error('Timed out');};
try {
  for (const s of doc.querySelectorAll('script')) {
    const f = s.getAttribute('src');
    win.eval((f?await resource(f):s.textContent)+'\n//# sourceURL='+f);
  }
  if (viewerCase) await checkVisualization();
  else await checkCounterfactuals();
} catch (e) {
  console.log('DOM',doc.getElementById('root').textContent.replace(/\s+/g,' ').slice(0,750));
  console.error(e.stack?.slice(0,1100)); process.exitCode=1;
} finally {
  if(errors.length){console.error(errors.slice(-8));process.exitCode=1;}
  proc?.kill(); win.close();
}

async function checkVisualization() {
  const root = () => doc.querySelector('webcola-cnd-graph')?.shadowRoot;
  const nodes = () => root()?.querySelectorAll('g.node');
  await until(() => nodes()?.length);
  assert.equal(doc.querySelector('.cf-panel'), null);
  const text = () => doc.getElementById('root').textContent;
  if (viewerCase === 'sat') {
    const count = nodes().length;
    click('Next instance');
    await until(() => nodes()?.length && nodes().length !== count);
    assert.equal(nodes().length + count, 3);
    click('Next instance');
    await until(() => text().includes('No more instances'));
    assert.ok(nodes().length, 'Last instance remains visible');
  } else if (viewerCase === 'meta') {
    assert.equal(nodes().length, 2);
    assert.match(root().textContent, /Disk/);
    assert.match(root().textContent, /Replica/);
    assert.equal(root().querySelectorAll('path[data-link-id]').length, 1);
    assert.doesNotMatch(text(), /Next instance/);
  } else if (viewerCase === 'trace') {
    assert.match(text(), /Next trace/);
    assert.match(text(), /New configuration/);
    assert.match(text(), /New initial state/);
    click('Control Panel');
    click('Time');
    await until(() => doc.querySelector('[aria-label="Next State"]'));
    assert.equal(root().querySelectorAll('path[data-link-id]').length, 0);
    doc.querySelector('[aria-label="Next State"]').click();
    await until(() => root()?.querySelectorAll('path[data-link-id]').length === 1);
    click('Evaluator');
    await until(()=>doc.querySelector('input[aria-label="Expression"]'));
    const input=doc.querySelector('input[aria-label="Expression"]');
    Object.getOwnPropertyDescriptor(win.HTMLInputElement.prototype,'value').set.call(input,'some link');
    input.dispatchEvent(new win.Event('input',{bubbles:true}));
    await wait(50);
    input.form.dispatchEvent(new win.Event('submit',{bubbles:true,cancelable:true}));
    await until(()=>text().includes('true') && text().includes('State 1'));
    click('Fork here');
    await until(() => text().includes('ID: 2') || text().includes('No more results'));
  } else {
    assert.doesNotMatch(text(), /Next instance|Next trace/);
    assert.equal(nodes().length, 1);
  }
  console.log('PASS  rendered', viewerCase, model);
}

async function checkCounterfactuals() {
  await until(()=>doc.querySelector('.cf-rule'));
  assert.match(doc.getElementById('root').textContent,/placement/);
  assert.match(doc.title,/Malatium/);
  const rule = doc.querySelector('.cf-rule').textContent;
  if (modular) {
    assert.match(rule,/sig disks\/Disk/);
    assert.match(rule,/disks.als:9/);
    assert.match(rule,/lone copies/);
    assert.match(rule,/At most 1 · 2 found/);
    assert.doesNotMatch(rule,/some copies/);
    assert.match(rule,/this = disks\/Disk/);
  } else assert.match(rule,/separated/);
  assert.match(doc.getElementById('root').textContent,/Disk\$[01]/);
  await wait(500);
  const root = doc.querySelector('webcola-cnd-graph')?.shadowRoot;
  assert.ok(root, 'Cope and Drag mounted the graph');
  assert.equal(root.querySelectorAll('g.node').length, 5);
  assert.equal(root.querySelectorAll('g.node.highlighted').length, 3);
  assert.equal(root.querySelectorAll('path.highlight-underlay').length, 2);
  assert.equal(root.querySelectorAll('path[data-link-id]').length, 3);
  click('Next');
  await until(()=>doc.getElementById('root').textContent.includes('No more rule sets'));
  assert.match(doc.getElementById('root').textContent,/allStored/);
  const bindings = [...doc.querySelectorAll('button[aria-label^="Highlight binding"]')];
  const highlighted = () => root.querySelectorAll('g.node.highlighted');
  await until(() => highlighted().length === Math.max(1, bindings.length));
  assert.match(highlighted()[0].textContent,/Replica/);
  if (bindings.length > 1) {
    bindings[1].click();
    await until(() => highlighted().length === 1);
    assert.ok(highlighted()[0].textContent.includes(bindings[1].textContent.split(' = ').pop()));
    click('Show all evidence');
    await until(() => highlighted().length === bindings.length);
  }
  click('Previous');
  await until(()=>doc.querySelector('.cf-rule')?.textContent===rule);
  click('Next');
  await until(()=>doc.querySelector('.cf-rule')?.textContent.includes('allStored'));
  click('Rules');
  await until(()=>doc.querySelector('.cf-selection'));
  const boxes = doc.querySelectorAll('.cf-keep-rule input');
  assert.equal(boxes.length, filtered ? 6 : modular ? 3 : 2);
  if (filtered) {
    const input = doc.querySelector('input[type=search]');

    const search = async (text, count) => {
      const setter = Object.getOwnPropertyDescriptor(win.HTMLInputElement.prototype,'value').set;
      setter.call(input, text);
      input.dispatchEvent(new win.Event('input', { bubbles: true }));
      await until(() => doc.querySelectorAll('.cf-keep-rule').length === count);
    };
    await search('disks/Disk', 2);
    await search('disks.als:9', 1);
    doc.querySelector('.cf-keep-rule input').click();
    await search('', 6);
    assert.ok(doc.querySelectorAll('.cf-keep-rule input')[5].checked);
    await search('allStored', 1);
    doc.querySelector('.cf-keep-rule input').click();
    assert.match(doc.querySelector('.cf-controls').textContent, /2 of 6 kept/);
  } else {
    boxes[0].click(); boxes[boxes.length-1].click();
  }
  click('Find counterfactual');
  await until(()=>doc.getElementById('root').textContent.includes('No instance satisfies the selected rules'));
  assert.equal(doc.querySelectorAll('.cf-keep-rule input:checked').length,2);
  assert.equal(doc.querySelector('.cf-primary').disabled, true);
  doc.querySelector('.cf-keep-rule input:checked').click();
  await until(()=>!doc.querySelector('.cf-primary')?.disabled);
  click('Find counterfactual');
  await until(()=>doc.querySelector('.cf-rule'));
  assert.match(doc.querySelector('.cf-bar').textContent,/1 kept/);
  click('Control Panel');
  click('Explorer');
  await until(()=>doc.querySelector('[aria-current]'));
  assert.doesNotMatch(doc.getElementById('root').textContent,/Select an Available Command/);
  console.log('PASS  Cope and Drag, both witnesses, graph highlights, back and pins', model, offline ? '(offline)' : live ? '(HTTP)' : '(Java provider)');
}
