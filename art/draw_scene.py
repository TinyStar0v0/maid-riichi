"""Derive the first-person scene atlas from the shipped pixel artwork."""
from pathlib import Path
from png_pixels import Canvas
import zlib,struct,random

def pixels(p,w):
    b=p.read_bytes(); assert struct.unpack('>II',b[16:24])[0]==w
    pos=8; data=[]
    while pos<len(b):
        n,key=struct.unpack('>I4s',b[pos:pos+8]); pos+=8
        if key==b'IDAT': data.append(b[pos:pos+n])
        pos+=n+4
    raw=zlib.decompress(b''.join(data));stride=w*4+1
    assert all(raw[y]==0 for y in range(0,len(raw),stride))
    return lambda x,y: raw[y*stride+1+x*4:y*stride+5+x*4]

root=Path('src/main/resources/assets/maid_riichi/textures')
faces=pixels(root/'gui/tiles.png',128);wood=pixels(root/'block/mahjong_table.png',32)
a=Canvas(128,144)
for y in range(128):
    for x in range(128): a.putpixel((x,y),faces(x,y))
rng=random.Random(21)
for i,base in enumerate([(23,78,57),(95,60,39),(75,78,69),(25,88,68),(232,219,188),(195,68,48),(19,45,39)],38):
    for y in range(24):
        for x in range(16):
            n=rng.choice((-2,0,0,0,2,3))
            if i==38:
                u=x*12//16+2; v=y*12//24+2
                color=wood(u,v)[:3]; color=tuple((3*b+c)//4 for b,c in zip(base,color))
                if x in (0,15) or y in (0,23): color=(51,95,69)
            elif i==39:
                color=tuple(min(255,c+10) for c in wood(x,16+y//12)[:3]); n=0
            elif i==42 and y>=17: color=(77,123,94)
            else: color=base
            a.putpixel((i%8*16+x,i//8*24+y),(*[max(0,min(255,c+n)) for c in color],255))
a.save(root/'gui/table_scene.png')
