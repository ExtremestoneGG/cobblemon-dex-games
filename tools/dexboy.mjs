import fs from 'node:fs'
import {deflateSync} from 'node:zlib'
function u32(v){const b=Buffer.alloc(4);b.writeUInt32BE(v>>>0);return b}
function chunk(tag,b){
  const bytes=Buffer.concat([Buffer.from(tag),b])
  let crc=-1
  for(let x of bytes){
    crc^=x
    for(let i=0;i<8;i++)crc=(crc>>>1)^((crc&1)?0xedb88320:0)
  }
  return Buffer.concat([u32(b.length),bytes,u32(~crc)])
}

const root='src/main/resources/assets/cobblegames/'
for(const path of ['textures/item','models/item','lang'])fs.mkdirSync(root+path,{recursive:true})
function draw(w,h,fn,path){
  const b=Buffer.alloc((w*4+1)*h)
  for(let y=0;y<h;y++)for(let x=0;x<w;x++){
    const [r,g,blue,a=255]=fn(x,y)
    b.set([r,g,blue,a],y*(w*4+1)+1+x*4)
  }
  fs.writeFileSync(root+path,Buffer.concat([Buffer.from('89504e470d0a1a0a','hex'),chunk('IHDR',Buffer.concat([
    u32(w),u32(h),Buffer.from([8,6,0,0,0])])),chunk('IDAT',deflateSync(b)),chunk('IEND',Buffer.alloc(0))]))
}

// Palette atlas for a cuboid item. One solid swatch per face to avoid bleeding at mip boundaries.
const palette=['182333','6d6d6d','dcdcdc','f9f9f9','ff9389','fff2d7','c3d2dc','404147','848489','97f7d7','226f88','36dff4','ffcb55','fa6579','124552','57b9a3']
draw(64,64,(x,y)=>[...Buffer.from(palette[(y>>4)*4+(x>>4)],'hex')],'textures/item/dexboy.png')
const elements=[]
let relief=1
function block(x,y,z,w,h,d,col,shade=true){
 if(relief!==1){
   z=Math.round((9.09+(z-9.09)*relief)*1000)/1000
   d*=relief
 }
 const a=(col%4)*4+1,b=(col>>2)*4+1
 const faces={}
 for(const f of ['north','south','east','west','up','down'])faces[f]={uv:[a,b,a+2,b+2],texture:'#case',...([1,2,3].includes(col)?{tintindex:1}:{})}
 const dim=[x+w,y+h,z+d].map(n=>Math.round(n*1000)/1000)
 elements.push({from:[x,y,z],to:dim,shade,faces})
}
function bezel(x,y,z,w,h,d,c,r=.25){
 r=Math.min(r,.21)
 block(x+r,y,z,w-2*r,h,d,c)
 block(x,y+r,z,r,h-2*r,d,c)
 block(x+w-r,y+r,z,r,h-2*r,d,c)
}
// Two-tone shell, rubber end caps, stepped inset LCD and raised hard keys.
bezel(.25,3.25,6.8,15.5,9.5,1.9,1,.65)
bezel(0,3.65,7.28,16,8.7,1.1,0,.5)
bezel(.12,3.42,7.58,15.76,9.25,1.33,2,.55)
bezel(.25,3.8,8.62,15.5,8.72,.47,3,.46)
block(.9,12.25,9.1,14.2,.2,.05,4)
bezel(2.8,4.42,9.06,10.4,7.42,.22,1)
bezel(2.92,4.62,9.27,10.16,7.17,.12,0)
block(3.25,5.06,9.392,9.5,6.33,.025,14)
block(3.5,5.25,9.42,9,6,.03,9,false)
block(3.5,10.91,9.46,9,.34,.02,15)
block(3.5,5.25,9.46,9,.18,.02,6)
bezel(6.85,7.1,9.46,2.3,2.3,.04,14)
block(7.23,7.5,9.505,1.54,1.5,.02,9)
block(7.66,7.96,9.53,.7,.62,.02,14)
for(const x of [5.12,10.2])block(x,8.18,9.47,.7,.14,.04,15)
// Low-profile controls above the front shell. Keep the single glint on the lens.
relief=.42
bezel(.62,10.13,9.11,1.96,2.04,.23,0,.42)
bezel(.76,10.28,9.35,1.68,1.74,.1,5,.38)
bezel(.95,10.49,9.46,1.32,1.34,.13,10,.29)
bezel(1.05,10.7,9.61,1.12,1.08,.06,11,.22)
block(1.18,11.22,9.68,.38,.42,.06,5)
for(let i=0;i<3;i++)block(13.58+i*.55,11.35,9.1,.36,.4,.12,[9,12,4][i])
// Left D-pad
bezel(.49,6.86,9.13,2.19,2.26,.09,2,.38)
block(.56,7.65,9.23,2.03,.65,.34,0)
block(1.23,6.94,9.24,.7,2.06,.35,0)
block(.62,7.79,9.585,1.88,.43,.1,7)
block(1.36,7.04,9.604,.44,1.9,.1,7)
block(1.39,7.81,9.715,.38,.38,.03,0)
for(const [x,y,c] of [[13.37,7.27,11],[14.55,8.15,12]]){
 bezel(x,y,9.15,1.04,1.1,.31,0,.17)
 bezel(x+.12,y+.14,9.48,.82,.85,.23,c,.16)
}
relief=1
for(let i=0;i<4;i++)block(13.5+i*.42,4.6+i*.13,9.12,.19,1,.065,1)
for(let i=0;i<2;i++)bezel(6.4+1.74*i,3.93,9.11,1.33,.39,.15,7,.09)
for(let i=0;i<3;i++)block(.82,4.75+i*.35,9.11,1.5,.14,.16,4)
bezel(1.1,12.52,7.2,3.37,.43,1.2,7,.12)
bezel(11.53,12.52,7.2,3.37,.43,1.2,7,.12)
bezel(.48,3.65,6.56,15.04,8.68,.26,3,.4)
bezel(4.65,5.68,6.34,6.7,4.66,.25,1,.32)
bezel(4.93,5.94,6.26,6.14,4.1,.12,2,.32)
for(let i=0;i<4;i++)block(5.7+i*1.29,7.87,6.15,.9,.32,.15,4)
const display={
 gui:{rotation:[18,-20,0],translation:[0,0,0],scale:[.96,.96,.96]},
 ground:{translation:[0,2,0],scale:[.55,.55,.55]},
 fixed:{rotation:[0,180,0]},
 thirdperson_righthand:{rotation:[0,0,0],translation:[-3,1,-1],scale:[.54,.54,.54]},
 thirdperson_lefthand:{rotation:[0,0,0],translation:[-3,1,-1],scale:[.54,.54,.54]}
}
fs.writeFileSync(root+'models/item/dexboy.json',JSON.stringify({gui_light:"front",textures:{case:'cobblegames:item/dexboy',particle:'#case'},display,elements},null,0))
for(const locale of ['pt_br','en_us']){
  const path=root+'lang/'+locale+'.json'
  const existing=fs.existsSync(path)?JSON.parse(fs.readFileSync(path,'utf8')):{}
  fs.writeFileSync(path,JSON.stringify({...existing,'item.cobblegames.dexboy':'DexBoy','item.cobblegames.dex_ds':'DexDS','item.cobblegames.dex_3ds':'Dex3DS'},null,2)+'\n')
}

// Hinged device. Both halves share the pivot line at y=8, z=8.875 and identical LCD windows.
relief=1
const pivotZ=8.875
function dsModel(file,parts){
  fs.writeFileSync(root+'models/item/'+file+'.json',JSON.stringify({gui_light:'front',textures:{case:'cobblegames:item/dexboy',particle:'#case'},display,elements:parts}))
}
function half(top,wide=false){
 elements.length=0
 const y=top?8.15:-.55,cy=y+4.2
 bezel(.2,y,7.1,15.6,8.4,1.25,1,.38)
 bezel(.08,y+.12,7.21,15.84,8.16,.78,0,.3)
 bezel(.13,y+.08,7.55,15.74,8.24,.97,2,.36)
 bezel(.26,y+.13,8.35,15.48,8.14,.25,3,.29)
 block(.8,y+8.12,8.6,14.4,.1,.04,4)
 const extra=wide&&top?1.125:0
 bezel(3.15-extra,cy-3.63,8.6,9.7+2*extra,7.26,.1,7,.18)
 bezel(3.28-extra,cy-3.56,8.7,9.44+2*extra,7.12,.09,0,.13)
 block(3.5-extra,cy-3.375,8.792,9+2*extra,6.75,.018,7)
 // Keep the open face flush. The rigid closed shell has its own recessed seam.
 if(top){
   if(wide){
     bezel(7.74,y+7.98,8.61,.52,.33,.12,0,.07)
     block(7.89,y+8.06,8.73,.18,.15,.02,8)
     block(14.24,cy+1.32,8.60,1.21,.12,.06,8)
     block(14.61,cy+1.07,8.66,.42,.58,.07,6)
     for(const x of [12.38,13.7])bezel(x,y+5.9,6.65,.82,.82,.15,0,.16)
   }
   // A central tongue rotates through the fixed knuckles throughout the opening arc.
   block(3.94,8,8.16,8.12,.39,.81,1)
   for(let x of wide?[.43,14.27]:[1,13.65])for(let j=0;j<3;j++)for(let k=0;k<3;k++)block(x+.47*j,cy-.57+.49*k,8.6,.24,.24,.045,1)
   for(let x of [.7,14.4])for(let h of [cy-2.87,cy+2.51])bezel(x,h,8.61,.9,.36,.1,1,.09)
   bezel(.33,y+.18,6.88,15.34,8.04,.26,2,.35)
   bezel(.45,y+.28,6.77,15.1,7.84,.14,3,.3)
   block(.96,y+.48,6.74,14.08,.12,.04,4)
   // Camera lens, indicator lamps and twin-screen emblem on the closed lid.
   for(const [r,z,c] of [[1.12,6.68,1],[.95,6.61,5],[.78,6.54,10],[.55,6.49,11]])bezel(2.16-r,y+5.9-r,z,2*r,2*r,.1,c,r*.44)
   block(1.79,y+5.97,6.45,.33,.32,.07,5)
   for(let i=0;i<3;i++)bezel(3.73+.61*i,y+6.33,6.69,.41,.41,.1,[12,9,13][i],.08)
   for(let i=0;i<2;i++){
     bezel(6.72,cy-1.83+i*1.91,6.7,2.56,1.72,.09,1,.17)
     bezel(6.96,cy-1.63+i*1.91,6.64,2.08,1.31,.08,3,.08)
   }
   for(let i=0;i<3;i++)block(12.96+i*.52,y+.84,6.69,.25,1.29,.09,1)
 }else{
   // Continuous axle under the three sleeves, visible from either side at maximum tilt.
   block(.61,7.70,8.28,14.78,.6,.73,0)
   for(const [x,w] of [[.72,3],[4,8],[12.28,3]]){
     bezel(x,7.63,8.08,w,.74,1.16,x==4?2:1,.12)
     block(x+.12,8.03,9.24,w-.24,.15,.04,x==4?4:3)
   }
   block(12.95,8.05,9.29,.47,.13,.03,9)
   block(13.57,8.05,9.29,.47,.13,.03,11)
   const drop=wide?1.67:0
   if(wide){
     for(const [r,z,c] of [[1.13,8.61,7],[.96,8.69,8],[.79,8.77,6]])
       bezel(1.65-r,6.04-r,z,r*2,r*2,.09,c,.35)
     for(const [x,c] of [[13.07,8],[14.54,7]])bezel(x,6.26,8.61,.63,.61,.19,c,.14)
     bezel(7.29,-.17,8.6,1.42,.38,.12,7,.09)
   }
   bezel(.49,4.16-drop,8.61,2.32,.75,.22,0,.1)
   bezel(1.27,3.38-drop,8.61,.76,2.31,.23,0,.1)
   block(.61,4.77-drop,8.84,.61,.08,.02,8)
   for(const [dx,dy,c] of [[0,1,12],[1,0,9],[0,-1,13],[-1,0,11]]){
     bezel(13.845+.85*dx,4.10+.88*dy,8.61,.83,.83,.14,1,.16)
     bezel(13.925+.85*dx,4.18+.88*dy,8.75,.67,.67,.12,c,.14)
   }
   for(let i=0;i<2;i++)bezel(13.61,1.10+.68*i,8.61,1.44,.28,.15,7,.07)
   if(!wide)bezel(.93,1.13,8.61,1.41,.62,.11,1,.12)
   if(!wide)block(1.19,1.34,8.73,.89,.17,.04,9)
 }
 return elements.slice()
}
const bottom=half(false),lid=half(true)
dsModel('dex_ds_base',bottom)
dsModel('dex_ds_lid',lid)
const closed=[...bottom,...lid.map(e=>({...e,from:[e.from[0],16-e.to[1],2*pivotZ-e.to[2]],to:[e.to[0],16-e.from[1],2*pivotZ-e.from[2]]}))]
// Fill the seam of the rigid dropped item, including at an exact side view.
elements.length=0
bezel(.30,-.36,8.57,15.4,8.01,.61,0,.28)
closed.push(...elements)
dsModel('dex_ds',closed.map(e=>({...e,from:[e.from[0],e.from[1]+4,e.from[2]-1.5],to:[e.to[0],e.to[1]+4,e.to[2]-1.5]})))

// 3DS graphite deck and camera lid.
function writeSkin(file,parts){
 const atlas='dexboy'
 fs.writeFileSync(root+'models/item/'+file+'.json',JSON.stringify({gui_light:'front',textures:{case:'cobblegames:item/'+atlas,particle:'#case'},display,elements:parts}))
}
function dot(cx,cy,z,r,d,c){
 const q=r*.39
 block(cx-r+q,cy-r,z,2*(r-q),2*r,d,c)
 for(const x of [cx-r,cx+r-q])block(x,cy-r+q,z,q,2*(r-q),d,c)
}
function diamond(cx,cy,z,r,d,c){
 for(let j=-3;j<=3;j++){
   let size=r*(4-Math.abs(j))/4
   block(cx-size,cy+(j-.5)*2*r/7,z,size*2,2*r/7,d,c)
 }
}
function keycap(x,y,z,c,r=.42){
 dot(x,y,z,r,.13,0)
 dot(x,y,z+.128,r*.79,.12,c)
}
function lidBack(y,wide){
 const inset=7
 bezel(.40,y+.24,6.94,15.2,7.92,.19,1)
 bezel(.55,y+.34,6.84,14.9,7.72,.14,3)
 const z=6.8
 if(wide){
   // Stereo lens pair aligned on a single bridge. The centre mark is below the cameras.
   bezel(4.07,y+5.94,z-.03,7.86,1.25,.09,inset)
   for(const x of [4.85,11.15]){
     dot(x,y+6.56,z-.09,.67,.12,0)
     dot(x,y+6.56,z-.14,.46,.07,8)
     dot(x,y+6.56,z-.18,.33,.06,10)
     block(x-.15,y+6.65,z-.21,.16,.15,.04,5)
   }
   block(7.71,y+6.47,z-.08,.58,.16,.06,9)
   {
     for(const sign of [-1,1]){
       for(let k=0;k<3;k++)block(7.68+sign*(.86+k*.56),y+2.21+k*.52,z-.09,.63,.63,.16,1)
       block(7.68+sign*1.42,y+3.8,z-.09,.63,.55,.16,1)
       block(7.68+sign*.86,y+4.35,z-.09,.63,.5,.16,1)
     }
     diamond(8,y+3.57,z-.15,.74,.21,5)
   }
 }else{
   dot(8,y+4.4,z-.12,1.5,.22,1)
   dot(8,y+4.4,z-.23,1.16,.16,14)
   dot(8,y+4.4,z-.31,.78,.13,6)
   block(7.67,y+4.08,z-.34,.66,.66,.06,7)
   block(1.12,y+6.93,z-.015,4.25,.17,.1,4)
 }
 for(const x of [1.14,14.59])block(x,y+.98,z-.015,.24,6.45,.1,2)
 block(1.46,y+.78,z-.02,13.08,.2,.12,1)
}
function foldPanel(top,wide){
 elements.length=0
 const y=top?8.15:-.55,cy=y+4.2,extra=wide&&top?1.125:0
 const base=7,face=8,trim=6
 bezel(.13,y,7.10,15.74,8.4,1.10,1)
 bezel(.04,y+.12,7.33,15.92,8.16,.78,2)
 bezel(.17,y+.06,7.81,15.66,8.28,.68,3)
 bezel(.36,y+.18,8.36,15.28,8.04,.24,top?base:face)
 bezel(3.04-extra,cy-3.71,8.6,9.92+2*extra,7.42,.09,7,.16)
 bezel(3.25-extra,cy-3.56,8.69,9.5+2*extra,7.12,.09,0,.11)
 block(3.5-extra,cy-3.375,8.78,9+extra*2,6.75,.03,7)
 if(top){
   block(3.94,8,8.16,8.12,.39,.81,base)
   const cams=wide?[8]:[8.2]
   for(const cx of cams){
     dot(cx,y+8.07,8.61,.21,.10,0)
     block(cx-.085,y+7.985,8.71,.17,.17,.02,8)
   }
   for(const x of wide?[1.08,14.92]:[1.75,14.25]){
     const holes=wide?2:3
     for(let j=0;j<holes;j++)for(let k=0;k<5;k++){
       block(x+(j-(holes-1)/2)*.34-.08,cy-.85+k*.4,8.61,.16,.19,.03,0)
     }
     for(const h of [-2.87,2.55])bezel(x-.36,cy+h,8.61,.72,.28,.04,1,.08)
   }
   if(wide){
     block(15.53,cy+.62,8.26,.39,2.31,.16,0)
     block(15.45,cy+1.97,8.43,.54,.54,.13,trim)
     block(15.45,cy+2.85,8.43,.3,.10,.04,9)
   }
   lidBack(y,wide)
 }else{
   block(.61,7.70,8.28,14.78,.6,.73,0)
   for(const [x,w] of [[.72,3],[4,8],[12.28,3]]){
     bezel(x,7.63,8.08,w,.74,1.16,x==4?base:1,.12)
     block(x+.14,8.06,9.24,w-.28,.11,.03,x==4?trim:3)
   }
   for(const x of [3.70,12.02])block(x,7.67,8.14,.25,.63,1.04,8)
   for(let i=0;i<3;i++)block(12.7+i*.6,7.87,9.25,.43,.15,.03,[11,12,9][i])
   if(wide){
     for(const [z,r,c] of [[8.61,1.14,0],[8.68,1.02,7],[8.77,.89,6],[8.81,.71,8]])
       dot(1.72,5.98,z,r,.08,c)
     dot(14.26,6.47,8.61,.44, .13,base)
     dot(14.26,6.47,8.74,.32,.09,trim)
     bezel(7.27,-.23,8.61,1.46,.43,.14,0,.10)
     block(7.81,-.12,8.76,.38,.2,.02,trim)
     block(7.91,.08,8.76,.18,.06,.02,trim)
   }else{
     dot(1.7,6.68,8.61,.5,.07,0)
     dot(1.7,6.68,8.68,.34,.08,11)
     block(1.53,6.71,8.77,.18,.16,.03,5)
   }
   const pad=wide?2.55:4.48
   block(.73,pad-.36,8.61,1.98,.72,.21,0)
   block(1.36,pad-1.11,8.61,.72,2.22,.22,0)
   block(.83,pad-.23,8.83,1.78,.46,.04,14)
   block(1.49,pad-1,8.84,.46,2,.04,14)
   for(const [dx,dy,c] of [[0,1,12],[1,0,9],[0,-1,13],[-1,0,11]])
     keycap(14.26+.85*dx,4.515+.88*dy,8.61,c,.397)
   for(let i=0;i<2;i++){
     const h=1.13+i*.66
     dot(13.6,h,8.62,.22,.15,base)
     block(13.96,h-.05,8.62,.60,.11,.05,trim)
   }
   if(!wide)for(let i=0;i<3;i++)block(1.04,1.15+.33*i,8.61,1.3,.12,.04,15)
 }
 return elements.slice()
}
function buildFold(id,wide){
 const base=foldPanel(false,wide),lid=foldPanel(true,wide)
 writeSkin(id+'_base',base)
 writeSkin(id+'_lid',lid)
 const hinge=closed.slice(-3)
 const stack=[...base,...lid.map(e=>({...e,from:[e.from[0],16-e.to[1],2*pivotZ-e.to[2]],to:[e.to[0],16-e.from[1],2*pivotZ-e.from[2]]})),...hinge]
 writeSkin(id,stack.map(e=>({...e,from:[e.from[0],e.from[1]+4,e.from[2]-1.5],to:[e.to[0],e.to[1]+4,e.to[2]-1.5]})))
}
buildFold('dex_3ds',true)

// Original 16 px inventory art. The ground and both hands still render the shell models.
const inks={'.':'00000000',o:'303544',d:'832431',s:'b4343b',r:'dc473e',p:'fc6859',h:'ffb4a0',
            b:'393a40',a:'5a5b60',g:'60daba',l:'c1ffee',w:'ffefeb',y:'ffda6a',u:'a4a3a5',t:'74737a',k:'48232a',e:'49474a'}
function icon(id,rows){
  if(rows.length!==16 || rows.some(s=>s.length!==16))throw Error('Invalid sprite '+id+' '+rows.map(s=>s.length))
  draw(16,16,(x,y)=>[...Buffer.from(inks[rows[y][x]],'hex')],'textures/item/'+id+'_icon.png')
  const mask={s:175,d:115,p:255,r:225,k:90}
  draw(16,16,(x,y)=>{const a=mask[rows[y][x]];return a?[a,a,a]:[0,0,0,0]},'textures/item/'+id+'_shell.png')
  fs.writeFileSync(root+'models/item/'+id+'_icon.json',JSON.stringify({
    parent:'minecraft:item/generated',textures:{layer0:'cobblegames:item/'+id+'_icon',layer1:'cobblegames:item/'+id+'_shell'}
  })+'\n')
}
icon('dexboy',[
  '................',
  '.........dd.....',
  '.......ddrrdd...',
  '......dhphprsd..',
  '.....dhobruyso..',
  '....whblgbrsko..',
  '...whblggbsotu..',
  '..dsblggbotue...',
  '.drrbbgbotue....',
  '.drbprbotue.....',
  '.dbbbprdte......',
  '..dbrrdtu.......',
  '...dsdtu........',
  '....det.........',
  '................',
  '................'
])
icon('dex_ds',[
  '................',
  '........dd......',
  '......ddsrrd....',
  '.....dshpprrd...',
  '....whprrrrpsd..',
  '...whprsrprrrsd.',
  '..wwprrbbrrsskb.',
  '.dhprrbuabsskbu.',
  'drprrrsbbssobu..',
  'dsrrprrrssorue..',
  '.dsrrprssobu....',
  '..ddssrsobo.....',
  '...bkdkkbu......',
  '....btuuo.......',
  '.....eoo........',
  '................'
])
icon('dex_3ds',[
 '................',
 '.......dddd.....',
 '......dhpbbd....',
 '.....dhpragrd...',
 '....dhprrrrbbd..',
 '...dhprssrragrd.',
 '..dhprbwwrrrsko.',
 '.dhprrbwrrssobu.',
 '.dprrwrrsssoau..',
 '..dprrrsssoau...',
 '...dsrsssoau....',
 '....dddooau.....',
 '.....btuuo......',
 '......eoo.......',
 '................',
 '................'
])
