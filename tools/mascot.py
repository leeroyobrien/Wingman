import sys, colorsys
from PIL import Image, ImageDraw
S = 512
im = Image.new("RGBA", (S, S), (0, 0, 0, 0))
d = ImageDraw.Draw(im)
r, g, b = [int(c * 255) for c in colorsys.hsv_to_rgb(8 / 360, 0.85, 0.92)]
clip = (r, g, b, 255)
W = 30
# paperclip: outer loop, inner loop, joined (original drawing, upright, slightly rounded)
d.rounded_rectangle((150, 60, 350, 470), radius=100, outline=clip, width=W)
d.rounded_rectangle((200, 130, 300, 400), radius=50, outline=clip, width=W)
# cut the outer loop's top-right so it reads as a wire, and the inner loop's bottom-left
d.rectangle((260, 40, 380, 120), fill=(0, 0, 0, 0))
d.rectangle((185, 330, 228, 420), fill=(0, 0, 0, 0))
# round wire ends
for cx, cy in [(260, 75), (335, 140), (214, 330)]:
    pass
# face on a white "badge" between the loops
d.ellipse((168, 175, 332, 300), fill=(255, 255, 255, 255), outline=(20, 20, 20, 255), width=8)
# dot-matrix eyes (2x2 dots each) - friendly, not cartoon brows
for ex in (215, 285):
    for dx in (-9, 9):
        for dy in (-9, 9):
            d.ellipse((ex + dx - 7, 225 + dy - 7, ex + dx + 7, 225 + dy + 7), fill=(15, 15, 15, 255))
# small smile
d.arc((222, 228, 278, 280), start=20, end=160, fill=(15, 15, 15, 255), width=8)
# heart cheek in the accent colour
d.ellipse((295, 255, 309, 269), fill=clip); d.ellipse((305, 255, 319, 269), fill=clip)
d.polygon([(295, 263), (319, 263), (307, 278)], fill=clip)
im.save(sys.argv[1])
