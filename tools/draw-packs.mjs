// Original pixel art for Vision. Run with Node 22+ and Python 3 with Pillow from the project root.
// All sprites are drawn here, with no source images or downloads.
import {mkdirSync, writeFileSync, mkdtempSync, rmSync} from "node:fs"
import {tmpdir} from "node:os"
import {execFileSync} from "node:child_process"
import {deflateSync, crc32} from "node:zlib"
const dir="src/main/resources/visionmod/packs"
mkdirSync(dir,{recursive:true})
const root=mkdtempSync(tmpdir()+"/vision-art-")
const gear=mkdtempSync(tmpdir()+"/vision-gear-")
execFileSync("python3",["tools/generate_vision_inventories.py","--out",gear])
execFileSync("python3",["tools/generate_vision_armor.py","--output",gear])
for(const type of ["items","models/item"])mkdirSync(root+"/assets/minecraft/"+type,{recursive:true})
const styles=[
 ["Aurora","59ffe5","6382ff","211952","b7f5ff","5e96aa"],
 ["Sakura","ff86c5","ffe7ab","511838","fff0fa","f5a1b5"],
 ["Ember","ff6320","ffd239","401528","ffe8a5","c0653b"],
 ["Abyss","627dff","26e4ff","100f37","d9fffa","42568d"],
 ["Jade","40e578","fcba48","133537","eeffd4","629b69"],
 ["Solar","ffcc42","fff2b0","573026","ffffee","efb864"],
 ["Glacier","71caff","cbeaff","243862","ffffff","a2c9db"],
 ["Amethyst","b257ff","ff639e","260b48","ffe2ff","9265bc"],
 ["Eclipse","ff284b","ad99b4","230f23","ffc8a7","703b51"],
 ["Mirage","36cff6","ff9746","18254a","efffff","c18b71"]
]
const metals={diamond:"43ffe9",netherite:"584963",iron:"eff0fb",golden:"ffcc30",copper:"ed793b",stone:"9696a7",wooden:"bc794a"}
const woods={oak:"af7e49",spruce:"76482b",birch:"e5ca87",dark_oak:"513120",acacia:"c46035",jungle:"ad6050",mangrove:"87332c",cherry:"ffbec2",pale_oak:"e1dace",crimson:"842c51",warped:"23817a",bamboo:"eac255"}
const rgb=s=>[0,2,4].map(i=>parseInt(s.slice(i,i+2),16))
const mix=(a,b,t)=>a.map((v,i)=>Math.round(v+(b[i]-v)*Math.max(0,Math.min(1,t))))
const white=[255,255,255],black=[0,0,0]
const shade=(a,v)=>mix(a,v>=0?white:black,Math.abs(v))
const int=v=>{let b=Buffer.alloc(4);b.writeUInt32BE(v>>>0);return b}
function chunk(type,buf){
 let body=Buffer.concat([Buffer.from(type),buf])
 return Buffer.concat([int(buf.length),body,int(crc32(body))])
}
function draw(path,size,pixel,border){
 const data=Buffer.alloc(size*(4*size+1))
 const grid=Array.from({length:size},(_,y)=>Array.from({length:size},(_,x)=>pixel(x,y)))
 for(let y=0;y<size;y++)for(let x=0;x<size;x++){
  let p=grid[y][x]
  if(border&&!p&&(grid[y][x+1]||grid[y][x-1]||grid[y+1]?.[x]||grid[y-1]?.[x]))p=border
  if(p)data.set([...p,255],y*(4*size+1)+4*x+1)
 }
 const png=Buffer.concat([Buffer.from("89504e470d0a1a0a","hex"),
 chunk("IHDR",Buffer.concat([int(size),int(size),Buffer.from([8,6,0,0,0])])),
 chunk("IDAT",deflateSync(data,{level:9})),chunk("IEND",Buffer.alloc(0))])
 writeFileSync(root+"/assets/minecraft/textures/"+path+".png",png)
}
for(const type of ["item","block"])mkdirSync(root+"/assets/minecraft/textures/"+type,{recursive:true})
for(const [id,[name,...colors]] of styles.entries()){
 const [gem,metal,ink,light,woodTint]=colors.map(rgb)
 const noise=(x,y,n=16)=>{let a=Math.sin(((x+n)%n)*218.1+((y+n)%n)*482.17+id*723.19)*87493.31;return a-Math.floor(a)}
 const bright=shade(gem,.38)
 function tool(type,material="diamond"){
  const head=mix(gem,rgb(metals[material]),({diamond:0,netherite:.43,iron:.68,golden:.8})[material]??.84)
  const iron=mix(ink,metal,.82)
  const key=type==="mace"?"mace":material+"_"+type
  draw("item/"+key,32,(x,y)=>{
   if(Math.min(x,y,31-x,31-y)<1)return
   // The handle runs along the diagonal. u is length, v is signed width.
   let u=x+31-y,v=x+y-31,a=Math.abs(v)
   if(u<3)return
   if(u<=8&&a<=Math.min(u-2,9-u))return u===5?light:u>6?iron:gem
   const hilt=(u%5<2)?metal:(v<0?mix(ink,metal,.51):shade(ink,.11))
   if(type==="sword"){
    let guard=[11,9,10,9,10,12,8,11,10,9][id]
    let curve=[1,-1,1,1,-1,1,0,1,-1,-1][id]
    let gy=17+curve*Math.floor(a/3)
    if(Math.abs(u-18)+a<=4)return Math.abs(u-18)+a<=1?white:a<3?gem:ink
    if(a<=guard&&Math.abs(u-gy)<=(a===guard-1?3:2))return u>gy?light:u===gy?metal:mix(ink,metal,.65)
    if(u<19)return a<=2?hilt:undefined
    const end=[57,54,49,60,55,53,58,51,54,56][id]
    if(u>end)return
    let r=end-u
    if(id===1||id===4||id===9)v+=Math.max(0,Math.floor((u-33)/6))*(id===4?-1:1)
    a=Math.abs(v)
    let w=[4,3,6,2,4,5,4,5,6,4][id]
    if(id===2&&u%10<4)w-=2
    if(id===3&&u<30)w=4
    if(id===5&&u>33)w+=2
    if(id===6&&u%12<3)w+=1
    if(id===7&&Math.abs(u-37)<6)w+=2
    if(id===8&&u>36)w-=2
    if(id===9&&v>2&&u%12<6)w+=2
    w=Math.min(w,Math.ceil(r*(id===2?1.8:.62)))
    if(a>w||id===8&&v===0&&u>32&&u<50)return
    if((u===28||u===36||u===44)&&v===0)return light
    if(v<=1-w)return light
    if(v>=w-1)return mix(head,ink,.5)
    if(v===0&&u<end-9)return mix(head,ink,.37)
    return shade(head,(v<0?.29:-.08)+.26*(r<6||Math.abs(r-13)<2)-Math.max(0,(30-u)/33))
   }
   if(type==="mace"){
    let q=Math.abs(u-39)
    let outer=[12,11,13,12,11,12,10,11,12,11][id]
    const edge=[Math.max(q,a),q+a*.42,Math.max(q*.86,a),q+a*.58,Math.sqrt(q*q+a*a),Math.max(q*.88,a*1.1),q+a*.52,Math.max(q,a*.85),Math.max(q,a),Math.hypot(q*.9,a)][id]
    if(q+a<6)return q+a<2?white:q+a<4?gem:ink
    if(id%3===0&&q<5&&a<16-q)return a>10?light:gem
    if(id%3===1&&q>4&&a>5&&a<15&&q<14&&Math.abs(a-q)<3)return bright
    if(edge<=outer){
     if(id%3===2&&q<4)return v<0?bright:gem
     if(edge>outer-2)return v<0||u>44?light:metal
     if(edge>outer-4||a===7)return mix(gem,ink,.25)
     if(q===6||a===6)return iron
     return mix(ink,metal,v<0?.55:.24)
    }
    if(u>49&&a<56-u)return gem
    if(u<37&&a<=((u>16&&u<21)?4:2))return u<21?hilt:iron
    return
   }
   if(type==="axe"&&u>30&&u<50&&v<=5&&v>=-14){
    if(u<34&&v>-7)return
    if(u>45&&v<-8&&u>46)return
    if(v<-10||u<34)return v<-12?light:head
    if(v<0)return v<-7?shade(head,-.21):mix(ink,head,.74)
    return v===0?metal:head
   }
   if(type==="pickaxe"&&a<=17){
    let d=u-45+Math.floor(v*v/28)
    if(Math.abs(d)<=(a>12?1:3))return d>1?light:d<0?shade(head,-.32):head
   }
   if(a<=2&&u<49)return u>40?metal:hilt
  },ink)
 }
 for(let material in metals)for(let type of ["sword","axe","pickaxe"])tool(type,material)
 tool("mace")
 // Faceted crystal hammer for held views. Its flat sprite stays legible at 16px.
 const head=mix(ink,metal,.42), steel=mix(metal,light,.28)
 const swatches=[ink,head,metal,steel,gem,bright,light,shade(ink,.17)]
 draw("item/vision_mace",32,(x,y)=>{
  const t=(x>>3)+4*((y>>3)%2),u=x%8,v=y%8
  if(y>=16){
   const d=Math.abs(3.5-u)+Math.abs(3.5-v)
   if(d<=1)return light
   if(d<=3)return (u+v)<7?bright:gem
   if(d<=4)return ink
   if(d<=5)return metal
   return shade(head,(3-v)/20)
  }
  return shade(swatches[t],(v===0?.19:v===7?-.23:u===0?.07:0)+.07*(noise(x,y)-.5))
 })
 const shape=[]
 function cuboid(a,b,t){
  const u=(t%4)*4,v=Math.floor(t/4)*4
  const side={uv:[u,v,u+4,v+4],texture:"#metal"}
  shape.push({from:a,to:b,faces:Object.fromEntries(["north","east","south","west","up","down"].map(face=>[face,side]))})
 }
 function ring(r,bottom,top,t){
  cuboid([8-r,bottom,8-r],[8+r,top,8+r],t)
 }
 ring(1.05,0,13,1)
 ring(1.5,-.4,.6,2)
 ring(1.25,-1,-.4,4)
 for(let j=0;j<5;j++)ring(1.13,1.3+j*1.6,2.1+j*1.6,7)
 ring(1.4,8.7,9.6,4)
 ring(1.65,9.6,10.4,3)
 ring(2.4,10.4,11.3,1)
 ring(3.45,11.3,12.1,2)
 ring(3.9,12.1,16.9,8)
 ring(3.45,16.9,17.7,2)
 ring(2.5,17.7,18.3,7)
 ring(1.75,18.3,19.1,4)
 ring(.9,19.1,19.6,5)
 for(const x of [3.7,10.3])for(const z of [3.7,10.3]){
  cuboid([x,12.2,z],[x+2,16.8,z+2],7)
  cuboid([x-.2,12.3,z-.2],[x+2.2,16.7,z+2.2],1)
  cuboid([x-.3,14,z-.3],[x+2.3,15,z+2.3],4)
  for(const y of [11.4,16.8])cuboid([x,y,z],[x+2,y+.8,z+2],3)
 }
 const display={}
 for(const hand of ["righthand","lefthand"]){
  display["firstperson_"+hand]={rotation:[0,28,8],translation:[1.35,2.2,-1.7],scale:[.45,.45,.45]}
  display["thirdperson_"+hand]={rotation:[56,0,0],translation:[0,1.2,1.8],scale:[.8,.8,.8]}
 }
 const clientModel=(model)=>({type:"minecraft:model",model:"minecraft:item/"+model})
 const item={model:{type:"minecraft:select",property:"minecraft:display_context",
  cases:[{when:["firstperson_righthand","firstperson_lefthand","thirdperson_righthand","thirdperson_lefthand"],model:clientModel("vision_mace")}],
  fallback:clientModel("mace")}}
 writeFileSync(root+"/assets/minecraft/items/mace.json",JSON.stringify(item))
 writeFileSync(root+"/assets/minecraft/models/item/vision_mace.json",JSON.stringify({
  textures:{metal:"minecraft:item/vision_mace",particle:"#metal"},elements:shape,display
 }))
 for(let key of ["ender_pearl","wind_charge","totem_of_undying","golden_apple","end_crystal"]){
  draw("item/"+key,32,(x,y)=>{
   let dx=x-15.5,dy=y-15.5,a=Math.abs(dx),b=Math.abs(dy),r=Math.hypot(dx,dy)
   if(key==="totem_of_undying"){
    if(y<4||y>28)return
    if(y<14&&a<6)return y===10&&a>1&&a<4?ink:y<7||a>4?metal:light
    if(y<14&&a<9&&y>5&&Math.abs(a+y-15)<2)return gem
    if(y>=14&&a<5&&y<29-a)return Math.abs(y-18)+a<4?gem:y<23?metal:bright
    if(y>=13&&y<26&&a>5&&a<14&&y+a<31&&y+a>22)return (y+a)%4<2?gem:light
    return
   }
   if(key==="golden_apple"){
    if(y<9&&Math.abs(dx+y-7)<2)return metal
    if(y<9&&Math.hypot(dx+3,y-6)<3)return gem
    if(Math.hypot(a-4,dy-2)>8.9&&Math.hypot(a-3,dy-6)>6)return
    return mix(rgb("ffc133"),dy>4?rgb("dd6725"):light,Math.abs(dx+7)<2&&b<3?1:b/12)
   }
   if(key==="end_crystal"){
    if(a+b>14&&Math.max(a,b)<11)return a+b>18?metal:undefined
    if(a+b>13)return
    return a+b>10?light:a+b>8?ink:mix(gem,white,Math.max(0,1-r/5))
   }
   if(key==="wind_charge"){
    let angle=Math.atan2(dx,dy)+r*.26
    if(r>13||r>5&&Math.cos(3*angle)<-.15)return
    return mix(gem,white,r<6?.9:(Math.sin(3*angle)+1)/2)
   }
   if(r>12)return
   if(a<1.6&&b<7||a<4&&b<2)return light
   if(Math.hypot(dx+5,dy+6)<2.6)return white
   return r>10?mix(ink,gem,.64):r>8?bright:mix(ink,gem,.55-.02*dy-.025*dx)
  },ink)
 }
 const contrast=[.77,.5,1.05,1,.85,.68,.55,1.05,1.18,.87][id]
 const rock=mix(rgb("827e82"),woodTint,.48)
 const dirt=mix(rgb("916043"),woodTint,.32)
 function terrain(key,base,fn){
  draw("block/"+key,16,(x,y)=>shade(base,contrast*(fn(x,y)+.056*(noise(x,y)-.5))))
 }
 function bricks(x,y,w,h){
  const u=(x+Math.floor(y/h)*w/2)%w,v=y%h
  return u===0||v===0?-.41:u===1||v===1?.16:v===h-1?-.12:.12*(noise(x-u,y-v)-.5)
 }
 function cells(x,y,scale){
  let a=99,b=99,t=0
  for(let i=-1;i<=1;i++)for(let j=-1;j<=1;j++){
   let u=(Math.floor(x/scale)+i)*scale,v=(Math.floor(y/scale)+j)*scale
   let dx=x-u-scale*noise(u+7,v),dy=y-v-scale*noise(u,v+5)
   let r=Math.hypot(dx,dy)
   if(r<a){b=a;a=r;t=.3*(noise(u,v)-.5)-.12*dy/scale}
   else b=Math.min(b,r)
  }
  return b-a<.53?-.38:b-a<1.2?t+.1:t
 }
 terrain("stone",rock,(x,y)=>[.13*(noise(x>>1,y>>1)-.5),bricks(x,y,8,8)*.5,cells(x,y,8)*.6,
   .12*Math.floor((y+2*Math.sin(x*.785))/4)/4-.1,.22*(noise(x>>2,y>>1)-.5),bricks(x,y,8,4)*.68,
   .14*Math.sin(Math.floor((x+y)%16/4)*1.57),cells(x,y,4)*.65,.21*(noise(x>>1,y>>1)-.5),bricks(x,y,16,8)*.63][id])
 terrain("stone_bricks",rock,(x,y)=>bricks(x,y,id%2?8:16,id%3?4:8))
 terrain("cobblestone",shade(rock,-.1),(x,y)=>cells(x,y,id%2?4:8))
 terrain("sand",mix(rgb("ecd599"),woodTint,.18),(x,y)=>.1*(noise(x>>1,y)-.5))
 const soil=(x,y)=>.21*(noise(x>>1,y>>1)-.5)+(noise(x+2,y)>.93?.27:0)+(noise(x,y)>.84?-.19:0)
 terrain("dirt",dirt,soil)
 terrain("grass_block_side",dirt,(x,y)=>y<4?soil(x,y)-.15:soil(x,y))
 terrain("grass_block_top",rgb("afafaf"),(x,y)=>.23*(noise(x,y>>1)-.5))
 draw("block/grass_block_side_overlay",16,(x,y)=>y<3+Math.floor(noise(x>>1,7)*3)?shade(rgb("aaaaaa"),.16*(noise(x,y)-.5)-y*.04):undefined)
 for(const [tree,color] of Object.entries(woods)){
  const base=mix(rgb(color),woodTint,.31)
  terrain(tree+"_planks",base,(x,y)=>{
   let h=[4,8,4,4,4,8,4,8,4,4][id],v=y%h,u=(x+(y-v)+id)%16
   if(u===0||v===0)return -.32
   if(u===1&&v===1&&id%2)return -.39
   let grain=.15*(noise(x>>2,y)-.5)
   return (v===1?.15:v===h-1?-.1:0)+grain+.12*(noise(y-v,4)-.5)
  })
  let log=tree+(['crimson','warped'].includes(tree)?'_stem':tree==='bamboo'?'_block':'_log')
  let bark=tree==="birch"?shade(base,.35):shade(base,-.33)
  terrain(log,bark,(x,y)=>{
   let v=noise(x>>1,y>>2)
   if(tree==="birch"&&noise(x>>2,y)>.93)return -.73
   return (x%(3+id%2)===0?-.24:.07)+.35*(v-.5)+.1*Math.sin(x*3.14/4)
  })
  terrain(log+"_top",base,(x,y)=>{
   let r=Math.max(Math.abs(x-7.5),Math.abs(y-7.5))
   return r>6?-.43:r%2<1?-.16:.08
  })
 }
 writeFileSync(root+"/pack.mcmeta",JSON.stringify({pack:{description:"Vision · "+name,min_format:75,max_format:75}}))
 execFileSync("python3",["-c",`import sys,zipfile,pathlib
root=pathlib.Path(sys.argv[1])
with zipfile.ZipFile(sys.argv[2],"w") as z:
 for folder in (root,pathlib.Path(sys.argv[3])):
  for p in sorted(folder.rglob("*")):
   if p.is_file(): z.writestr(zipfile.ZipInfo(p.relative_to(folder).as_posix()),p.read_bytes(),zipfile.ZIP_DEFLATED)`,root,dir+"/"+name+".zip",gear+"/"+name])
}
rmSync(root,{recursive:true})
rmSync(gear,{recursive:true})
