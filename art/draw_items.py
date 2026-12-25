from pathlib import Path
from png_pixels import Canvas
from itertools import product
asset=Path('src/main/resources/assets/maid_riichi/textures')
for d in ('item','gui'): (asset/d).mkdir(parents=True,exist_ok=True)
p=Canvas(16,16)
# Beveled wrench, angled up-right with a cut-out between the jaws.
rows=['                ','         XXXX   ','        XLMMXX  ','        XLMX    ','        XMX XLX ','        XMMXLHX ','       XXHMMMX  ','      XHMMMXX   ','     XHMSXX     ','    XHMSX       ','   XSMGX        ','  XGMGX         ',' XGMGX          ',' XGGX           ','  XX            ','                ']
colors={'X':(28,34,37),'L':(203,214,214),'M':(139,153,156),'H':(174,187,184),'S':(100,114,118),'G':(57,70,73)}
for y,row in enumerate(rows):
 for x,c in enumerate(row):
  if c in colors:p.putpixel((x,y),colors[c])
p.save(asset/'item/debug_wrench.png')
nums=['010/110/010/010/111','110/001/010/100/111','110/001/010/001/110','101/101/111/001/001','111/100/110/001/110','011/100/110/101/010','111/001/010/010/010','010/101/010/101/010','010/101/011/001/110']
glyphs=['00100/11111/01110/11111/01110/10101/00100','00100/11111/00100/11111/10101/11101/10001','11111/01010/11111/11011/10001/11111/00000','01010/11011/01010/11010/01011/11010/01001','00100/01110/01010/01110/01010/01110/00000','01010/11111/01000/11110/00110/01010/10001','00100/11111/10101/11111/00100/00100/00100','11111/00100/11111/00101/01001/10001/00110']
positions=[[(6,11)],[(6,8),(6,16)],[(3,7),(6,12),(9,17)],[(3,8),(9,8),(3,16),(9,16)],[(3,8),(9,8),(6,12),(3,16),(9,16)],list(product((3,9),(7,12,17))),[(3,7),(6,8),(9,9),(3,14),(9,14),(3,18),(9,18)],list(product((3,9),(6,10,14,18))),list(product((3,6,9),(7,12,17)))]
a=Canvas(128,128)
def glyph(x,y,bits,col):
 for j,row in enumerate(bits.split('/')):
  for i,k in enumerate(row):
   if k=='1':a.putpixel((x+i,y+j),col)
for id in range(38):
 x=id%8*16;y=id//8*24
 a.rect(x+1,y,14,23,(22,39,37));a.rect(x,y+2,16,19,(22,39,37));a.rect(x+2,y+1,12,20,(234,225,199));a.rect(x+1,y+2,14,18,(242,235,212));a.rect(x+2,y+2,12,15,(255,248,229));a.rect(x+2,y+21,12,1,(78,107,94));a.rect(x+2,y+20,12,1,(142,160,126));
 if id==37:
  a.rect(x+2,y+2,12,18,(36,81,64));a.rect(x+3,y+3,10,16,(53,104,79));a.rect(x+4,y+4,8,14,(35,79,61));continue
 t=(4+9*(id-34)) if id>=34 else id;s=t//9;n=t%9
 red=(181,53,49);green=(26,96,68);blue=(37,75,119);ink=(39,49,46);mark=red if id>=34 else (ink,blue,green)[min(s,2)]
 if t>=27:
  if t!=31:
   col=ink if t<31 else green if t==32 else red
   glyph(x+5,y+7,glyphs[t-27],col)
 elif s==0:
  glyph(x+6,y+4,nums[n],mark);glyph(x+5,y+11,glyphs[7],red)
 elif s==1:
  for j,(u,v) in enumerate(positions[n]):
   col=red if id>=34 or (n in (0,4,8) and j==(n+1)//2) else blue
   a.rect(x+u,y+v,3,3,col);a.putpixel((x+u+1,y+v+1),(247,234,199))
  if n==0:
   a.rect(x+4,y+9,8,1,red);a.rect(x+4,y+15,8,1,red);a.rect(x+4,y+10,1,5,red);a.rect(x+11,y+10,1,5,red);a.rect(x+6,y+11,4,3,red)
 else:
  if n==0:
   glyph(x+4,y+6,'0000110/0001101/1111100/0111000/0011100/0001000/0010100',green);a.putpixel((x+11,y+8),red)
  else:
   for j,(u,v) in enumerate(positions[n]):
    col=red if id>=34 or n in (4,6,8) and j==0 else green
    a.rect(x+u+1,y+v-1,1,4,col);a.rect(x+u,y+v,3,1,col)
a.save(asset/'gui/tiles.png')
