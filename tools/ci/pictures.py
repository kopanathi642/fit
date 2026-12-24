"""Puts the phone pictures on a few sheets and prints them into the build log, so they can be looked at without a download."""
import base64, glob, io, os, sys
from PIL import Image, ImageDraw

files = sorted(glob.glob(os.path.join(sys.argv[1], "*.jpg")) + glob.glob(os.path.join(sys.argv[1], "*.png"))); cols, wide = 6, 300
for n in range(0, len(files), cols * 2):
    part = files[n:n + cols * 2]; pics = [Image.open(f).convert("RGB") for f in part]; high = max(p.height * wide // p.width for p in pics) + 22
    sheet = Image.new("RGB", (cols * wide, high * ((len(part) + cols - 1) // cols)), "white"); draw = ImageDraw.Draw(sheet)
    for i, (f, p) in enumerate(zip(part, pics)):
        x, y = i % cols * wide, i // cols * high; draw.text((x + 6, y + 5), os.path.basename(f)[:-4], "black"); sheet.paste(p.resize((wide - 6, p.height * (wide - 6) // p.width), Image.LANCZOS), (x + 3, y + 22))
    out = io.BytesIO(); sheet.save(out, "JPEG", quality=78); print(f"BEGIN-PICTURE sheet_{n // (cols * 2) + 1}"); print(base64.b64encode(out.getvalue()).decode()); print("END-PICTURE")
