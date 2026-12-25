import struct,zlib
from pathlib import Path
class Canvas:
 def __init__(self,w,h): self.w=w; self.h=h; self.rows=[bytearray(w*4) for _ in range(h)]
 def putpixel(self,xy,c):
  x,y=xy
  if 0<=x<self.w and 0<=y<self.h: self.rows[y][4*x:4*x+4]=bytes(c if len(c)==4 else (*c,255))
 def rect(self,x,y,w,h,c):
  for j in range(y,y+h):
   for i in range(x,x+w): self.putpixel((i,j),c)
 def save(self,p):
  def chunk(k,v): return struct.pack('>I',len(v))+k+v+struct.pack('>I',zlib.crc32(k+v))
  Path(p).write_bytes(b'\x89PNG\r\n\x1a\n'+chunk(b'IHDR',struct.pack('>IIBBBBB',self.w,self.h,8,6,0,0,0))+chunk(b'IDAT',zlib.compress(b''.join(b'\0'+r for r in self.rows)))+chunk(b'IEND',b''))
