// Dex Games island wordmark. Run `node scripts/wordmark.mjs` to rebuild the transparent PNG.
// All coordinates are on a 228 × 108 pixel grid. The output scales each pixel to a 4 × 4 square.
import { deflateSync } from 'node:zlib'
import { writeFileSync } from 'node:fs'
const w=228,h=108,pixels=new Uint32Array(w*h)
const k=0x1c1535,r=0xe53954,mauve=0x522047
function p(x,y,c){if(x>=0&&x<w&&y>=0&&y<h)pixels[(y|0)*w+(x|0)]=c}
function rect(x,y,d,b,c){for(let i=0;i<b;i++)for(let j=0;j<d;j++)p(x+j,y+i,c)}
function cham(x,y,d,b,v,c){for(let i=0;i<b;i++){let a=Math.max(0,v-Math.min(i,b-1-i));rect(x+a,y+i,d-2*a,1,c)}}
function poly(pts,c){for(let y=0;y<h;y++){
 let cuts=[]
 for(let i=0;i<pts.length;i++){let [x1,y1]=pts[i],[x2,y2]=pts[(i+1)%pts.length];if((y1<=y&&y<y2)||(y2<=y&&y<y1))cuts.push(Math.round(x1+(y-y1)*(x2-x1)/(y2-y1)))}
 cuts.sort((a,b)=>a-b);for(let i=0;i<cuts.length;i+=2)rect(cuts[i],y,cuts[i+1]-cuts[i],1,c)
}}
const star=(x,y,d,color)=>{for(let i=-d;i<=d;i++){let j=i===0?d:Math.round(d*.54/(1+Math.abs(i)**1.8));rect(x-j,y+i,2*j+1,1,color)}}
let seed=251;function rn(m){seed=(1664525*seed+1013904223)>>>0;return Math.floor(seed*m/4294967296)}

// Clamshell bottom and hinge
cham(4,60,96,42,6,k)
cham(6,62,92,38,5,0x6d214b)
cham(6,65,92,32,4,0xa52246)
rect(11,96,83,1,0xe54451)
poly([[16,55],[89,55],[100,86],[100,92],[94,97],[10,97],[4,92],[4,86]],k)
poly([[17,57],[88,57],[98,86],[98,91],[93,95],[11,95],[6,91],[6,86]],0xbe2448)
poly([[17,57],[88,57],[98,86],[98,90],[94,92],[10,92],[6,90],[6,86]],0xff7b74)
poly([[18,58],[87,58],[97,86],[97,89],[93,91],[11,91],[7,89],[7,86]],r)
rect(12,91,52,1,0xffbeb0)
cham(33,92,37,5,1,k);rect(36,93,31,1,0x53305a)
rect(16,97,5,1,0xfd6a63)
for(const x of [25,28,31])rect(x,97,1,2,k)

// Screen
cham(10,20,86,45,5,k);cham(12,22,82,41,4,0xfe6568)
cham(13,23,80,41,3,0xb62749)
cham(14,24,78,39,3,k)
cham(17,27,72,32,1,0x407bcf)
rect(17,36,72,22,0x6ad8f8);rect(17,47,72,12,0xb4fcf0)
for(const [x,y,a] of [[18,39,10],[68,43,12],[20,44,18],[70,34,17],[25,32,9]]){rect(x,y,a,2,0xedfff3);rect(x+3,y-2,4,2,0xedfff3)}
for(let x=17;x<89;x++){let t=54-Math.round(Math.sin(x*.32)*2)-rn(3);rect(x,t,1,59-t,0x4399be)}
for(const x of [15,70]){cham(x,59,21,7,2,k);rect(x+2,60,17,3,0xa73358);rect(x+2,60,17,1,0xff8a78)}

// Pad and buttons
cham(16,73,20,8,1,k);cham(22,68,8,17,1,k)
rect(17,74,18,4,0x614c77);rect(23,69,6,13,0x614c77)
rect(18,74,4,1,0xaba4c1);rect(24,69,4,1,0xaba4c1);rect(30,74,4,1,0xaba4c1)
rect(24,75,4,3,0x372f55)
for(let [x,y,c] of [[73,78,0xffba3a],[82,71,0x60e6d7]]){
 cham(x-5,y-4,11,11,3,k);cham(x-4,y-3,9,7,2,c);rect(x-2,y-3,4,1,0xfffbd1);rect(x-3,y+3,6,1,0x91446c)
}
for(let i=0;i<3;i++)rect(76+i*4,86,2,2,mauve)

// Floating grass block and a spring
poly([[22,42],[49,32],[82,40],[82,58],[52,70],[22,58]],k)
poly([[24,42],[52,50],[52,68],[24,57]],0x884358)
poly([[52,50],[80,42],[80,57],[52,68]],0x522d51)
for(let i=0;i<60;i++){
 let x=25+rn(52),y=49+rn(14)
 if(pixels[y*w+x]===0x884358||pixels[y*w+x]===0x522d51)rect(x,y,1+rn(3),1+rn(3),[0xcc7955,0x633057,0x3c2954][rn(3)])
}
poly([[22,40],[51,31],[82,40],[82,45],[52,56],[22,46]],0x22455a)
poly([[22,40],[51,31],[82,40],[82,43],[52,52],[22,44]],0x298962)
poly([[22,40],[51,31],[82,40],[52,49]],0x80d951)
for(let i=0;i<100;i++){
 let x=23+rn(55),y=34+rn(14)
 if(pixels[y*w+x]===0x80d951)rect(x,y,rn(3)+1,1,[0x48aa56,0xe0ee68,0xb8ee63][rn(3)])
}
for(let x=24;x<80;x+=3)rect(x,44+Math.floor((28-Math.abs(x-52))*.32),rn(2)+2,rn(4)+1,0x459754)
poly([[41,76],[55,71],[67,76],[68,86],[55,89],[36,85]],mauve)
poly([[41,74],[56,70],[67,75],[68,83],[55,87],[36,83]],0x21529a)
poly([[43,73],[56,70],[65,75],[66,82],[55,85],[38,82]],0x38b4e9)
poly([[50,39],[59,38],[68,44],[65,48],[63,77],[54,82],[46,77],[52,49],[55,46]],0x1b75c6)
poly([[50,39],[59,38],[68,44],[53,49],[55,45]],0x86fff1)
for(let i=0;i<14;i++){
 let x=52+i,y=49-Math.floor(i*.35)
 let co=[0x93fff2,0x34bde6,0x79ebf4,0x226fd3][rn(4)]
 for(;y<79;y++)p(x-Math.floor((y-47)*.13),y,co)
}
for(let i=0;i<34;i++)rect(40+rn(24),75+rn(9),1+rn(4),1,rn(2)?0xd6fff1:0x73f1fb)
for(let i=0;i<19;i++)rect(42+rn(23),56+rn(21),1,2+rn(3),0xc1fffb)

// Bloom and bark
poly([[29,40],[36,34],[34,17],[43,20],[43,30],[50,25],[51,28],[44,34],[48,41],[41,40],[39,43],[37,40]],k)
rect(37,26,4,13,0x753449);rect(37,29,1,9,0xcf7456);rect(35,37,3,2,0xb45845)
function leaves(x,y,d,b,palette){
 cham(x,y,d,b,3,palette[0]);cham(x+1,y+1,d-2,b-4,2,palette[1])
 cham(x+2,y+1,d-4,b-7,2,palette[2])
 for(let i=0;i<d*b/8;i++){
  let px=x+rn(d-3)+1,py=y+rn(b-4)+1
  rect(px,py,1+rn(3),1+rn(2),palette[Math.min(3,Math.floor((b+y-py)*2/b)+rn(3))])
 }
 for(let i=0;i<3;i++)rect(x+3+rn(d-8),y+2+rn(3),2,1,0xffefaa)
}
const cherry=[0x65264f,0xb33362,0xf45777,0xffaba1]
cham(18,15,22,16,4,k);cham(37,12,23,18,4,k);cham(25,5,26,18,4,k)
leaves(19,16,20,14,cherry);leaves(38,13,21,16,cherry);leaves(26,6,24,16,cherry);leaves(32,18,14,11,cherry)
for(const [x,y] of [[18,9],[14,13],[52,7],[24,32],[11,36],[64,14],[47,31],[56,25]]){rect(x,y,2,2,0xff6d91);p(x+2,y-1,0xffbfab)}
leaves(65,28,11,12,[0x184756,0x237866,0x54b744,0xc4de60])
for(let [x,y] of [[27,38],[45,39],[70,41],[31,41]]){rect(x,y,1,3,0x2f9061);rect(x-1,y-1,3,2,0xff3937);p(x,y-1,0xffea70)}
for(let [x,y] of [[5,47],[67,12],[87,6],[103,18],[92,48],[215,87],[114,95],[25,9],[58,33]]){
 star(x,y,4,0xffb541);star(x,y,2,0xfffee6)
}


// Letter outlines and their interior cutouts.
const forms={
D:[[[0,0],[14,0],[20,5],[20,19],[15,24],[0,24]],[[7,6],[11,6],[13,8],[13,16],[11,18],[7,18]]],
E:[[[2,0],[19,0],[19,6],[7,6],[7,9],[16,9],[16,14],[7,14],[7,18],[19,18],[19,24],[2,24],[0,22],[0,2]]],
X:[[[0,0],[8,0],[11,7],[15,0],[22,0],[15,12],[22,24],[14,24],[11,17],[7,24],[0,24],[7,12]]],
G:[[[5,0],[20,0],[20,6],[8,6],[6,8],[6,17],[8,19],[14,19],[14,15],[10,15],[10,10],[20,10],[20,20],[16,24],[4,24],[0,20],[0,5]]],
A:[[[0,24],[0,9],[6,0],[16,0],[21,9],[21,24],[14,24],[14,19],[7,19],[7,24]],[[7,13],[14,13],[12,6],[9,6]]],
M:[[[0,24],[0,0],[7,0],[12,9],[17,0],[24,0],[24,24],[18,24],[18,11],[12,20],[6,11],[6,24]]],
S:[[[4,0],[19,0],[19,6],[7,6],[7,9],[15,9],[20,13],[20,20],[16,24],[0,24],[0,18],[13,18],[13,15],[4,15],[0,11],[0,4]]]
}
function letter(name,x,y,scale,warm){
 const buf=pixels.slice()
 pixels.fill(0)
 for(let i=0;i<forms[name].length;i++)poly(forms[name][i].map(([a,b])=>[Math.round(x+(a+(24-b)*.18)*scale),Math.round(y+b*scale)]),i?0:1)
 let orig=pixels.slice();pixels.set(buf)
 let coords=[]
 for(let j=0;j<h;j++)for(let i=0;i<w;i++){
  let at=j*w+i
  if(!orig[at])continue
  let diff=(j-y)/scale,a=warm?[0xfffdd3,0xffec87,0xffcf4a,0xffa52c,0xfa7927]:[0xffffff,0xeafffb,0xa6f5fa,0x5edaed,0x339cca]
  let c=a[diff<5?1:diff<13?2:3]
  if(!orig[at+w]||!orig[at+1])c=a[4]
  else if(!orig[at-w]||!orig[at-1])c=a[0]
  else if(!orig[at-2*w]&&diff<7)c=a[0]
  coords.push([i,j,c])
 }
 return coords
}
let big=[...letter('D',98,14,1.49,true),...letter('E',132,14,1.49,true),...letter('X',164,14,1.49,true)]
let small=[...letter('G',90,57,1,false),...letter('A',113,57,1,false),...letter('M',137,57,1,false),...letter('E',164,57,1,false),...letter('S',186,57,1,false)].map(([x,y,c])=>[x+3,y,c])
for(let offset=6;offset>=0;offset--)for(let [x,y] of big.concat(small)){
 rect(x-3,y-3+offset,7,7,k)
 rect(x-4,y-2+offset,9,5,k)
}
for(let [pts,sh1,sh2] of [[big,0x9e2843,0xe44535],[small,0x353b86,0x2475b5]]){
 for(let j=5;j>=1;j--)for(let [x,y] of pts)p(x,y+j,j>2?sh1:sh2)
 for(let [x,y,c] of pts)p(x,y,c)
}
for(let [x,y] of [[110,15],[176,15],[104,58],[199,58],[220,50],[75,19],[137,95]]){
 star(x,y,3,0xffffe7)
}


// Emit PNG chunks with a checksum for each one.
const crc=bytes=>{
  let c=0xffffffff
  for(const b of bytes){c^=b;for(let n=0;n<8;n++)c=(c>>>1)^((c&1)?0xedb88320:0)}
  return (c^0xffffffff)>>>0
}
function chunk(type,data){
  const out=Buffer.alloc(data.length+12)
  out.writeUInt32BE(data.length)
  out.write(type,4)
  data.copy(out,8)
  out.writeUInt32BE(crc(out.subarray(4,-4)),out.length-4)
  return out
}
function png(scale){
  const width=w*scale,height=h*scale,header=Buffer.alloc(13)
  header.writeUInt32BE(width);header.writeUInt32BE(height,4)
  header[8]=8;header[9]=6
  const raw=Buffer.alloc(height*(4*width+1))
  for(let y=0;y<height;y++)for(let x=0;x<width;x++){
    const p=pixels[Math.floor(y/scale)*w+Math.floor(x/scale)]
    if(p)raw.writeUInt32BE(p*256+255,y*(4*width+1)+1+x*4)
  }
  return Buffer.concat([Buffer.from('89504e470d0a1a0a','hex'),chunk('IHDR',header),chunk('IDAT',deflateSync(raw)),chunk('IEND',Buffer.alloc(0))])
}
writeFileSync(new URL('../docs/images/dex-island.png',import.meta.url),png(4))
