"""Makes small pictures of the screens a virtual phone sent. One that was cut off is left out."""
import glob, os, sys
from PIL import Image
for f in glob.glob(sys.argv[1] + "/**/*.png", recursive=True):
    try: i = Image.open(f).convert("RGB"); i.resize((540, i.height * 540 // i.width)).save(f[:-3] + "jpg", quality=85)
    except (OSError, SyntaxError) as e: print("Not a picture:", f, e)
    os.remove(f)
