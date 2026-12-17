"""Render Retrobit's original low-resolution scenery and arcade cabinet badge."""
from math import cos, pi, sin
from pathlib import Path
from random import Random

from PIL import Image, ImageDraw

OUT = Path(__file__).resolve().parents[1] / "app/src/main/res/drawable-nodpi"
PALETTES = {
    "nes": ("e86250", "ffdd98"), "snes": ("9d82eb", "ffc9ae"),
    "n64": ("54bf8a", "f9d17e"), "gb": ("8cae65", "d2e8a1"),
    "gba": ("7399ef", "f7b9dc"), "genesis": ("527bd5", "ff9c84"),
    "ps1": ("6db8b5", "eec491"), "psp": ("8191b7", "c5dded"),
}


def rgb(value):
    return tuple(bytes.fromhex(value))


def mix(a, b, t):
    return tuple(round(x + (y-x)*t) for x,y in zip(a,b))


def cabinet(d, x, y, s, accent, light):
    def rect(box, ink):
        d.rectangle(tuple((x if i % 2 == 0 else y) + n*s for i,n in enumerate(box)), fill=ink)
    rect((1,0,19,35), "#101424")
    rect((0,1,20,5), accent)
    rect((3,2,17,3), light)
    rect((3,8,17,19), "#34445d")
    rect((4,9,16,17), "#102237")
    for k in range(4):
        rect((5+k*2,15-k,6+k*2,16-k), light)
    rect((0,20,20,23), accent)
    rect((4,18,5,21), light)
    rect((13,20,15,20), light)
    rect((6,26,15,31), "#232e42")
    rect((9,27,11,28), accent)


def scene(index, theme, accent, light):
    rng = Random(779 + index*191 + theme*31)
    w,h = 384,216
    im=Image.new("RGB",(w,h))
    d=ImageDraw.Draw(im)
    night=rgb("101529")
    for y in range(h):
        d.line((0,y,w,y),fill=mix(night,accent,(y/h)**1.6*.65))
    for _ in range(110):
        x,y=rng.randrange(w),rng.randrange(100)
        d.point((x,y), fill=mix(night,light,rng.uniform(.25,.8)))
    horizon=134
    if theme==1:  # rooftop radio at dusk
        moon=260+index*6
        d.ellipse((moon,29,moon+31,60), fill=light)
        for layer,base in enumerate((135,157,187)):
            x=-4
            while x<w:
                bw=rng.randrange(9,27); top=base-rng.randrange(12,62)
                wall=mix(accent,night,.59+layer*.14)
                d.rectangle((x,top,x+bw,base+35),fill=wall)
                if bw>18:
                    d.rectangle((x+4,top-4,x+11,top), fill=wall)
                    d.line((x+6,top-13,x+6,top),fill=wall)
                for wy in range(top+4,base,6):
                    for wx in range(x+3,x+bw-2,5):
                        if rng.random()<.23:d.line((wx,wy,wx+1,wy),fill=mix(wall,light,.52))
                x+=bw+2
        for dy in (0,3):d.line([(0,126+dy),(90,140+dy),(210,145+dy),(384,121+dy)],fill=night)
    elif theme==2:  # Alpine night train
        for layer,base in enumerate((104,126,148)):
            pts=[(x,base-int(19*sin(x/28+index+layer)+12*cos(x/15+layer))) for x in range(-5,w+6,5)]
            d.polygon(pts+[(w,h),(0,h)],fill=mix(accent,night,.45+.18*layer))
        d.rectangle((0,151,w,160),fill=night)
        for x in range(-15,w,31):
            d.polygon([(x,158),(x+23,158),(x+17,166),(x+13,193),(x+9,166)],fill=night)
        for car in range(4):
            x=192+car*26+index*3
            d.rounded_rectangle((x,139,x+24,150),2,fill=light)
            for k in range(4):d.rectangle((x+3+k*5,141,x+5+k*5,144),fill=night)
        for _ in range(48):
            x=rng.randrange(w); y=rng.randint(170,213); ht=rng.randrange(8,30)
            d.polygon([(x,y-ht),(x-ht//4,y),(x+ht//4,y)],fill=night)
    elif theme==3:  # harbor beacons
        d.rectangle((0,horizon,w,h),fill=mix(night,accent,.24))
        for _ in range(620):
            x=rng.randrange(w); y=rng.randrange(horizon+1,h)
            d.line((x,y,x+rng.randrange(2,12),y),fill=mix(night,accent,rng.uniform(.15,.60)))
        x=272+index*4
        d.polygon([(x-4,122),(x-2,77),(x+4,77),(x+8,122)],fill=light)
        d.rectangle((x-4,73,x+6,78),fill=accent)
        d.polygon([(x-6,73),(x+1,66),(x+8,73)],fill=night)
        d.polygon([(x,75),(x-100,65),(x-100,81)],fill=mix(night,light,.28))
        d.polygon([(w,103),(x+18,113),(x-14,119),(x-48,136),(w,140)],fill=night)
        for y in range(143,203,4):
            jitter=rng.randrange(-6,7); d.line((x-4+jitter,y,x+rng.randrange(4,17),y),fill=mix(accent,light,.45))
    else:  # an after-hours arcade
        for x in range(-100,600,32):d.line((223,113,x,216),fill=mix(night,accent,.5))
        for y in (118,127,143,168,203):d.line((0,y,w,y),fill=mix(night,accent,.45))
        d.rectangle((0,28,384,32),fill=mix(night,accent,.65))
        for i in range(5):
            x=15+i*77
            d.line((x,31,x+3,52), fill=accent)
            d.line((x-8,52,x+14,52), fill=light)
        for i,s in enumerate((1,1,2,3)):
            cabinet(d,130+i*54,117-(s-1)*25,s,accent,light)
    im.resize((1152,648),Image.Resampling.NEAREST).save(OUT/f"bg_{list(PALETTES)[index]}_art{theme}.jpg",quality=90,subsampling=0)
    return im


if __name__=="__main__":
    for i,(a,b) in enumerate(PALETTES.values()):
        for t in range(1,5):
            img=scene(i,t,rgb(a),rgb(b))
            if i==1 and t==4:img.save(OUT/"arcade_after_hours.png")
    badge=Image.new("RGBA",(48,48))
    cabinet(ImageDraw.Draw(badge),13,5,1,rgb("9c83eb"),rgb("ffe59f"))
    badge.save(OUT/"arcade_badge.png")
