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

// Hand-pixelled 16 px silhouettes. Each pair shares a cut but has a different badge,
// hardware or lining. h = reflected light, m = cloth, s = shadow, d = deep fold.
const patterns={
 sling:[
 '........hhm.',
 '.......hmmms',
 '......hmsssd',
 '.....hhmmmsd',
 '....hmmmmmsd',
 '...hmmmmmmss',
 '...hmmswwsmd',
 '..smhsswwssd',
 '.ddmmdsaadss',
 'ddshmmsddssd',
 '.ddsmmmmmssd',
 '...dssssssd.'
 ],
 kanto:[
 '.hh......hh.',
 '.hms....hms.',
 '.smhwwhhmms.',
 '.dhhmmmmmsd.',
 '..hhmddmms..',
 '..smswwsms..',
 'naaddggddaag',
 'ssdhhhhhhsds',
 'hsdhmamamsdh',
 'msdhmmmmmsds',
 'ssdmmmmmssds',
 '..dssssssd..'
 ],
 duffel:[
 '.....www......',
 '....w...w.....',
 '....w...w.....',
 '....s...s.....',
 '..wwwwwwwwwww.',
 '.whswmwmmswss.',
 'whhshmmmmsmsaa',
 'hhdshmmmmsdsaa',
 'hhdshmmmmsdsas',
 'mmdshhmmhsdsas',
 '.ssdsssssdssd.',
 '...dddddddd...'
 ],
 johto:[
 '......hhm..',
 '.....h...m.',
 '.....m...m.',
 '....h....sm',
 '....m.....s',
 '...hmmd...s',
 '..hhaaaadsd',
 '.hdaaabbmms',
 '.hdhhmmsmms',
 'hmdssmdsmms',
 'mmdmggdmmss',
 '.sdmggdsmsd',
 '...dssdssd.'
 ],
 unova:[
 '........hhm.',
 '.......m..ms',
 '.....hh...ms',
 '..hhm.....ms',
 '.m........ds',
 'ccaaaaaaaccs',
 'nccccccccnns',
 'mmdddddmmmsd',
 'hmmmgmmmsmsd',
 'hhhhhhmmsssd',
 'hssmssssdssd',
 'hmaammmsdssd',
 '.sssssssddd.'
 ],
 unova2:[
 '....aaaa....',
 '...b....b...',
 '..hhhhhhhhm.',
 '.hmmmmmmmmms',
 'hmmmmmmhhmms',
 'hmmmmmmmmmss',
 '.smmmmmmsmsa',
 '.mdsmmssdmma',
 '.hmmawammsds',
 '.hmmmammmsds',
 '.hmmmmmmmsds',
 '.smmmmmmsdds',
 '..dssssssd..'
 ],
 kalos:[
 '....gggg....',
 '...r....r...',
 '..hhhhhhhhm.',
 '.hmmmmmmmmsd',
 '.cccccccgccs',
 '.smmmmmmgmss',
 '.hhmmmmmmmsd',
 'ssddddddddsd',
 'mgahhhmmmags',
 'srammmmmmarb',
 'srammmmmmarb',
 '.rbssssssbr.',
 '..rrrrrrrr..'
 ],
 remake:[
 '.....ccc....',
 '....c...c...',
 '..hhhhhhhhm.',
 '.haaaaaaaabm',
 '.hmmmmmmmmms',
 '.hmgggggmgms',
 '.hsrrrrrrgrs',
 'rrcddddddgcr',
 'hrchhhhhhscr',
 'mrchmggmmscr',
 'srcmmmwamscr',
 '.rcsssssscr.',
 '..rrrrrrrr..'
 ],
 alola:[
 '....cccc....',
 '...n....n...',
 '..hmmmmmmm..',
 '.cccccccccc.',
 'nhaaaaaaaahn',
 'nhmmmmmmmmsn',
 'csggccccccsc',
 '.hdgmmsmmsd.',
 '.hhmmmshhsd.',
 '.hmmmmmmmsd.',
 '.sssssssssd.',
 '..nnnnnnnn..'
 ],
 ultra:[
 '....gggg....',
 '...c....c...',
 '..hhhhhhhh..',
 '.hmmmmsmmms.',
 '.haaaaaaaas.',
 '.sbbbbbbbbs.',
 'nsccccccgcsn',
 'ahhhhhhhgmsa',
 'bhwwmmmmgmsb',
 'chmmmmmmmmss',
 'csggmmmggssc',
 '.cccccccccc.'
 ]
}
const palettes={
 fern:['a0ed86','55be68','35865d','24564b'],
 lemon:['ffe791','f8c448','d88a30','97512f'],
 pearl:['ffffff','d9efff','98b8db','617cae'],
 orange:['ffd084','ff9941','d65826','923036'],
 red:['ff8080','f24256','ba3045','79203b'],
 blue:['88e0ff','389be5','2462b9','253c75'],
 lime:['e8f481','b1c940','71923a','485c2f'],
 sand:['ffe7ac','ffba6b','e68044','a54937']
}
const accents={
 w:['fff7dc','b3a3aa'],r:['ff6355','9e2936'],g:['63e897','237258'],
 b:['61cfff','2457ac'],y:['ffe76a','c97232'],k:['535371','242240'],p:['ba90ff','6036a0']
}
const bags=[
 ['emerald','Emerald','sling','fern','g'],
 ['ruby','Ruby','sling','lemon','r'],
 ['sapphire','Sapphire','sling','lemon','b'],
 ['firered','FireRed','kanto','lemon','r'],
 ['leafgreen','LeafGreen','kanto','lemon','g'],
 ['platinum','Platinum','duffel','pearl','r'],
 ['heartgold','HeartGold','johto','orange','b'],
 ['soulsilver','SoulSilver','johto','orange','w'],
 ['black','Black','unova','red','k'],
 ['white','White','unova','red','w'],
 ['black2','Black 2','unova2','blue','k'],
 ['white2','White 2','unova2','blue','w'],
 ['ctr_x','X','kalos','orange','b'],
 ['ctr_y','Y','kalos','orange','r'],
 ['ctr_omega','Omega Ruby','remake','lime','r'],
 ['ctr_alpha','Alpha Sapphire','remake','lime','b'],
 ['ctr_sun','Sun','alola','orange','b'],
 ['ctr_moon','Moon','alola','orange','p'],
 ['ctr_ultra_sun','Ultra Sun','ultra','sand','b'],
 ['ctr_ultra_moon','Ultra Moon','ultra','sand','p']
]
const asRGB=h=>[...Buffer.from(h,'hex')]
const icons=[]
for(const [game,name,art,fabric,accent] of bags){
  const [h,m,s,d]=palettes[fabric], [a,b]=accents[accent]
  const colors={h,m,s,d,a,b,w:'fffceb',g:'ffdc75',c:'3e4054',n:'232335',r:'703635'}
  const grid=patterns[art]
  if(!grid.every(r=>r.length===grid[0].length))throw new Error(art)
  const left=Math.floor((16-grid[0].length)/2),top=14-grid.length
  const at=(x,y)=>colors[grid[y-top]?.[x-left]]
  const pixel=(x,y)=>{
    const value=at(x,y)
    if(value)return asRGB(value)
    if(at(x-1,y)||at(x+1,y)||at(x,y-1)||at(x,y+1))return asRGB('231927')
    return [0,0,0,0]
  }
  icons.push(pixel)
  draw(16,16,pixel,'textures/item/bag_'+game+'.png')
  fs.writeFileSync(root+'models/item/bag_'+game+'.json',JSON.stringify({
    parent:'minecraft:item/generated',textures:{layer0:'cobblegames:item/bag_'+game}
  })+'\n')
}
for(const locale of ['pt_br','en_us']){
  const file=root+'lang/'+locale+'.json'
  const text=JSON.parse(fs.readFileSync(file,'utf8'))
  for(const [id,name] of bags)text['item.cobblegames.bag_'+id]=(locale==='pt_br'?'Mochila • ': 'Bag • ')+name
  fs.writeFileSync(file,JSON.stringify(text,null,2)+'\n')
}
if(process.argv.includes('--preview')){
  fs.mkdirSync('.gradle/box/dex24',{recursive:true})
  draw(800,640,(x,y)=>{
    x=x>>3;y=y>>3
    const icon=icons[Math.floor(x/20)+5*Math.floor(y/20)]
    const a=icon(x%20-2,y%20-2)
    return a[3]===0?asRGB(((x%20)<1||(y%20)<1)?'372734':'573944'):a
  },'../../../../../.gradle/box/dex24/bags.png')
}

// Prebaked 1:1 GUI textures keep the seams, pockets and slot wells off the render loop.
// The two lower rows of compartments form the same open leather inventory for all games.
fs.mkdirSync(root+'textures/gui/bag',{recursive:true})
const screens=[]
function sew([id,name,cut,fabric,accent],index){
  const px=new Array(256*256)
  const [hi,m,lo,shade]=palettes[fabric], [tag,tagDark]=accents[accent]
  const ink='211823',dusk='39232a',brass='efb455',sun='fff0ad',steel='93a3af',silver='e9edf1',navy='26304a'
  const blend=(a,b,n)=>asRGB(a).map((v,i)=>Math.round(v*(1-n)+parseInt(b.slice(i*2,i*2+2),16)*n).toString(16).padStart(2,'0')).join('')
  const set=(x,y,c)=>{if(x>=-32&&x<224&&y>=-32&&y<224)px[(32+y)*256+32+x]=c}
  function box(x,y,w,h,c,k=0){
    for(let j=0;j<h;j++){
      const t=Math.max(0,k-Math.min(j,h-1-j))
      for(let i=t;i<w-t;i++)set(x+i,y+j,c)
    }
  }
  function frame(x,y,w,h,c,k=3,l=hi,b=shade){
    box(x,y,w,h,ink,k)
    box(x+1,y+1,w-2,h-2,b,k-1)
    box(x+1,y+1,w-3,h-4,l,k-1)
    box(x+2,y+3,w-5,h-7,c,Math.max(0,k-2))
  }
  function dashes(x,y,w,c,n=4){
    for(let i=0;i<w-1;i+=n)box(x+i,y,n-2,1,c)
  }
  function strap(nodes,w,c,l,b){
    const path=[]
    for(let i=1;i<nodes.length;i++){
      const [x,y]=nodes[i-1],dx=nodes[i][0]-x,dy=nodes[i][1]-y
      const n=Math.max(1,Math.abs(dx),Math.abs(dy))
      for(let a=0;a<=n;a++)path.push([x+Math.round(a*dx/n),y+Math.round(a*dy/n)])
    }
    for(const [j,t] of [[0,ink],[1,b],[2,c]])for(const [x,y] of path)
      box(x-w+j,y-w+j,(w-j)*2+1,(w-j)*2+1,t,Math.max(0,w-j-2))
    for(let i=1;i<path.length;i++){
      let [x,y]=path[i];if(i%5<3)box(x-1,y-1,2,1,l)
    }
  }
  function ring(x,y,metal=brass){
    box(x-5,y-5,11,11,ink,3)
    box(x-4,y-4,9,9,metal,2)
    box(x-2,y-2,5,5,dusk,1)
    box(x-2,y-4,4,1,sun)
  }
  function buckle(x,y,w=12,metal=brass){
    frame(x-w/2,y-4,w,10,metal,2,sun,'6b3f37')
    box(x-w/2+2,y-2,w-4,5,dusk,1)
    box(x-1,y-3,3,4,metal);box(x-1,y-3,2,2,sun)
  }
  function ribbon(x,y,w,h,c=m){
    frame(x,y,w,h,c,2,blend(c,'ffffff',.25),blend(c,'211c32',.5))
    for(let i=4;i<h-3;i+=5)box(x+3,y+i,w-6,1,blend(c,'211c32',.22))
  }
  function zip(x,y,w,slider,c=steel){
    box(x,y,w,5,ink,1)
    for(let i=1;i<w-2;i+=4){box(x+i,y+1,2,2,c);box(x+i+2,y+2,2,2,c)}
    frame(slider-4,y-1,9,8,c,2,silver,shade)
    box(slider-1,y+2,3,4,ink)
    box(slider-1,y+2,1,4,silver)
    box(slider-2,y+5,5,6,ink,1)
    box(slider-1,y+6,3,4,c)
  }
  function satchelPocket(x,y,w,h,c){
    frame(x,y,w,h,c,4,hi,shade)
    frame(x-1,y-2,w+2,13,c,3,hi,shade)
    box(x+3,y+6,w-6,2,tag)
    buckle(x+Math.floor(w/2),y+12,10)
    dashes(x+3,y+h-5,w-6,hi)
  }
  // Back loops and external pockets are behind the main compartment.
  switch(cut){
    case 'sling':
      strap([[-3,89],[-11,81],[-8,52],[27,22],[124,-10],[163,-11],[184,8]],7,lo,hi,shade)
      strap([[17,88],[-3,99],[-12,99],[-17,92],[-10,69]],5,shade,m,ink)
      ring(-7,84,steel)
      frame(150,-9,29,41,m,6)
      satchelPocket(182,44,21,46,lo)
      break
    case 'kanto':
      for(const x of [13,147]){
        frame(x,-16,31,56,lo,6)
        ribbon(x+5,-14,21,48,m)
        buckle(x+16,-6,16,steel)
      }
      for(const x of [-15,184])satchelPocket(x,46,23,39,m)
      break
    case 'duffel':
      for(const x of [38,110])strap([[x,26],[x,-5],[x+6,-12],[x+37,-12],[x+44,-5],[x+44,31]],4,m,hi,shade)
      frame(-17,23,226,68,m,11)
      for(const x of [-12,191])ribbon(x,35,12,47,lo)
      frame(192,53,15,25,tag,3,'ff8e7c',tagDark)
      box(195,57,9,3,hi)
      break
    case 'johto':
      strap([[-4,54],[-13,12],[6,-10],[44,-10],[152,-12],[180,-8],[205,14],[196,55]],5,m,hi,shade)
      for(const x of [-10,185]){ribbon(x,24,16,57,shade);ring(x+8,30,brass)}
      break
    case 'unova':
      strap([[1,53],[-15,30],[-6,13],[112,-10],[162,-13],[185,-5],[201,32],[194,68]],5,navy,m,ink)
      satchelPocket(-16,55,26,35,lo)
      strap([[182,23],[206,44],[202,79],[189,93]],6,lo,hi,shade)
      break
    case 'unova2':
      strap([[70,3],[78,-11],[114,-11],[122,3]],5,tag,hi,navy)
      for(const x of [-9,184]){frame(x,22,18,62,lo,5);ribbon(x+2,54,14,23,tag)}
      break
    case 'kalos':
      strap([[67,15],[71,-7],[80,-13],[112,-13],[121,-7],[125,15]],4,'63333a','f3b97c','351d2a')
      for(const x of [-14,183])satchelPocket(x,36,23,48,shade)
      break
    case 'remake':
      strap([[11,25],[2,8],[8,-9],[30,-9],[43,8]],6,shade,hi,dusk)
      strap([[143,8],[169,-12],[184,-12],[193,7],[182,19]],5,navy,tag,ink)
      for(const x of [-12,184]){frame(x,49,20,33,m,5);ribbon(x+2,40,16,22,shade)}
      break
    case 'alola':
      strap([[50,6],[57,-9],[135,-9],[142,6]],5,navy,'5e6a79',ink)
      frame(-12,12,216,29,navy,6,'5e697b',ink)
      for(const x of [-10,189]){ribbon(x,9,13,36,tag);buckle(x+6,30,12,steel)}
      break
    case 'ultra':
      frame(58,-12,76,30,navy,4,'738899',ink)
      ribbon(64,-10,64,14,m)
      for(const x of [-12,185]){frame(x,26,19,48,tag,3,hi,tagDark);ribbon(x+2,50,15,36,navy)}
      break
  }
  // Main pockets. Each fastener sits outside the live slot rectangles.
  const rounded=['duffel','sling','johto','kalos'].includes(cut)
  const pad=cut==='sling'?6:cut==='unova'?5:2
  frame(pad,0,192-2*pad,100,m,rounded?11:6)
  frame(9,6,174,87,lo,5,m,shade)
  frame(11,9,170,20,blend(shade,ink,.58),4,shade,ink)
  const rim=blend(shade,dusk,.55),well=blend(shade,ink,.59)
  frame(11,30,170,61,rim,3,shade,ink)
  dashes(13,3,166,hi,5)
  const hook=(x,y,c)=>{
    box(x-3,y-2,7,9,ink,1);box(x-2,y-1,5,7,c,1)
    box(x-1,y+1,3,3,ink);box(x-2,y,5,1,sun)
  }
  switch(cut){
    case 'sling':
      for(let i=0;i<9;i++){
        box(10+i*9,89+i,11,2,shade)
        box(171-i*9,89+i,11,2,shade)
        box(10+i*9,88+i,11,1,hi)
        box(171-i*9,88+i,11,1,hi)
      }
      frame(85,87,22,15,lo,4)
      ring(96,94,silver)
      box(95,92,3,4,tag)
      break
    case 'kanto':
      for(const x of [1,181]){ribbon(x,11,10,70,m);buckle(x+5,36,12,steel)}
      box(16,91,160,4,tagDark)
      box(16,92,160,2,tag)
      frame(77,88,38,14,shade,4,lo,ink)
      buckle(96,94,24,steel)
      break
    case 'duffel':
      frame(0,30,11,60,m,2)
      frame(181,30,11,60,m,2)
      for(let x=15;x<178;x+=18)box(x,4,8,2,lo)
      zip(21,91,150,143,steel)
      box(28,89,22,8,tagDark,1);box(29,90,20,6,tag,1)
      dashes(32,92,14,silver)
      break
    case 'johto':
      box(9,1,174,6,shade)
      box(11,2,170,4,tag)
      for(const x of [1,181])ribbon(x,12,10,72,shade)
      frame(12,89,168,9,tag,2,silver,tagDark)
      for(const x of [25,155]){ribbon(x,86,12,15,shade);buckle(x+6,93,14)}
      break
    case 'unova':
      frame(1,0,190,10,navy,4,'6d6974',ink)
      dashes(11,4,171,tag)
      box(12,90,168,6,shade,2);box(17,92,158,2,tag)
      for(const x of [80,112])ring(x,94,silver)
      hook(96,93,brass)
      break
    case 'unova2':
      for(let i=0;i<6;i++){
        box(6+i*8,0+i,10,2,lo)
        box(176-i*8,0+i,10,2,lo)
      }
      frame(64,88,64,12,tag,4,hi,tagDark)
      frame(87,87,18,15,navy,4,lo,ink);ring(96,94,silver)
      break
    case 'kalos':
      zip(14,2,164,156,brass)
      for(const x of [0,180]){
        ribbon(x,17,12,67,'754442')
        buckle(x+6,58,14)
      }
      box(10,90,172,5,tagDark)
      box(10,91,172,2,tag)
      for(const x of [40,141]){ribbon(x,86,11,15,shade);hook(x+5,92,brass)}
      break
    case 'remake':
      zip(12,2,168,29,brass)
      for(const x of [0,181]){ribbon(x,12,11,74,'654135');buckle(x+5,32,12)}
      frame(19,89,154,9,shade,3,lo,dusk)
      box(23,91,145,3,tag)
      frame(83,87,26,14,shade,5,lo,dusk)
      ring(96,94,silver)
      break
    case 'alola':
      frame(1,0,190,8,navy,3,'515260',ink)
      for(const x of [29,158])box(x,1,5,5,tag)
      zip(11,89,170,84,steel);hook(104,90,steel)
      for(const x of [1,181]){ribbon(x,47,10,45,navy);box(x+2,55,6,10,tag)}
      break
    case 'ultra':
      frame(3,1,186,8,tag,3,hi,tagDark)
      frame(2,87,188,13,navy,2,'555770',ink)
      dashes(22,93,149,tag)
      for(const x of [26,150]){ribbon(x,85,15,18,m);buckle(x+7,94,16,steel)}
      break
  }

  // A separate player inventory, with a leather binding and a rounded steel pull.
  for(const x of [19,162]){ribbon(x,96,11,16,'67362e');box(x+3,98,5,2,brass)}
  frame(9,105,174,91,'5c2b29',5,'96564b','351b21')
  frame(11,108,170,60,'55201f',3,'85423c','270f18')
  frame(11,168,170,24,'4e2220',3,'884d42','2c121b')
  function slot(x,y,bg,lip){
    box(x-1,y-1,18,18,lip)
    box(x-1,y-1,17,17,blend(bg,'100615',.52))
    box(x,y,16,16,bg)
    box(x,y,16,1,blend(bg,'110813',.35))
    box(x+1,y+15,15,1,blend(bg,lip,.24))
  }
  for(let row=0;row<3;row++)for(let col=0;col<9;col++){
    slot(16+18*col,34+18*row,well,blend(rim,m,.3))
    slot(16+18*col,112+18*row,'38181b','69342e')
  }
  for(let col=0;col<9;col++)slot(16+18*col,172,'2c1015','63302e')
  for(const x of [86,104]){box(x,163,3,5,ink);box(x,163,2,4,steel)}
  box(88,167,17,3,ink);box(88,166,17,2,steel)
  box(90,167,13,1,silver)
  const tex=(x,y)=>px[y*256+x]?asRGB(px[y*256+x]):[0,0,0,0]
  draw(256,256,tex,'textures/gui/bag/'+id+'.png')
  screens.push(tex)
}
bags.forEach(sew)
if(process.argv.includes('--preview')){
  const show=[0,3,5,6,8,10,12,14,16,18]
  draw(1220,480,(x,y)=>{
    const k=Math.floor(y/240)*5+Math.floor(x/244)
    const a=screens[show[k]](x%244+6,y%240+9)
    return a[3]===0?asRGB('222c39'):a
  },'../../../../../.gradle/box/dex24/estojos.png')
}
