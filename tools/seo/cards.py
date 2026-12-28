"""Generate local social preview images. Requires Pillow and DejaVu Sans."""
from PIL import Image, ImageDraw, ImageFont
from pathlib import Path
out=Path(__file__).resolve().parents[2]/'docs/social'
out.mkdir(parents=True,exist_ok=True)
def font(size,bold=False):
    return ImageFont.truetype('/usr/share/fonts/truetype/dejavu/DejaVuSans'+('-Bold' if bold else '')+'.ttf',size)
for lang,lines,sub in [('en',['Your phone','as a magnifier'],'Free • Offline • Accessible'),('de',['Dein Smartphone','als Lupe'],'Kostenlos • Offline • Barrierearm')]:
    for w,h,name in [(1200,630,'landscape'),(1080,1080,'square')]:
        im=Image.new('RGB',(w,h),'black')
        d=ImageDraw.Draw(im)
        green='#baff00'
        pad=64
        d.rounded_rectangle((pad,48,pad+90,138),radius=22,fill=green)
        d.ellipse((pad+18,65,pad+61,108),outline='black',width=7)
        d.line((pad+56,104,pad+73,121),fill='black',width=8)
        d.text((pad+112,65),'ZoomCraft',font=font(40,True),fill='white')
        size=65 if name=='landscape' else 74
        while max(d.textlength(t,font=font(size,True)) for t in lines)>w-2*pad:
            size-=1
        y=190 if name=='landscape' else 330
        for line in lines:
            d.text((pad,y),line,font=font(size,True),fill=green)
            y+=size+18
        d.text((pad,h-125),sub,font=font(28),fill='white')
        im.save(out/f'{lang}-{name}.png',optimize=True)
