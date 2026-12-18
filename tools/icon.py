import sys
from PIL import Image, ImageDraw
# Nothing-style dot-matrix heart
HEART = [
"..XX...XX..",
".XXXX.XXXX.",
"XXXXXXXXXXX",
"XXXXXXXXXXX",
"XXXXXXXXXXX",
".XXXXXXXXX.",
"..XXXXXXX..",
"...XXXXX...",
"....XXX....",
".....X.....",
]
def heart(size, area, bg, dot, red_dot=None):
    im = Image.new("RGBA", (size, size), bg)
    d = ImageDraw.Draw(im)
    cols, rows = len(HEART[0]), len(HEART)
    step = area / cols
    r = step * 0.36
    ox = (size - step * cols) / 2
    oy = (size - step * rows) / 2 + step * 0.3
    for y, row in enumerate(HEART):
        for x, ch in enumerate(row):
            if ch == "X":
                cx, cy = ox + step * (x + .5), oy + step * (y + .5)
                col = red_dot if (red_dot and (x, y) == (2, 1)) else dot
                d.ellipse((cx - r, cy - r, cx + r, cy + r), fill=col)
    return im
out = sys.argv[1]
# legacy icon: black circle with white dots, one red dot (Nothing accent)
leg = heart(192, 120, (0, 0, 0, 0), (255, 255, 255, 255), (215, 25, 32, 255))
bgc = Image.new("RGBA", (192, 192), (0, 0, 0, 0)); ImageDraw.Draw(bgc).ellipse((2, 2, 190, 190), fill=(0, 0, 0, 255))
bgc.alpha_composite(leg); bgc.save(out + "/drawable/ic_launcher.png")
# adaptive foreground (108dp canvas, safe zone 66dp) at 432px
heart(432, 200, (0, 0, 0, 0), (255, 255, 255, 255), (215, 25, 32, 255)).save(out + "/drawable-nodpi/ic_fg.png")
heart(432, 200, (0, 0, 0, 0), (255, 255, 255, 255)).save(out + "/drawable-nodpi/ic_mono.png")
