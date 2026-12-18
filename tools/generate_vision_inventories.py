"""Generate original Vision 1.21.11 inventory textures. Run with Python 3 + Pillow.
Only numeric GUI coordinates come from the client. No source artwork is required.
"""
from argparse import ArgumentParser
from pathlib import Path
from math import sin, hypot
from random import Random

from PIL import Image, ImageDraw

OUTPUT = Path(__file__).resolve().parents[1] / "src/main/resources/visionmod/inventory"
# Accent, horizon, midnight, starlight. Matches draw-packs.mjs.
STYLES = {
    "Aurora":   "59ffe5 6382ff 211952 b7f5ff",
    "Sakura":   "ff86c5 ffe7ab 511838 fff0fa",
    "Ember":    "ff6320 ffd239 401528 ffe8a5",
    "Abyss":    "627dff 26e4ff 100f37 d9fffa",
    "Jade":     "40e578 fcba48 133537 eeffd4",
    "Solar":    "ffcc42 fff2b0 573026 ffffee",
    "Glacier":  "71caff cbeaff 243862 ffffff",
    "Amethyst": "b257ff ff639e 260b48 ffe2ff",
    "Eclipse":  "ff284b ad99b4 230f23 ffc8a7",
    "Mirage":   "36cff6 ff9746 18254a efffff",
}
WHITE = (255, 255, 255)


def mix(a, b, amount):
    amount = max(0, min(1, amount))
    return tuple(round(x+(y-x)*amount) for x,y in zip(a,b))


def box(draw, x, y, w, h, color, chamfer=0):
    if not chamfer:
        draw.rectangle((x,y,x+w-1,y+h-1), fill=color)
    else:
        draw.polygon([(x+chamfer,y),(x+w-1-chamfer,y),(x+w-1,y+chamfer),
                      (x+w-1,y+h-1-chamfer),(x+w-1-chamfer,y+h-1),
                      (x+chamfer,y+h-1),(x,y+h-1-chamfer),(x,y+chamfer)],fill=color)


class Theme:
    def __init__(self,name,seed,output):
        self.root = output / name / "assets/minecraft/textures/gui"
        self.gem,self.sky,self.night,self.light = [tuple(bytes.fromhex(c)) for c in STYLES[name].split()]
        self.seed = seed
        self.edge = mix((4,7,17),self.night,.25)
        self.slate = mix((42,49,67), self.night,.44)
        self.tint = mix(self.slate,self.gem,.30)
        self.snow = mix(self.light,WHITE,.69)

    def save(self,sheet,path):
        dst = self.root / (path+".png")
        dst.parent.mkdir(parents=True,exist_ok=True)
        sheet.save(dst,optimize=True)

    def panel(self,width,height):
        sheet = Image.new("RGBA",(256,256))
        d = ImageDraw.Draw(sheet)
        box(d,0,0,width,height,self.edge,4)
        box(d,1,1,width-2,height-2,self.tint,3)
        box(d,2,2,width-4,height-4,self.edge,3)
        box(d,3,3,width-6,height-6,self.slate,2)
        for x in range(5,width-5):
            hue = mix(self.gem,self.sky,(x-5)/(width-10))
            d.point((x,1),hue)
            d.point((x,height-2),mix(hue,self.night,.35))
        for x in (2,width-3):
            for y in (4,height-5):
                d.point((x,y),self.light)
        return sheet,d

    def banner(self,d,x,y,w):
        # Support charcoal vanilla titles and white titles forced by some PvP packs.
        hue = mix(self.gem,self.snow,.52)
        mid = round(.2126*hue[0]+.7152*hue[1]+.0722*hue[2])
        box(d,x,y,w,12,tuple(148+round((c-mid)*.52) for c in hue),2)
        d.line((x+2,y,x+w-3,y),self.snow)
        d.line((x+2,y+11,x+w-3,y+11),mix(self.snow,self.sky,.37))
        for i in range(3):
            d.line((x+w-12+i*3,y+9,x+w-8+i*3,y+2),mix(self.gem,self.snow,.54-i*.13))

    def slot(self,d,x,y,selected=False):
        # x and y are the 16x16 icon origin, one pixel inside the bevel.
        box(d,x-1,y-1,18,18,self.edge,1)
        box(d,x,y,16,16,mix(self.slate,self.gem,.12 if selected else .065))
        box(d,x,y+12,16,4,mix(self.slate,self.gem,.16 if selected else .09))
        d.line((x,y+16,x+15,y+16),mix(self.slate,self.gem,.43 if selected else .22))
        d.line((x+16,y,x+16,y+15),mix(self.slate,self.gem,.18))
        if selected:
            d.line((x+6,y+16,x+9,y+16),self.gem)

    def grid(self,d,x,y,cols,rows,selected=False):
        for j in range(rows):
            for i in range(cols):
                self.slot(d,x+18*i,y+18*j,selected)

    def vista(self,d,x,y,w,h,sun=(.82,.35)):
        # A tiny night panorama of a mountain lake, with a different skyline per theme.
        rng=Random(self.seed)
        sunx,suny,r = sun[0]*w,sun[1]*h,max(4,round(h*.15))
        water = round(h*.84)
        dusk = mix(self.gem,self.sky,.45)
        for j in range(h):
            t=j/h
            c=mix(self.edge,self.night,min(1,t*3))
            if t>.24:
                c=mix(c,dusk,(t-.24)*1.32)
            if j>=water:
                c=mix(self.night,dusk,.65-(t-.84)*3)
            d.line((x,y+j,x+w-1,y+j),c)
        for j in range(w*h//145):
            u,v=rng.randrange(1,w-1),rng.randrange(1,max(2,round(h*.48)))
            c=mix(self.night,self.light,rng.uniform(.25,.86))
            d.point((x+u,y+v),c)
            if j%13==0:
                d.line((x+u-1,y+v,x+u+1,y+v),c)
                d.line((x+u,y+v-1,x+u,y+v+1),c)
                d.point((x+u,y+v),WHITE)
        for j in range(-r-3,r+4):
            for i in range(-r-3,r+4):
                u,v=round(sunx)+i,round(suny)+j
                if not (0<=u<w and 0<=v<h): continue
                dist=hypot(i,j)
                if dist>r+2: continue
                c=mix(self.light,self.sky,.18+.22*j/r)
                if dist>r: c=mix(self.night,dusk,.58 if dist<=r+1 else .27)
                elif self.seed in (0,1,4,7) and hypot(i-r*.45,j+r*.32)<r*.83: c=self.night
                elif self.seed==8 and dist<r-.7: c=self.edge
                elif self.seed in (2,5,9) and j>0 and j%3==0: c=self.sky
                d.point((x+u,y+v),c)
        for layer in range(3):
            period = max(9,int(w*.23)-layer*4)
            peaks = [rng.random() for _ in range(w//period+3)]
            for i in range(w):
                k,z=divmod(i,period)
                t=z/period
                elevation=(1-t)*peaks[k]+t*peaks[k+1]
                ridge = .34-layer*.11
                altitude=(ridge*elevation+.04*sin(.26*i+layer)+.02*rng.random())*(.28+abs(i/w-.78)*1.8)
                top=max(0,round(water-h*(altitude+.04*(2-layer))))
                if top>=water: continue
                tint = (.48,.23,.06)[layer]
                c=mix(self.edge,self.sky,tint+.02*(i%3))
                d.line((x+i,y+top,x+i,y+water-1),c)
                if z<period//2 and layer==0:
                    d.point((x+i,y+top),mix(self.sky,self.light,.39))
        for j in range(w*h//130):
            u,v=rng.randrange(2,w-3),rng.randrange(water,h)
            c=mix(self.night,dusk,rng.uniform(.12,.48))
            if abs(u-sunx)<r*.8: c=mix(dusk,self.light,.54)
            d.line((x+u,y+v,x+u+2,y+v),c)

    def arrow(self,d,x,y,width):
        for j in range(-6,7):
            left=0 if abs(j)<=1 else width-8
            d.line((x+left,y+j,x+width-1-abs(j),y+j),self.gem if j>=0 else self.light)

    def container(self,kind):
        h={"generic_54":222,"hopper":133}.get(kind,166)
        sheet,d=self.panel(176,h)
        # Shared bottom slice starts at v=126 for any number of chest rows.
        slots=h-82
        if kind=="inventory":
            self.vista(d,5,5,166,75,sun=(.45,.22))
            self.banner(d,94,4,78)
            self.grid(d,8,8,1,4)
            self.slot(d,77,62)
            self.grid(d,98,18,2,2)
            self.slot(d,154,28,True)
            self.arrow(d,135,35,16)
        else:
            self.banner(d,5,4,166)
            self.banner(d,5,slots-14,166)
            if kind in ("generic_54","shulker_box"):
                self.grid(d,8,18,9,6 if kind=="generic_54" else 3)
            elif kind=="hopper":
                self.grid(d,44,20,5,1)
            else:
                self.vista(d,5,16,166,54)
                if kind=="crafting_table":
                    self.grid(d,30,17,3,3)
                    self.slot(d,124,35,True)
                    self.arrow(d,94,43,21)
                elif kind=="dispenser":
                    self.grid(d,62,17,3,3)
                elif kind in ("furnace","blast_furnace","smoker"):
                    self.slot(d,56,17)
                    self.slot(d,56,53)
                    self.slot(d,116,35,True)
                    self.arrow(d,79,42,23)
                    # Leave the progress sprites and their dynamic masking to the game.
                    d.polygon([(56,46),(59,40),(60,44),(64,36),(69,45),(66,49),(59,49)],fill=self.slate)
        self.grid(d,8,slots,9,3)
        self.grid(d,8,slots+58,9,1,True)
        self.save(sheet,"container/"+kind)

    def creative(self,kind):
        sheet,d=self.panel(195,136)
        if kind=="inventory":
            self.vista(d,5,4,185,48)
            for x in (54,108):
                for y in (6,33): self.slot(d,x,y)
            self.slot(d,35,20)
            self.grid(d,9,54,9,3)
            self.slot(d,173,112)
            for u in (-1,1):
                d.line((181-4*u,116,181+4*u,124),self.gem,2)
        else:
            self.banner(d,5,4,185)
            if kind=="item_search": box(d,80,4,85,12,self.edge,1)
            self.grid(d,9,18,9,5)
            box(d,174,17,14,90,self.edge,2)
        self.grid(d,9,112,9,1,True)
        self.save(sheet,"container/creative_inventory/tab_"+kind)

    def hud(self):
        for name,w,h,x0,y0,n in (("hotbar",182,22,0,0,9),("hotbar_offhand_left",29,24,0,1,1),
                                  ("hotbar_offhand_right",29,24,7,1,1)):
            sheet=Image.new("RGBA",(w,h))
            d=ImageDraw.Draw(sheet)
            box(d,x0,y0,n*20+2,22,(*self.edge,230),3)
            for i in range(n):
                x=x0+2+i*20
                box(d,x,y0+2,18,18,(*self.slate,200),2)
                d.line((x+1,y0+19,x+16,y0+19),(*self.tint,230))
            self.save(sheet,"sprites/hud/"+name)
        sheet=Image.new("RGBA",(24,23))
        d=ImageDraw.Draw(sheet)
        for i,c in enumerate((self.edge,self.gem,self.light)):
            box(d,i,i,24-2*i,23-2*i,c,4-i)
        box(d,3,3,18,17,(*self.gem,34),1)
        d.line((9,1,14,1),WHITE)
        self.save(sheet,"sprites/hud/hotbar_selection")


if __name__=="__main__":
    parser = ArgumentParser(description=__doc__)
    parser.add_argument("--out", type=Path, default=OUTPUT, help="Parent of <Style>/assets/minecraft")
    args = parser.parse_args()
    for seed,style in enumerate(STYLES):
        t=Theme(style,seed,args.out)
        for kind in ("inventory","crafting_table","generic_54","shulker_box","furnace",
                     "smoker","blast_furnace","hopper","dispenser"):
            t.container(kind)
        for kind in ("inventory","items","item_search"):
            t.creative(kind)
        t.hud()
