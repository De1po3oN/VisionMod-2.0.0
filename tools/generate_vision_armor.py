"""Draw the original Vision armor sets. Run with Python 3 and Pillow.
No input images. Output is staged by style for inclusion in the built-in ZIPs.
"""
from pathlib import Path
from PIL import Image, ImageDraw, ImageFilter

ROOT = Path(__file__).resolve().parents[1] / 'src/main/resources/visionmod/armor'
# Main gem, secondary reflection, deep shadow, highlights and chest insignia.
STYLES = {
    'Aurora':   ('59ffe5', '6382ff', '211952', 'b7f5ff', '10387cfe7c381000'),
    'Sakura':   ('ff86c5', 'ffe7ab', '511838', 'fff0fa', '0066ffff7e3c1800'),
    'Ember':    ('ff6320', 'ffd239', '401528', 'ffe8a5', '08182c6c7e7e3c18'),
    'Abyss':    ('627dff', '26e4ff', '100f37', 'd9fffa', '003c66c3ff663c00'),
    'Jade':     ('40e578', 'fcba48', '133537', 'eeffd4', '001e3e7e7c783040'),
    'Solar':    ('ffcc42', 'fff2b0', '573026', 'ffffee', '18183cffff3c1818'),
    'Glacier':  ('71caff', 'cbeaff', '243862', 'ffffff', '995a3cffFF3c5a99'),
    'Amethyst': ('b257ff', 'ff639e', '260b48', 'ffe2ff', '183c7eff7e3c1818'),
    'Eclipse':  ('ff284b', 'ad99b4', '230f23', 'ffc8a7', '1c30606060713e1c'),
    'Mirage':   ('36cff6', 'ff9746', '18254a', 'efffff', '00c3e7663c181800'),
}
# Material midtone, deep shade and tint weight. Leather retains its dye overlays.
MATERIALS = {
    'diamond':   ('2fd2de', '144878', .58),
    'netherite': ('493e58', '1d162a', .11),
    'iron':      ('cbd0df', '454e65', .09),
    'gold':      ('ffca36', '994c1a', .08),
    'copper':    ('e08350', '73333c', .08),
    'chainmail': ('778ea5', '263346', .08),
}


def rgb(value):
    return tuple(bytes.fromhex(value))


def mix(a, b, weight):
    return tuple(round(x+(y-x)*weight) for x,y in zip(a,b))


class Set:
    """A small shared color ramp gives the GUI and the equipment consistent lighting."""
    def __init__(self, style, material):
        gem, accent, ink, light, emblem = STYLES[style]
        gem, accent, ink, light = map(rgb,(gem,accent,ink,light))
        metal, dark, weight = MATERIALS[material]
        mid = mix(rgb(metal),gem,weight)
        low = mix(rgb(dark),ink,weight)
        top = mix(mid,light,.57 if material!='netherite' else .31)
        self.palette = [mix(ink,rgb('060615'),.69), mix(low,ink,.25),
                        mix(low,mid,.39), mix(low,mid,.71), mid, top,
                        mix(light,rgb('ffffff'),.63), mix(ink,accent,.65),
                        accent, gem, mix(gem,light,.54)]
        self.material = material
        self.emblem = bytes.fromhex(emblem)

    def start(self,w,h):
        self.image = Image.new("RGBA",(w,h))
        self.pen = ImageDraw.Draw(self.image)

    def fill(self,n,*points):
        self.pen.polygon(points,fill=self.palette[n])

    def line(self,n,*points):
        self.pen.line(points,fill=self.palette[n])

    def rect(self,n,x,y,r,b):
        self.pen.rectangle((x,y,r,b),fill=self.palette[n])

    def stamp(self,x,y):
        # A beveled enamel inlay, shared by the breastplate and the inventory sprite.
        for color,dx,dy in [(0,0,1),(0,-1,0),(0,1,0),(1,0,-1),(9,0,0)]:
            for j,row in enumerate(self.emblem):
                for i in range(8):
                    if row & (128>>i):
                        tone = color
                        if color==9:
                            tone = 10 if i+j<6 else 9 if i+j<10 else 8
                            if j==1 and i<=3: tone=6
                        self.pen.point((x+i+dx,y+j+dy),self.palette[tone])

    def linked(self,x,y,r,b):
        if self.material!='chainmail': return
        for j in range(y,b+1):
            for i in range(x,r+1):
                if not self.image.getpixel((i,j))[3]: continue
                if (i+j)%4==0:
                    self.pen.point((i,j),self.palette[5])
                elif (i-j)%4==2:
                    self.pen.point((i,j),(0,0,0,0))

    def outline(self):
        # Add an exterior stroke without filling the holes in chainmail.
        alpha=self.image.getchannel('A')
        stroke=alpha.filter(ImageFilter.MaxFilter(3))
        base=Image.new("RGBA",self.image.size,self.palette[0])
        base.putalpha(stroke)
        self.image=Image.alpha_composite(base,self.image)
        self.pen=ImageDraw.Draw(self.image)

    def helmet(self):
        self.start(32,32)
        self.fill(1,4,10,9,5,21,5,27,11,27,23,22,27,20,25,11,25,9,27,4,24)
        self.fill(4,4,10,9,5,21,5,27,11,27,15,20,13,16,16,5,14)
        self.fill(3,14,6,21,6,26,11,26,14,18,12)
        self.fill(5,5,10,10,5,15,5,12,8,7,13,5,13)
        self.line(6,5,11,10,6,14,6)
        self.fill(0,7,15,14,17,17,17,24,15,24,20,7,20)
        self.fill(2,8,20,23,20,21,24,10,24)
        self.rect(0,12,21,19,25)
        self.line(7,8,16,13,18,18,18,23,16)
        self.line(9,8,16,12,18)
        self.line(9,19,18,23,16)
        self.line(10,9,16,11,17)
        for flip in (False,True):
            x=lambda i:31-i if flip else i
            self.fill(3 if flip else 4,x(4),13,x(8),15,x(8),20,x(11),23,x(9),26,x(4),23)
            self.line(5,x(4),15,x(4),22,x(8),25)
            self.line(7,x(6),16,x(6),21,x(9),24)
            self.line(9,x(6),19,x(6),21,x(8),23)
            self.line(1,x(11),24,x(11),22,x(13),20,x(15),20)
            self.fill(3,x(10),24,x(14),20,x(15),20,x(15),26)
            self.line(5,x(11),23,x(14),20,x(15),20)
            self.line(0,x(13),23,x(13),24)
            self.line(7,x(5),11,x(12),13,x(15),16)
            self.line(9,x(5),10,x(12),12,x(15),15)
        self.fill(1,12,8,15,4,19,8,16,17)
        self.fill(8,13,8,15,5,18,8,16,14)
        self.fill(9,14,9,15,7,17,9,16,12)
        self.line(6,14,8,15,7)
        self.outline()
        self.linked(7,7,11,11)
        self.linked(20,7,24,11)
        return self.image

    def chestplate(self):
        self.start(32,32)
        self.fill(1,3,7,8,4,11,4,14,8,17,8,20,4,23,4,28,7,29,14,24,15,24,25,20,28,11,28,7,25,7,15,2,14)
        self.fill(3,8,8,15,12,23,8,23,25,20,27,11,27,8,25)
        for flip in (False,True):
            x=lambda i:31-i if flip else i
            self.fill(3 if flip else 4,x(7),8,x(11),6,x(15),11,x(15),19,x(8),16)
            self.line(5,x(9),8,x(13),11,x(15),11)
            for k in (0,4,8):
                self.line(1,x(8),16+k,x(15),19+k)
                self.line(5 if not flip else 4,x(8),17+k,x(15),20+k)
            self.fill(4 if not flip else 3,x(2),9,x(7),4,x(11),4,x(12),8,x(8),12,x(2),13)
            self.line(5,x(2),9,x(7),4,x(11),4)
            self.line(6,x(4),8,x(7),5,x(10),5)
            self.line(2,x(3),12,x(7),11,x(10),8)
            self.line(9,x(3),10,x(7),9,x(9),7)
            self.line(10,x(3),10,x(5),10)
            self.line(7,x(8),22,x(13),24)
            self.line(9,x(8),23,x(12),25)
            self.line(8,x(8),25,x(11),27)
        self.stamp(12,11)
        self.outline()
        self.linked(9,19,22,25)
        return self.image

    def leggings(self):
        self.start(32,32)
        self.rect(1,6,3,25,13)
        self.rect(4,6,3,25,5)
        self.line(5,6,3,21,3)
        self.line(6,7,3,10,3)
        for flip in (False,True):
            x=lambda i:31-i if flip else i
            self.fill(2,x(6),9,x(14),9,x(14),27,x(10),28,x(5),26)
            self.fill(3 if flip else 4,x(6),9,x(14),11,x(14),16,x(6),14)
            self.line(5,x(6),10,x(6),14)
            self.line(7,x(6),7,x(12),7)
            self.line(9,x(8),7,x(11),7)
            self.fill(4 if not flip else 3,x(5),16,x(9),14,x(13),17,x(13),21,x(9),23,x(5),21)
            self.line(5,x(5),17,x(9),15,x(12),17)
            self.line(6,x(5),17,x(7),16)
            self.line(9,x(6),18,x(9),20,x(12),18)
            self.line(7,x(6),19,x(9),21,x(12),19)
            self.line(5,x(6),24,x(12),26)
            self.line(1,x(5),26,x(10),28,x(14),27)
        self.fill(0,11,6,15,2,20,6,16,11)
        self.fill(8,12,6,15,3,19,6,16,10)
        self.fill(9,14,6,15,4,17,6,16,8)
        self.line(6,14,6,15,5)
        self.outline()
        self.linked(7,10,24,14)
        return self.image

    def boots(self):
        self.start(32,32)
        for flip in (False,True):
            x=lambda i:31-i if flip else i
            self.fill(1,x(6),6,x(13),6,x(13),25,x(2),25,x(2),20,x(6),17)
            self.fill(4 if not flip else 3,x(6),6,x(13),6,x(13),18,x(7),17)
            self.line(5,x(6),7,x(6),17)
            self.line(6,x(8),10,x(8),13)
            self.line(0,x(5),8,x(9),10,x(14),8)
            self.line(8,x(5),7,x(9),9,x(14),7)
            self.line(9,x(5),6,x(9),8,x(14),6)
            self.line(2,x(6),14,x(9),16,x(13),14)
            self.fill(4,x(2),20,x(6),17,x(12),20,x(12),22,x(2),22)
            self.line(5,x(2),21,x(6),18,x(10),20)
            self.line(6,x(3),20,x(5),19)
            self.line(7,x(2),23,x(12),23)
            self.line(9,x(3),23,x(7),23)
        self.outline()
        self.linked(7,11,24,16)
        return self.image

    # Equipment is drawn at twice the standard 64 x 32 UV resolution.
    # A horizontal strip for each cuboid contains left, front, right, back.
    def panel(self,x,y,w,h,shade=4):
        self.rect(1,x,y,x+w-1,y+h-1)
        self.rect(shade,x+1,y+1,x+w-2,y+h-2)
        self.line(min(5,shade+1),x,y+h-3,x,y,x+w-1,y)
        self.line(2,x+w-2,y+2,x+w-2,y+h-2,x+1,y+h-2)
        self.linked(x+1,y+1,x+w-2,y+h-2)

    def head(self):
        # Helmet roof ends at the hairline, leaving both eyes and mouth visible.
        self.panel(16,0,16,16)
        self.rect(2,22,0,25,15)
        self.line(7,23,0,23,15)
        self.line(9,24,0,24,15)
        self.line(6,17,14,21,14)
        for x in (0,32,48):
            self.panel(x,16,16,14,3)
            self.line(2,x,24,x+15,24)
            self.line(7,x,22,x+15,22)
            self.line(9,x,21,x+15,21)
            self.line(5,x,26,x+15,26)
            if x!=48:
                u=x+8
                self.fill(1,u-4,22,u,18,u+4,22,u,27)
                self.fill(8,u-3,22,u,19,u+3,22,u,25)
                self.fill(9,u-2,22,u,20,u+2,22,u,24)
                self.line(6,u-1,21,u,20)
        self.panel(16,16,16,7)
        for flip in (False,True):
            x=lambda i:31-i if flip else 16+i
            self.fill(3 if flip else 4,x(0),16,x(5),17,x(7),21,x(2),21,x(2),26,x(0),30)
            self.line(1,x(0),29,x(2),26,x(2),22,x(7),22)
            self.line(7,x(0),21,x(4),21,x(7),22)
            self.line(9,x(0),20,x(4),20,x(7),21)
            self.line(5,x(0),22,x(0),27)
            self.line(8,x(1),22,x(1),25)
        self.fill(1,20,18,23,16,27,18,24,23)
        self.fill(9,21,18,23,16,26,18,24,21)
        self.line(6,22,18,23,17)

    def torso(self):
        self.panel(40,32,16,8)
        # Scalloped plates wrap to the sides, meeting an enamel insignia.
        for x,w in ((32,8),(40,16),(56,8),(64,16)):
            self.panel(x,40,w,20,4 if x==40 else 3)
            for y in (49,54):
                self.line(1,x,y,x+w//2,y+3,x+w-1,y)
                self.line(5,x,y+1,x+w//2,y+4,x+w-1,y+1)
            self.line(9,x,58,x+w-1,58)
            if w==16:
                self.fill(1,x+2,40,x+13,40,x+8,45)
                self.line(8,x+2,40,x+8,45,x+13,40)
                self.stamp(x+4,44 if x==40 else 43)
            else:
                self.line(2,x+3,41,x+3,55)
                self.line(7,x+4,41,x+4,55)
        self.line(6,41,43,43,43)
        self.line(6,42,44,43,44)
        # Mirrored pauldron and detached cuff. Leave the hands visible.
        self.panel(88,32,8,8)
        self.line(9,88,36,95,36)
        for x in range(80,112,8):
            self.panel(x,40,8,12,4 if x<96 else 3)
            self.line(2,x,45,x+3,47,x+7,45)
            self.line(9,x,46,x+3,48,x+7,46)
            self.line(8,x,47,x+3,49,x+7,47)
            self.line(5,x+1,41,x+5,41)
            self.rect(1,x,55,x+7,59)
            self.rect(3,x,56,x+7,58)
            self.line(9,x,56,x+7,56)
        self.line(6,81,41,84,41)
        self.line(6,89,41,92,41)

    def footwear(self):
        self.panel(16,32,8,8,2)
        for x in range(0,32,8):
            self.panel(x,54,8,10,4 if x==8 else 3)
            self.line(1,x,55,x+4,57,x+7,55)
            self.line(9,x,54,x+4,56,x+7,54)
            self.rect(1,x,62,x+7,63)
            self.line(7,x,61,x+7,61)
            self.line(5,x+1,59,x+6,59)
        self.line(6,9,59,12,59)
        self.line(9,9,61,13,61)

    def humanoid(self):
        self.start(128,64)
        self.head()
        self.torso()
        self.footwear()
        return self.image

    def humanoid_leggings(self):
        self.start(128,64)
        self.panel(56,32,16,8,2)
        self.rect(1,32,56,79,63)
        self.rect(3,32,57,79,62)
        self.line(7,32,60,79,60)
        self.line(9,32,61,79,61)
        self.rect(0,44,58,51,63)
        self.rect(8,45,59,50,62)
        self.rect(9,46,60,49,61)
        self.line(6,46,59,48,59)
        self.panel(8,32,8,8)
        for x in range(0,32,8):
            self.panel(x,40,8,17,4 if x==8 else 3)
            self.line(1,x,43,x+4,45,x+7,43)
            self.line(5,x,44,x+4,46,x+7,44)
            self.line(7,x,48,x+4,50,x+7,48)
            self.line(9,x,49,x+4,51,x+7,49)
            self.line(2,x,52,x+4,54,x+7,52)
        self.line(6,9,47,12,47)
        self.line(5,9,48,10,48)
        return self.image


def generate(root,style):
    for metal in MATERIALS:
        art=Set(style,metal)
        item='golden' if metal=='gold' else metal
        for slot in ('helmet','chestplate','leggings','boots'):
            path=root/'item'/f'{item}_{slot}.png'
            path.parent.mkdir(parents=True,exist_ok=True)
            getattr(art,slot)().save(path,optimize=True)
        for layer in ('humanoid','humanoid_leggings'):
            path=root/'entity'/'equipment'/layer/f'{metal}.png'
            path.parent.mkdir(parents=True,exist_ok=True)
            getattr(art,layer)().save(path,optimize=True)


if __name__ == '__main__':
    import argparse
    parser=argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--output',type=Path,default=ROOT)
    parser.add_argument('--style',choices=STYLES,help='Draw a single pack under OUTPUT/assets.')
    args=parser.parse_args()
    for name in ([args.style] if args.style else STYLES):
        dest=args.output if args.style and args.output!=ROOT else args.output/name
        generate(dest/'assets/minecraft/textures',name)
