"""Hand-authored vector motifs, rasterized at 3x and reduced to clean in-world faces."""
from png_pixels import Canvas
from pathlib import Path
import math,random,struct,sys,zlib
S=3; W=48; H=64
out=Path('src/main/resources/assets/maid_riichi/textures/gui')
INK=(31,49,44); RUBY=(169,42,47); BLUE=(34,70,108); JADE=(34,103,74); GOLD=(209,169,95)
class Art:
 def __init__(self):self.pix=Canvas(W*S,H*S)
 def shape(self,x0,y0,x1,y1,inside,c):
  for j in range(max(0,int(y0*S)),min(H*S,math.ceil(y1*S))):
   y=(j+.5)/S
   for i in range(max(0,int(x0*S)),min(W*S,math.ceil(x1*S))):
    x=(i+.5)/S
    if inside(x,y):self.pix.putpixel((i,j),c(x,y) if callable(c) else c)
 def disc(self,x,y,rx,ry,c):self.shape(x-rx,y-ry,x+rx,y+ry,lambda a,b:((a-x)/rx)**2+((b-y)/ry)**2<=1,c)
 def rounded(self,x,y,w,h,r,c):self.shape(x,y,x+w,y+h,lambda a,b:max(x+r-a,0,a-(x+w-r))**2+max(y+r-b,0,b-(y+h-r))**2<=r*r,c)
 def pen(self,pts,width,c):
  for (x,y),(u,v) in zip(pts,pts[1:]):
   dx=u-x;dy=v-y;t=dx*dx+dy*dy
   if not t:continue
   def inside(a,b):
    f=max(0,min(1,((a-x)*dx+(b-y)*dy)/t));return (x+f*dx-a)**2+(y+f*dy-b)**2<=(width/2)**2
   self.shape(min(x,u)-width,min(y,v)-width,max(x,u)+width,max(y,v)+width,inside,c)
 def save(self,a,dx,dy):
  for y in range(H):
   for x in range(W):
    p=[self.pix.rows[y*S+yy][4*(x*S+xx):4*(x*S+xx)+4] for yy in range(S) for xx in range(S)]
    alpha=sum(v[3] for v in p)
    if alpha:a.putpixel((dx+x,dy+y),tuple(round(sum(v[k]*v[3] for v in p)/alpha) for k in range(3))+(round(alpha/(S*S)),))

def paths(s):return [[tuple(map(float,p.split(','))) for p in line.split()] for line in s.split('/')]
kanji={
'東':'1,2 11,2/6,0 6,12/2.4,4 2.4,8.4 9.6,8.4 9.6,4 2.4,4/2.4,6.2 9.6,6.2/5.9,8.4 3.9,10 1.2,11.3/6.2,8.4 8.4,10 11,11.3',
'南':'1,2 11,2/6,0 5.7,4/2,12 2,4.5 10,4.5 10,11.7 8.5,12/4.2,5.6 5,7/7.8,5.6 7,7/3.5,7.2 8.5,7.2/3.5,9.2 8.5,9.2/6,7.2 6,11.8',
'西':'0.8,1.2 11.2,1.2/1.7,4 10.3,4 10.3,11.3 1.7,11.3 1.7,4/4.8,1.2 4.8,5.6 4.3,7.2 2.5,8.4/7,1.2 7,7.4 9.8,7.4',
'北':'4.5,0.5 4.5,12/1,4.1 4.5,4.1/0.8,9.1 4.5,7.6/7.6,0.7 7.6,10.4 8,11.3 10.4,11.3 11.2,9.4/7.8,6 11.3,3.5',
'發':'1.3,1.3 4.7,1.3 3.8,3.4 1,5.1/1.3,2.4 2.7,3.7/6.8,0.7 8.1,2.8 11.5,4.7/9.2,0.8 7.8,2.2/10.7,2 9.2,3.3/3,5 4.8,5 4.8,7.6 2.8,7.6 2.6,9.5 4.9,9.5 4,11.8 3,11.8/8.9,5 6.8,5 6.8,7.2 9.4,7.2/6.2,8.4 9.8,8.4 8.9,10.1 6,11.9/6.7,9.3 8,10.6 11.4,11.9',
'中':'1.7,3 10.3,3 10.3,8 1.7,8 1.7,3/6,0 6,12',
'萬':'1,2 11,2/4,0.7 4,3.3/8,0.7 8,3.3/2.8,4 9.2,4 9.2,8 2.8,8 2.8,4/3,6 9,6/6,4 6,10.9/2,12 2,9.6 10,9.6 10,12 8.8,12/4,11.2 8.4,10.8/7.5,10.4 8.4,11.7',
'一':'1,6.3 11,5.9','二':'2.2,3.4 9.8,3.1/1,9 11,8.6','三':'1.8,2.3 10.3,2/2.6,6 9.5,5.7/1,10 11,9.7',
'四':'1.8,2 10.2,2 10.2,10 1.8,10 1.8,2/4.7,2 4.4,5.5 2.8,7/7,2 7,6.5 9.8,6.5',
'五':'1,2 11,2/5.5,2.2 4.1,10/2.1,5.8 9,5.8 9,10/1,10 11,10',
'六':'5,1.4 6.5,3.2/1,5 11,5/4.7,7.2 1.9,10.6/7.3,7.2 10.2,10.6',
'七':'1,5.8 11,4.4/5.1,1.4 5.1,8.9 5.6,10 9.2,10 10.4,8.4',
'八':'4.4,2.5 3.9,5.8 2.6,8.5 1.1,10.1/7,2.1 7.8,6.2 9,8.6 11.2,10.4',
'九':'4.5,1 4.6,4.2 4,7 2.8,9.1 1,10.9/1.5,4.2 8.4,4.2 8.2,9.5 8.9,10.7 10.4,10.7 11.1,8.9'}

def glyph(a,k,x,y,s,c):
 for i,points in enumerate(paths(kanji[k])):
  a.pen([(x+u*s,y+v*s) for u,v in points],s*(.87 if i%3==0 else .76),c)

def coin(a,x,y,r,c):
 a.disc(x,y,r,r,c);a.disc(x,y,r*.76,r*.76,(245,231,196));a.disc(x,y,r*.51,r*.51,c)
 a.disc(x,y,r*.23,r*.23,(251,241,213))

def bamboo(a,x,y,r,c):
 a.pen([(x,y-r),(x-.26*r,y),(x+.10*r,y+r)],r*.62,c)
 for off in (-.30,.32):a.pen([(x-.45*r,y+r*off),(x+.43*r,y+r*(off-.11))],.84,(249,237,201))
 a.pen([(x,y),(x+.59*r,y-.55*r)],r*.31,c)

def spaced_bamboo(a,n):
 # Two aligned columns; the wider gutter and the blank bands between rows
 # survive texture filtering and are easier to count from across the table.
 rows={4:(16,42),6:(12,28,44),8:(10,22,34,46)}[n]
 height={4:14,6:10,8:8}[n]
 for y in rows:
  for x in (13,35):
   a.rounded(x-3.2,y-height/2,6.4,height,1.3,(25,87,58))
   a.rounded(x-1.8,y-height/2+.9,3.7,height-1.8,.8,(48,124,78))
   a.pen([(x-2.6,y),(x+2.6,y-.4)],.9,(199,218,168))

pips={2:[(0,-1),(0,1)],3:[(-1,-1),(0,0),(1,1)],4:[(x,y) for y in (-1,1) for x in (-1,1)],5:[(x,y) for y in (-1,1) for x in (-1,1)]+[(0,0)],6:[(x,y) for y in (-1,0,1) for x in (-1,1)],7:[(-1,-1.33),(0,-1.1),(1,-.87)]+[(x,y) for y in (.24,1.21) for x in (-1,1)],8:[(x,y) for y in (-1.45,-.48,.48,1.45) for x in (-1,1)],9:[(x,y) for x in (-1,0,1) for y in (-1,0,1)]}
base=Canvas(384,320); scene=Canvas(384,384)
for i in range(38):
 a=Art();a.rounded(0,0,48,64,4,(24,47,39));a.rounded(1,1,46,60,3,(104,143,113))
 a.rounded(1,1,46,57,3,lambda x,y:(min(255,249+int(4-y/14)),min(255,241+int(6-y/9)),max(0,219-int(y/7))))
 a.pen([(5,2.2),(42,2.2)],.8,(255,252,228));a.pen([(5,56),(43,56)],.7,(207,187,151))
 if i==37:
  a.rounded(1,1,46,59,3,(28,83,66));a.rounded(4,4,40,52,2,(49,114,87));a.rounded(5,5,38,50,2,(30,92,70));
  for row in range(4):
   for col in range(3):
    x=9+15*col;y=11+13*row
    a.pen([(x-2,y),(x,y-2),(x+2,y),(x,y+2),(x-2,y)],.75,(48,110,83))
 else:
  t=i if i<34 else 4+(i-34)*9;s=t//9;n=t%9+1;red=i>=34
  if t>=27:
   # The Japanese white dragon is an unmarked ivory face.
   if t!=31:glyph(a,('東','南','西','北','','發','中')[t-27],7,10,2.85,JADE if t==32 else RUBY if t==33 else INK)
  elif s==0:
   glyph(a,'一二三四五六七八九'[n-1],12,4,2.0,RUBY if red else INK);glyph(a,'萬',11.5,28,2.05,RUBY)
  elif n==1:
   if s==1:
    coin(a,24,30,16,BLUE);a.disc(24,30,8.5,8.5,(246,235,202))
    for j in range(8):
     t=j*math.pi/4;a.disc(24+5.1*math.cos(t),30+5.1*math.sin(t),2,2,RUBY)
    a.disc(24,30,2.1,2.1,RUBY)
   else:
    a.pen([(7,43),(29,27),(27,41),(17,49)],2,JADE);a.pen([(9,39),(19,27),(32,25),(37,18)],6,JADE)
    a.disc(36,17,5,5,JADE);a.disc(37,15,1.2,1.2,INK);a.pen([(40,18),(44,20)],2,RUBY)
    a.pen([(20,30),(24,37),(16,43)],2.2,BLUE);a.pen([(16,48),(13,51)],1.6,GOLD)
  elif s==2 and n in (4,6,8):
   spaced_bamboo(a,n)
  else:
   for x,y in pips[n]:
    c=RUBY if red or n in (5,9) and x==0 and y==0 or s==2 and n==7 and y<0 else (BLUE if s==1 else JADE)
    if s==1:coin(a,24+x*(11 if n==9 else 12.4),29+y*(12 if n in (8,9) else 13),5.55 if n>=7 else 6.6,c)
    else:bamboo(a,24+x*(11 if n==9 else 12.5),29+y*(12 if n in (8,9) else 13),4.9 if n>=7 else 6.3,c)
  if red:a.disc(44,5,1.5,1.5,RUBY)
 x=i%8*48;y=i//8*64;a.save(base,x,y)
for y in range(320):scene.rows[y][:]=base.rows[y]
rng=random.Random(21)
for i,c in enumerate([(24,80,56),(98,63,43),(65,103,92),(43,101,79),(233,221,194),(186,81,37),(24,50,45)],38):
 for y in range(64):
  for x in range(48):
   n=rng.choice((-2,0,0,0,1,2))
   color=(62,121,93) if i==42 and y>=48 else c
   if i in (40,43) and min(x,y,47-x,63-y)<3:color=tuple(int(k*.74) for k in c)
   scene.putpixel((i%8*48+x,i//8*64+y),tuple(k+n for k in color)+(255,))
def replace_spaced_faces(path,art):
 data=path.read_bytes();w,h,depth,color,*_=struct.unpack('>IIBBBBB',data[16:29])
 assert (w,h,depth,color)==(art.w,art.h,8,6)
 chunks=[];p=8
 while p<len(data):
  size,kind=struct.unpack('>I4s',data[p:p+8])
  if kind==b'IDAT':chunks.append(data[p+8:p+8+size])
  p+=12+size
 pixels=zlib.decompress(b''.join(chunks));stride=w*4+1
 patched=Canvas(w,h)
 for y,row in enumerate(patched.rows):
  assert pixels[y*stride]==0
  row[:]=pixels[y*stride+1:(y+1)*stride]
 for tile in (21,23,25):
  x=tile%8*W*4;y=tile//8*H
  for j in range(y,y+H):patched.rows[j][x:x+W*4]=art.rows[j][x:x+W*4]
 patched.save(path)

if '--refresh-468' in sys.argv:
 replace_spaced_faces(out/'tiles.png',base)
 replace_spaced_faces(out/'table_scene.png',scene)
else:
 base.save(out/'tiles.png');scene.save(out/'table_scene.png')
