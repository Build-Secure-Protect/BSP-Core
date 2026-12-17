#!/usr/bin/env python3
"""Writes tools/preview/rift_chest_final.html: the Rift Chest as the game draws it, from the mod's own files (no third-party dependencies).

  python3 tools/gen_rift_chest_preview.py

The page reads nothing at run time: the block, lid, port and item models (src/main/resources/assets/bsp_core/models) and their textures
are copied into it, and the parts RiftChestRenderer draws (team lights, the lit seam, the latch's eye, the Dimensional Core and its motes,
the ports' status strips, the glow inside while open) are drawn with RiftChestRenderer's own numbers. Keep RENDERER in step with it.
Run tools/gen_rift_chest_assets.py first; rerun this after any change to the models, textures or renderer.
"""
import base64
import json
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
ASSETS = ROOT / "src/main/resources/assets/bsp_core"
OUT = ROOT / "tools/preview/rift_chest_final.html"

MODELS = {"body": "block/rift_chest", "lid": "block/rift_chest_lid", "port_item": "block/rift_chest_port_item",
          "port_fluid": "block/rift_chest_port_fluid", "item": "item/rift_chest"}
ICONS = ["dimensional_core", "teleport_core", "rift_slot_upgrade_1", "rift_slot_upgrade_2", "rift_slot_upgrade_3", "rift_tank_upgrade_1",
         "rift_tank_upgrade_2", "rift_tank_upgrade_3", "rift_capacity_upgrade_1", "rift_capacity_upgrade_2", "rift_capacity_upgrade_3",
         "rift_item_adapter", "rift_fluid_adapter"]

# RiftChestRenderer's numbers (model pixels, the chest facing north)
RENDERER = {"lightX": [10.5, 8, 5.5], "lightCY": 4.6, "lightZ": 0.5, "seam": [1.5, 10.05, 14.5, 10.35, 0.8],
            "eye": [7.6, 8.3, 8.4, 9.7, -0.05], "coreY": 17.8, "bob": 0.15, "coreHalf": 1.3, "moteR": 2.4, "moteHalf": 0.25, "portCY": 4.8,
            "strip": [4.5, -3.95, 11.5, -3.55, 0.45],
            "TEAL": "#19D3B0", "TEAL_HI": "#8CFFE6", "SEAM": "#0B8F78", "AMBER": "#F2B544", "OFF": "#0B2A26", "MOTE": "#B49CE6",
            "TAKING": "#58F29A", "REFUSING": "#E0473A", "INSIDE": "#19D3B0"}


def b64(path):
    return "data:image/png;base64," + base64.b64encode(path.read_bytes()).decode()


def main():
    models, textures = {}, {}
    for key, name in MODELS.items():
        m = json.loads((ASSETS / f"models/{name}.json").read_text())
        models[key] = {"textures": m["textures"], "elements": m["elements"], "display": m.get("display")}
        for ref in m["textures"].values():
            if not ref.startswith("#"):
                tex = ref.split(":")[1]
                textures[ref] = b64(ASSETS / f"textures/{tex}.png")
    for extra in ("block/rift_chest_core", "block/rift_chest_white"):
        textures["bsp_core:" + extra] = b64(ASSETS / f"textures/{extra}.png")
    icons = [[i, b64(ASSETS / f"textures/item/{i}.png")] for i in ICONS]
    lang = json.loads((ASSETS / "lang/en_us.json").read_text())
    names = {i: lang.get(f"item.bsp_core.{i}", i) for i in ICONS}
    data = json.dumps({"models": models, "textures": textures, "icons": icons, "names": names, "R": RENDERER}, separators=(",", ":"))
    OUT.write_text(PAGE.replace("/*DATA*/", data))
    print("wrote", OUT.relative_to(ROOT), f"({OUT.stat().st_size // 1024} KB)")


PAGE = r"""<!DOCTYPE html>
<html lang="en">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<title>Rift Chest, Final Looks</title>
<meta name="claude:search" content="The BSP-Core Rift Chest as the game draws it, built from the mod's own model and texture files: the Core Panel chest with its glass dome and turning Dimensional Core, the Coupling Socket item and fluid ports, the team lights, the inventory icon and the upgrade icons.">
<link rel="stylesheet" href="https://fonts.googleapis.com/css2?family=IBM+Plex+Sans:wght@400;500;600&family=Oswald:wght@500;600&display=swap">
<style>
:root{ --bg:#eef0ee; --panel:#ffffff; --line:#d3d8d4; --fg:#191c1f; --muted:#5c6470; --acc:#0b8f78;
  --display:"Oswald",system-ui,sans-serif; --body:"IBM Plex Sans",system-ui,-apple-system,"Segoe UI",sans-serif; color-scheme:light; }
@media (prefers-color-scheme: dark){ :root:not([data-theme="light"]){ --bg:#0f1214; --panel:#171b1f; --line:#2a3036; --fg:#e7eaee; --muted:#9aa4b0; --acc:#19d3b0; color-scheme:dark; } }
:root[data-theme="dark"]{ --bg:#0f1214; --panel:#171b1f; --line:#2a3036; --fg:#e7eaee; --muted:#9aa4b0; --acc:#19d3b0; color-scheme:dark; }
*{ box-sizing:border-box; min-width:0; }
body{ background:var(--bg); color:var(--fg); font-family:var(--body); margin:0; font-size:15px; line-height:1.5; overflow-x:clip; }
.wrap{ max-width:1200px; margin:0 auto; padding:28px 16px 56px; display:flex; flex-direction:column; gap:30px; }
h1{ font-family:var(--display); font-size:clamp(26px,4vw,40px); line-height:1.05; margin:0; letter-spacing:.02em; }
h2{ font-family:var(--display); font-size:21px; margin:0; color:var(--acc); letter-spacing:.02em; }
h3{ font-family:var(--display); font-size:16px; margin:0; letter-spacing:.03em; }
.lede{ color:var(--muted); margin:0; max-width:80ch; }
.lede b{ color:var(--fg); }
section{ display:flex; flex-direction:column; gap:14px; }
.card{ background:var(--panel); border:1px solid var(--line); border-radius:6px; padding:14px; display:flex; flex-direction:column; gap:10px; }
.card.ctl{ flex-direction:row; }
.card p{ margin:0; font-size:14px; color:var(--muted); }
.grid2{ display:grid; grid-template-columns:repeat(auto-fit,minmax(min(100%,420px),1fr)); gap:14px; }
.view{ width:100%; aspect-ratio:1/1; background:radial-gradient(ellipse at 50% 70%,#2a3034 0%,#0b0d0f 75%); cursor:grab; touch-action:none; border-radius:4px; overflow:hidden; }
.view canvas{ display:block; width:100%!important; height:100%!important; }
.ctl{ display:flex; flex-wrap:wrap; gap:10px 20px; align-items:center; font-size:14px; }
.ctl label{ display:flex; gap:8px; align-items:center; cursor:pointer; min-height:32px; }
input:focus-visible{ outline:2px solid var(--acc); outline-offset:2px; }
.stripe{ height:6px; border-radius:2px; width:220px; background:repeating-linear-gradient(135deg,#19d3b0 0 14px,#6b4fa3 14px 28px); }
.icons{ display:flex; flex-wrap:wrap; gap:14px; }
.icon{ display:flex; flex-direction:column; align-items:center; gap:4px; width:104px; text-align:center; font-size:12px; color:var(--muted); }
.icon canvas, .slot canvas{ image-rendering:pixelated; background:#8b8b8b; border:2px solid; border-color:#373737 #fff #fff #373737; }
.slots{ display:flex; gap:18px; align-items:flex-end; flex-wrap:wrap; }
.slot{ display:flex; flex-direction:column; align-items:center; gap:4px; font-size:12px; color:var(--muted); }
ul.notes{ margin:0; padding-left:20px; color:var(--muted); font-size:14px; display:flex; flex-direction:column; gap:4px; }
ul.notes b{ color:var(--fg); }
</style>
</head>
<body>
<div class="wrap">
<header style="display:flex;flex-direction:column;gap:12px">
<div class="stripe"></div>
<h1>Rift Chest, final looks</h1>
<p class="lede">The <b>Core Panel</b> chest and the <b>Coupling Socket</b> ports as the game draws them. Every view is built from the mod's own model and texture files; the parts that glow or move use the renderer's own numbers. Only the <b>Illyrium parts glow</b>: the seam, the latch's eye, the team lights, the ring under the dome, the core and the rift inside while the lid is up. The port strips are status lamps.</p>
</header>
<div class="card ctl">
<label><input type="checkbox" id="open"> Lid open</label>
<label><input type="checkbox" id="night"> Night (dark room)</label>
<label><input type="checkbox" id="refused"> Ports refusing</label>
<label><input type="checkbox" id="queued" checked> Items queued (right light blinks)</label>
<label><input type="checkbox" id="inuse"> Store open on a server (middle light)</label>
</div>
<section>
<h2>1. The chest</h2>
<div class="grid2" id="chests"></div>
</section>
<section>
<h2>2. In the inventory</h2>
<div class="card"><div class="slots" id="slots"></div>
<p>The chest item at the game's own inventory angle and size (one slot is 16 pixels, drawn here 4 and 2 times larger), and the upgrade and adapter icons beside it.</p>
<div class="icons" id="icons"></div></div>
</section>
<section>
<h2>3. What to look for in game</h2>
<div class="card"><ul class="notes" id="notes">
<li><b>Light:</b> the body takes the block's own light; the lid, ports and dome take the brighter of the light above, in front and beside each port, so a chest against a wall or under a slab is not black.</li>
<li><b>Glow:</b> the Illyrium parts stay lit in a dark room; everything else darkens with the room.</li>
<li><b>Ports</b> sit on the left, right, back and bottom; the top keeps the dome and the front keeps the latch and lights.</li>
</ul></div>
</section>
</div>
<script src="https://cdnjs.cloudflare.com/ajax/libs/three.js/r128/three.min.js"></script>
<script>
const D=/*DATA*/;
const R=D.R, $=id=>document.getElementById(id);
const reduce=typeof matchMedia==="function"&&matchMedia('(prefers-reduced-motion: reduce)').matches;
const state={open:false,night:false,refused:false,queued:true,inuse:false};
for(const k of Object.keys(state)){ const e=$(k); if(e){ e.checked=state[k]; e.addEventListener('change',()=>state[k]=e.checked); } }
const HAS3D=typeof THREE!=="undefined";
const SH={up:1,down:.5,north:.8,south:.8,east:.6,west:.6};

// ---------------------------------------------------------------- textures and Minecraft block models
const texCache={};
function tex(ref){ if(texCache[ref]) return texCache[ref]; const img=new Image(); const t=new THREE.Texture(img); img.onload=()=>t.needsUpdate=true; img.src=D.textures[ref];
  t.magFilter=t.minFilter=THREE.NearestFilter; t.generateMipmaps=false; return texCache[ref]=t; }
const mats=[];
function mat(ref,glow){ const m=new THREE.MeshBasicMaterial({map:tex(ref),vertexColors:true,alphaTest:.5,side:THREE.DoubleSide}); m.userData.glow=!!glow; mats.push(m); return m; }
function colMat(hex,glow){ const m=new THREE.MeshBasicMaterial({color:new THREE.Color(hex),side:THREE.DoubleSide}); m.userData.glow=!!glow; m.userData.base=new THREE.Color(hex); mats.push(m); return m; }
function resolve(model,key){ let r=model.textures[key]; while(r&&r.startsWith('#')) r=model.textures[r.slice(1)]; return r; }
function autoUV(f,a,b){ const [x1,y1,z1]=a,[x2,y2,z2]=b; return {down:[x1,16-z2,x2,16-z1],up:[x1,z1,x2,z2],north:[16-x2,16-y2,16-x1,16-y1],
  south:[x1,16-y2,x2,16-y1],west:[z1,16-y2,z2,16-y1],east:[16-z2,16-y2,16-z1,16-y1]}[f]; }
function corners(f,a,b){ const [x1,y1,z1]=a,[x2,y2,z2]=b; return {
  north:[[x2,y2,z1],[x1,y2,z1],[x1,y1,z1],[x2,y1,z1]], south:[[x1,y2,z2],[x2,y2,z2],[x2,y1,z2],[x1,y1,z2]],
  west:[[x1,y2,z1],[x1,y2,z2],[x1,y1,z2],[x1,y1,z1]], east:[[x2,y2,z2],[x2,y2,z1],[x2,y1,z1],[x2,y1,z2]],
  up:[[x1,y2,z1],[x2,y2,z1],[x2,y2,z2],[x1,y2,z2]], down:[[x1,y1,z2],[x2,y1,z2],[x2,y1,z1],[x1,y1,z1]]}[f]; }
// MC's face normals, so a rotated element keeps the shade of the direction it faces most
const NORM={up:[0,1,0],down:[0,-1,0],north:[0,0,-1],south:[0,0,1],east:[1,0,0],west:[-1,0,0]};
function shadeOf(n){ const ax=Math.abs(n.x),ay=Math.abs(n.y),az=Math.abs(n.z); return ay>=ax&&ay>=az?(n.y>0?1:.5):az>=ax?.8:.6; }
function buildModel(model){ const buckets={}, V=THREE.Vector3;
  for(const e of model.elements){ let rot=null;
    if(e.rotation){ const a=e.rotation.axis, ang=e.rotation.angle*Math.PI/180; rot={ax:new V(a==='x'?1:0,a==='y'?1:0,a==='z'?1:0),ang,o:new V(...e.rotation.origin.map(Number)),a};
      if(e.rotation.rescale){ const s=1/Math.cos(Math.abs(ang)); rot.scale=new V(a==='x'?1:s,a==='y'?1:s,a==='z'?1:s); } }
    for(const [fn,fc] of Object.entries(e.faces)){ const ref=resolve(model,fc.texture.slice(1)); const b=buckets[ref]||(buckets[ref]={ref,pos:[],uv:[],col:[],idx:[]});
      const cs=corners(fn,e.from,e.to).map(p=>{ const v=new V(...p); if(rot){ v.sub(rot.o); if(rot.scale) v.multiply(rot.scale); v.applyAxisAngle(rot.ax,rot.ang).add(rot.o); } return v; });
      const n=new V(...NORM[fn]); if(rot) n.applyAxisAngle(rot.ax,rot.ang);
      let [u1,v1,u2,v2]=fc.uv||autoUV(fn,e.from,e.to); let uvs=[[u1,v1],[u2,v1],[u2,v2],[u1,v2]];
      const r=(fc.rotation||0)/90; for(let i=0;i<r;i++) uvs=[uvs[3],uvs[0],uvs[1],uvs[2]];
      const s=fc.shade===false?1:shadeOf(n), k=b.pos.length/3;
      cs.forEach((v,i)=>{ b.pos.push(v.x,v.y,v.z); b.uv.push(uvs[i][0]/16,1-uvs[i][1]/16); b.col.push(s,s,s); });
      b.idx.push(k,k+3,k+2,k,k+2,k+1); } }
  const g=new THREE.Group();
  for(const b of Object.values(buckets)){ const geo=new THREE.BufferGeometry(); geo.setAttribute('position',new THREE.Float32BufferAttribute(b.pos,3));
    geo.setAttribute('uv',new THREE.Float32BufferAttribute(b.uv,2)); geo.setAttribute('color',new THREE.Float32BufferAttribute(b.col,3)); geo.setIndex(b.idx);
    g.add(new THREE.Mesh(geo,mat(b.ref,false))); }
  return g; }
function setCol(m,hex,off){ m.userData.base.set(hex); m.userData.off=!!off; }
function quad(g,x0,y0,x1,y1,z,m){ const geo=new THREE.PlaneGeometry(x1-x0,y1-y0); const q=new THREE.Mesh(geo,m); q.position.set((x0+x1)/2,(y0+y1)/2,z); g.add(q); return q; }
function flat(g,x0,z0,x1,z1,y,m){ const q=new THREE.Mesh(new THREE.PlaneGeometry(x1-x0,z1-z0),m); q.rotation.x=-Math.PI/2; q.position.set((x0+x1)/2,y,(z0+z1)/2); g.add(q); return q; }
function cube(g,half,m){ const c=new THREE.Mesh(new THREE.BoxGeometry(half*2,half*2,half*2),m); g.add(c); return c; }

// ---------------------------------------------------------------- one chest, as RiftChestRenderer draws it
// ports: {west:'item', east:'fluid', ...}; the chest faces north (-z)
function chest(g,ports,always){
  g.add(buildModel(D.models.body));
  const strips=[], lights=[];
  for(const [face,kind] of Object.entries(ports)){ const p=new THREE.Group(); g.add(p);
    if(face==='down') p.position.set(0,-0.6,-3.2);
    const piv=new THREE.Group(); piv.position.set(8,8,8); p.add(piv); const inner=new THREE.Group(); inner.position.set(-8,-8,-8); piv.add(inner);
    piv.rotation.set(face==='down'?-Math.PI/2:0,{south:Math.PI,west:Math.PI/2,east:-Math.PI/2}[face]||0,0); // as the renderer: YP 180 / 90 / -90, XP -90
    inner.add(buildModel(D.models['port_'+kind]));
    const s=R.strip; const m=colMat(R.TAKING,true); quad(inner,s[0],R.portCY+s[1],s[2],R.portCY+s[3],s[4]-0.01,m); strips.push(m);
    pipe(inner,kind); }
  if(!ports.north) R.lightX.forEach((x,i)=>{ const m=colMat(R.OFF,true); quad(g,x-.55,R.lightCY-.35,x+.55,R.lightCY+.35,R.lightZ-0.01,m); quad(g,x-.35,R.lightCY-.55,x+.35,R.lightCY+.55,R.lightZ-0.02,m); lights.push(m); });
  // while the lid is up the rift glows across the dark inside (as the renderer)
  const ins=new THREE.Group(); g.add(ins);
  flat(ins,4,7,12,9,10.06,colMat(R.SEAM,true)); flat(ins,3,7.6,13,8.4,10.08,colMat(R.TEAL_HI,true));
  const hinge=new THREE.Group(); hinge.position.set(0,10,15); g.add(hinge); const lid=new THREE.Group(); lid.position.set(0,-10,-15); hinge.add(lid);
  lid.add(buildModel(D.models.lid));
  const sm=colMat(R.SEAM,true), se=R.seam; const seam=quad(lid,se[0],se[1],se[2],se[3],se[4]-0.01,sm);
  const em=colMat(R.TEAL,true), ey=R.eye; quad(lid,ey[0],ey[1],ey[2],ey[3],ey[4]-0.01,em);
  const rm=colMat(R.SEAM,true); flat(lid,4.8,6,11.2,10,15.96,rm); flat(lid,6,4.8,10,11.2,15.97,rm); // the Illyrium ring on the dome's base
  const coreG=new THREE.Group(); lid.add(coreG); const spinner=new THREE.Group(); coreG.add(spinner); const tilt=new THREE.Group(); tilt.rotation.x=20*Math.PI/180; spinner.add(tilt);
  const cm=new THREE.MeshBasicMaterial({map:tex('bsp_core:block/rift_chest_core'),alphaTest:.5}); cm.userData.glow=true; mats.push(cm); cube(tilt,R.coreHalf,cm);
  const ringG=new THREE.Group(); lid.add(ringG); ringG.rotation.x=25*Math.PI/180; const motes=[]; const mm=colMat(R.MOTE,true);
  for(let i=0;i<10;i++){ const c=cube(ringG,R.moteHalf,mm); motes.push(c); }
  let open=0;
  return t=>{ const target=always||state.open?1:0; open+= (target-open)*0.12; if(Math.abs(target-open)<0.002) open=target;
    let o=1-open; o=1-o*o*o; hinge.rotation.x=o*Math.PI/2;
    seam.visible=o<0.01; ins.visible=o>0.01; setCol(em,o>0.01?R.TEAL_HI:R.TEAL); setCol(rm,o>0.01?R.TEAL_HI:R.SEAM);
    const spin=reduce?0.6:t*0.8, bob=reduce?0:Math.sin(t*1.4)*R.bob;
    coreG.position.set(8,R.coreY+bob,8); spinner.rotation.y=spin; ringG.position.set(8,R.coreY+bob,8);
    motes.forEach((c,i)=>{ const a=spin*1.3+i*Math.PI*2/10; c.position.set(Math.cos(a)*R.moteR,0,Math.sin(a)*R.moteR); });
    strips.forEach(m=>setCol(m,state.refused?R.REFUSING:R.TAKING));
    const blink=(t%1)<0.5; const cols=[R.TEAL,state.inuse?R.AMBER:R.OFF,state.queued&&blink?R.TEAL:R.OFF]; lights.forEach((m,i)=>setCol(m,cols[i],cols[i]===R.OFF)); }; }
// a stand-in pipe running out of a port (any mod's pipe)
function pipe(f,kind){ const s=new THREE.Group(); f.add(s); const core=kind==='item'?'#19d3b0':'#3fa9f5';
  const b=(x0,y0,z0,x1,y1,z1,m)=>{ const c=new THREE.Mesh(new THREE.BoxGeometry(x1-x0,y1-y0,z1-z0),m); c.position.set((x0+x1)/2,(y0+y1)/2,(z0+z1)/2); s.add(c); };
  const cy=R.portCY, gl=new THREE.MeshBasicMaterial({color:0x9fd8e8,transparent:true,opacity:.3,depthWrite:false}); gl.userData.glow=false; gl.userData.base=new THREE.Color(0x9fd8e8); mats.push(gl);
  b(6.4,cy-1.6,-11.6,9.6,cy+1.6,-2.6,gl); b(7.2,cy-.8,-11.6,8.8,cy+.8,-2.6,colMat(core,false)); b(6,cy-2,-3.8,10,cy+2,-3,colMat('#39414f',false)); }

function makeView(host,title,text,build,yaw0,pitch0,dist){
  const card=document.createElement('div'); card.className='card'; card.innerHTML=`<h3>${title}</h3><div class="view"></div><p>${text}</p>`; host.appendChild(card);
  const box=card.querySelector('.view'); if(!HAS3D){ box.textContent='3D needs three.js, which did not load.'; return; }
  let renderer; try{ renderer=new THREE.WebGLRenderer({antialias:true,alpha:true,preserveDrawingBuffer:true}); }catch(e){ box.textContent='This browser cannot draw WebGL.'; return; }
  renderer.setPixelRatio(Math.min(2,window.devicePixelRatio||1)); box.appendChild(renderer.domElement);
  const scene=new THREE.Scene(), cam=new THREE.PerspectiveCamera(30,1,1,500);
  const root=new THREE.Group(); scene.add(root); const inner=new THREE.Group(); inner.position.set(-8,-8,-8); root.add(inner); const tick=build(inner)||(()=>{});
  let yaw=yaw0, pitch=pitch0, drag=null; const Rr=dist||66;
  box.addEventListener('pointerdown',e=>{ drag=[e.clientX,e.clientY,yaw,pitch]; box.setPointerCapture(e.pointerId); });
  box.addEventListener('pointermove',e=>{ if(!drag) return; yaw=drag[2]+(e.clientX-drag[0])*0.01; pitch=Math.max(-0.6,Math.min(1.3,drag[3]+(e.clientY-drag[1])*0.01)); });
  box.addEventListener('pointerup',()=>{ drag=null; });
  const size=()=>{ const w=box.clientWidth||300; renderer.setSize(w,w,false); }; new ResizeObserver(size).observe(box); size();
  views.push(t=>{ tick(t); cam.position.set(Math.sin(yaw)*Math.cos(pitch)*-Rr,Math.sin(pitch)*Rr,Math.cos(yaw)*Math.cos(pitch)*-Rr); cam.lookAt(0,1.5,0); renderer.render(scene,cam); });
}
const views=[];
if(HAS3D){
  makeView($('chests'),'Front, ports on the sides','The item port on the left and the fluid port on the right, each with a stand-in pipe. Team lights under the latch: left, the store can be reached; middle, open on this or another server; right, items waiting here.',g=>chest(g,{east:'item',west:'fluid'}),-0.55,0.38);
  makeView($('chests'),'Lid up','Opened by a teammate: the lid swings on its hinge with the dome, the rift glows across the dark inside, the eye and the ring under the dome brighten.',g=>chest(g,{west:'item'},true),-0.4,0.75,70);
  makeView($('chests'),'Back and bottom','The round hinge barrels on their pin, the back port and the bottom port (which hangs under the base).',g=>chest(g,{south:'item',down:'fluid'}),2.6,-0.12);
  makeView($('chests'),'Face on','Straight at the front, as a player walks up to it.',g=>chest(g,{}),0,0.08,58);
}
// ---------------------------------------------------------------- the item, at the inventory's angle (block/block's gui display: 30, 225, 0, scale 0.625)
function itemSlot(scale){ const px=16*scale; const wrap=document.createElement('div'); wrap.className='slot';
  if(!HAS3D){ return wrap; }
  const r=new THREE.WebGLRenderer({antialias:false,alpha:true,preserveDrawingBuffer:true}); r.setPixelRatio(1); r.setSize(px,px,false);
  const scene=new THREE.Scene(), cam=new THREE.OrthographicCamera(-8,8,8,-8,-100,100); cam.position.set(0,0,50); cam.lookAt(0,0,0);
  const disp=(D.models.item.display&&D.models.item.display.gui)||{rotation:[30,225,0],translation:[0,0,0],scale:[.625,.625,.625]};
  const g=new THREE.Group(); scene.add(g); g.scale.set(...disp.scale); g.position.set(...disp.translation);
  g.rotation.order='XYZ'; g.rotation.set(disp.rotation[0]*Math.PI/180,disp.rotation[1]*Math.PI/180,disp.rotation[2]*Math.PI/180); // the gui's y flip and its upside-down projection cancel: no mirror
  const m=buildModel(D.models.item); m.position.set(-8,-8,-8); g.add(m);
  views.push(()=>r.render(scene,cam)); r.domElement.style.width=px+'px'; r.domElement.style.height=px+'px'; wrap.appendChild(r.domElement);
  const s=document.createElement('span'); s.textContent=scale+'x'; wrap.appendChild(s); return wrap; }
$('slots').appendChild(itemSlot(4)); $('slots').appendChild(itemSlot(2));
for(const [id,src] of D.icons){ const d=document.createElement('div'); d.className='icon'; const c=document.createElement('canvas'); c.width=c.height=16; c.style.width=c.style.height='64px';
  const img=new Image(); img.onload=()=>c.getContext('2d').drawImage(img,0,0); img.src=src; d.appendChild(c); const s=document.createElement('span'); s.textContent=D.names[id]; d.appendChild(s); $('icons').appendChild(d); }
const t0=performance.now();
function loop(){ const t=(performance.now()-t0)/1000; const dim=state.night?0.22:1;
  for(const m of mats){ const k=m.userData.glow&&!m.userData.off?1:dim; if(m.userData.base) m.color.copy(m.userData.base).multiplyScalar(k); else m.color.setScalar(k); }
  views.forEach(v=>v(t)); requestAnimationFrame(loop); }
requestAnimationFrame(loop);
</script>
</body>
</html>
"""

if __name__ == "__main__":
    main()
