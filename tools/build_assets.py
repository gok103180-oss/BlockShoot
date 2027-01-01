"""Prepares the map textures.

usage: build_assets.py <folder with Poly Haven CC0 jpgs> <app assets folder>
"""
import os, sys
from PIL import Image, ImageDraw, ImageEnhance, ImageOps

TEX, OUT = sys.argv[1], sys.argv[2]


def photo(name, size=512):
    return Image.open(f'{TEX}/{name}.jpg').convert('RGB').resize((size, size), Image.LANCZOS)

def gray(im, level=170):
    g = ImageOps.grayscale(im)
    mean = sum(i*n for i, n in enumerate(g.histogram()))/(g.width*g.height)
    return g.point(lambda v: max(0, min(255, int(level+(v-mean)*1.5)))).convert('RGB')

def crate():
    im = ImageEnhance.Contrast(photo('brown_planks_05')).enhance(1.25)
    im = Image.merge('RGB', [c.point(lambda v, k=k: min(255, int(v*k))) for c, k in zip(im.split(), (1.05, 0.78, 0.5))])
    frame = ImageEnhance.Brightness(im.rotate(90)).enhance(0.72)
    mask = Image.new('L', im.size, 0); d = ImageDraw.Draw(mask)
    d.rectangle([0, 0, 511, 511], outline=255, width=54)
    d.line([30, 482, 482, 30], fill=255, width=58)
    im.paste(frame, (0, 0), mask)
    d = ImageDraw.Draw(im)
    for box_ in ([54, 54, 457, 457],): d.rectangle(box_, outline=(52, 30, 14), width=4)
    d.rectangle([0, 0, 511, 511], outline=(48, 28, 14), width=6)
    for x in (27, 484):
        for y in (27, 484): d.ellipse([x-8, y-8, x+8, y+8], fill=(60, 58, 55), outline=(20, 20, 20), width=2)
    return im

os.makedirs(f'{OUT}/tex', exist_ok=True)
textures = {
    'stonewall': photo('castle_wall_varriation'), 'plaster': gray(photo('clay_plaster'), 190), 'cobble': photo('cobblestone_floor_08'),
    'planks': photo('dark_wooden_planks'), 'crate': crate(), 'concrete': photo('concrete_floor_02'), 'blocks': gray(photo('concrete_wall_008'), 180),
    'container': gray(photo('factory_wall'), 180), 'plate': gray(photo('metal_plate'), 160), 'sheet': gray(photo('blue_metal_plate'), 180),
}
for name, im in textures.items(): im.save(f'{OUT}/tex/{name}.jpg', quality=86)
