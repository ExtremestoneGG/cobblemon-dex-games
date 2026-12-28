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

const root='src/main/resources/assets/cobblegames/textures/gui/pc/wallpaper/campaign/'
fs.mkdirSync(root+'glow',{recursive:true})
// Dark rim, recessed slot, raised slot, highlight, glow. The old GBA palette is unchanged.
const ds={
  white:    [0x41577a,0x91b3ca,0xc0dbea,0xffffff,0xa3d7ff],
  black2:   [0x0b214a,0x1e468c,0x3269ba,0x83ecff,0x539aff],
  white2:   [0x922f4b,0xcc6971,0xf3ac94,0xffefd6,0xff976e],
  platinum: [0x28263c,0x45455e,0x70758b,0xffdc89,0xf56868],
  heartgold:[0x6f351d,0xb36121,0xe79632,0xfff097,0xffcd44],
  soulsilver:[0x313271,0x5968ab,0x939ed1,0xe4efff,0xb5c7ff]
}
function dsPixel(variant,g,r,b,x,y,glow){
  const colors=ds[variant]
  const light=(g+2*r+b)/4
  const weights=glow?4:Math.max(0,Math.min(3,(light-40)/56))
  const low=Math.floor(weights),high=Math.ceil(weights)
  const accent=!glow && variant==='platinum' && light>175 && (y<10 || y>144) && Math.abs(86-x)>10
  return [16,8,0].map(shift=>{
    const start=colors[low]>>shift&255,end=colors[high]>>shift&255
    return accent?(colors[4]>>shift&255):Math.round(start+(end-start)*(weights-low))
  })
}
function draw(w,h,fn,path,variant){
  const b=Buffer.alloc((w*4+1)*h)
  for(let y=0;y<h;y++)for(let x=0;x<w;x++){
    const [g,r,blue,a=255]=fn(x,y)
    const pixel=variant==='emerald'?[g,r,blue]:ds[variant]?dsPixel(variant,g,r,blue,x,y,w===208):variant==='black'?(g>196?[Math.min(255,g-10),Math.min(255,g-19),255]:[Math.floor(g*.42),Math.floor(g*.46),Math.floor(g*.78)]):variant==='sapphire'?[g,blue,r]:variant==='firered'?[r,blue,Math.floor(g*.75)]:variant==='leafgreen'?[blue,r,g]:[r,g,blue]
    b.set([...pixel,a],y*(w*4+1)+1+x*4)
  }
  fs.writeFileSync(root+path,Buffer.concat([Buffer.from('89504e470d0a1a0a','hex'),chunk('IHDR',Buffer.concat([
    u32(w),u32(h),Buffer.from([8,6,0,0,0])])),chunk('IDAT',deflateSync(b)),chunk('IEND',Buffer.alloc(0))]))
}
for(const variant of [...(process.argv.includes('--ds')?[]:['emerald','ruby','sapphire','firered','leafgreen','black']),...Object.keys(ds)]){
draw(174,155,(x,y)=>{
  let a=Math.min(x,173-x),b=Math.min(y,154-y),edge=Math.min(a,b)
  let t=1-y/155, band=(((x+y)>>3)%2)*3, glow=Math.max(0,42-Math.abs(x-y+12))*.25
  let c=[12+17*t+band+glow,108+60*t+band+glow,78+40*t+band+glow]
  if(((x+y)%32==0||(x-y)%32==0))c=c.map(n=>n+5)
  if(edge==0)return [18,66,58]
  if(edge==1)return [134,248,179]
  if(edge==2)return [54,213,146]
  if(edge==3)return [8,93,72]
  if(a+b<=10)return [194,245,148]
  if(a+b==11)return [55,238,151]
  if(a<6&&b>26&&b%27<2)return [133,245,183]
  if(b==5 && a>29 && a<80)return [80,222,148]
  if(b==6 && a>30 && a<79)return [19,121,91]
  let gem=Math.abs(86-x)+Math.abs(b-5)
  if(gem<4)return gem==3?[11,94,80]:x<86?[255,254,176]:[186,249,97]
  if(b>3&&b<7&&(a==20+b||a==16+b||a==12+b))return [167,244,159]
  let sx=(x-7)%27, sy=(y-11)%27
  if(x>=7 && y>=11 && x<167 && y<144 && sx<25 && sy<25){
    let d=Math.min(sx,24-sx)+Math.min(sy,24-sy)
    if(d>=2){
      if(sy==0||sx==0)return [21,112+25*t,85+20*t]
      if(sy==24)return [65,174+38*t,123+33*t]
      if(d==2||d==3)return [61,174+37*t,132]
      let u=Math.abs(sx-12)+Math.abs(sy-12)
      let boost=u==6||u==3?8:0
      return [17+boost,103+38*t+boost,83+23*t+boost]
    }
  }
  return c
},''+variant+'.png',variant)
draw(208,189,(x,y)=>{
  const d=Math.hypot(Math.max(0,17-x,x-190),Math.max(0,17-y,y-171))
  return [45,232,156,d>0?Math.max(0,91*(1-d/18)**2):0]
},'glow/'+variant+'.png',variant)
}
