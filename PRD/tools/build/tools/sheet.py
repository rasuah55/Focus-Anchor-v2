# contact sheet:  python sheet.py out.png <shots folder> name "D drawing" ...
from PIL import Image, ImageDraw; import pathlib, sys
out, S, names = pathlib.Path(sys.argv[1]), pathlib.Path(sys.argv[2]), sys.argv[3:]; D = pathlib.Path(__file__).resolve().parents[2] / 'PRD/drawings'; ims = []
for n in names:
    d = n.startswith('D '); p = (D if d else S) / ((n[2:] if d else n) + '.png')
    if not p.exists(): print('missing', p.name); continue
    im = Image.open(p).convert('RGB'); im.thumbnail((300, 1500)); c = Image.new('RGB', (im.width, im.height + 18), '#ffd' if d else 'white'); c.paste(im, (0, 18))
    ImageDraw.Draw(c).text((4, 3), n, fill='black'); ims.append(c)
o = Image.new('RGB', (sum(i.width + 8 for i in ims), max(i.height for i in ims)), '#777'); x = 0
for i in ims: o.paste(i, (x, 0)); x += i.width + 8
o.save(out); print(o.size)
