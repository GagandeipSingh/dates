"""Play Store art for the widgets: the real widgets alone, no phone, no
wallpaper (owner, 2026-12-16: "showcase the widgets, don't show a
wallpaper or a real phone screen").

    STORE_WIDGETS_DIR=build/store_widgets gradlew :app:testDebugUnitTest --tests "*WidgetStoreArtTest"
    python tool/store_widgets.py

Reads the widgets WidgetStoreArtTest drew (4x, transparent ground) and writes
store/phone/05_sky.png and 07_widgets.png in the set's caption style.
store_art.py leaves those two to this script.
"""

from __future__ import annotations

import os
import sys

from PIL import Image, ImageDraw, ImageFilter

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import store_art as sa  # noqa: E402

SRC = os.path.join(sa.ROOT, "build", "store_widgets")
W, H = 1080, 1920
TOP = 470  # under the caption


def widget(name: str, width: int) -> Image.Image:
    """[name], cut to the card itself (a widget keeps a margin inside its
    cell), [width] px wide."""
    im = Image.open(os.path.join(SRC, f"{name}.png")).convert("RGBA")
    im = im.crop(im.split()[3].getbbox())
    return im.resize((width, round(im.height * width / im.width)), Image.LANCZOS)


def drop(canvas: Image.Image, im: Image.Image, x: int, y: int, dark: bool):
    """[im] with a soft shadow under it, as the set's devices have."""
    pad = 60
    sh = Image.new("RGBA", (im.width + 2 * pad, im.height + 2 * pad), (0, 0, 0, 0))
    a = im.split()[3].point(lambda v: round(v * (0.6 if dark else 0.3)))
    sh.paste((0, 0, 0, 255), (pad, pad), a)
    sh = sh.filter(ImageFilter.GaussianBlur(26))
    canvas.alpha_composite(sh, (x - pad, y - pad + 18))
    canvas.alpha_composite(im, (x, y))


def caption(stem: str) -> tuple[Image.Image, dict]:
    pal = sa.palette(stem)  # 05 and 07: both light
    l1, l2, sub, _ = sa.SHOTS[stem]
    img = sa.background(W, H, pal).convert("RGBA")
    d = ImageDraw.Draw(img)
    hf, sf = sa.font("ExtraBold", 96), sa.font("Regular", 38)
    sa.draw_center(d, W / 2, 106, l1, hf, pal["ink"])
    sa.draw_center(d, W / 2, 204, l2, hf, sa.ACCENT)
    sa.draw_center(d, W / 2, 342, sub, sf, pal["sub"])
    return img, pal


def widgets_shot() -> Image.Image:
    """Every kind, in its looks: a date card, the time by night and by day,
    the pills, the calendar with what's next."""
    img, pal = caption("07_widgets")
    page = img
    img = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    dark = pal is not sa.LIGHT
    m, gap = 110, 32
    cw = (W - 2 * m - gap) // 2
    x0, x1 = m, W - m - cw
    y = TOP
    date = widget("date_light", cw)
    drop(img, date, x0, y, dark)
    t1, t2 = widget("time_night", cw), widget("time_morning", cw)
    drop(img, t1, x1, y, dark)
    drop(img, t2, x1, y + max(t1.height + gap, date.height - t2.height), dark)
    y += max(date.height, t1.height + gap + t2.height) + gap
    p1, p2 = widget("pill_date_dark", cw), widget("pill_time_light", cw)
    drop(img, p1, x0, y, dark)
    drop(img, p2, x1, y, dark)
    y += p1.height + gap
    room = H - 60 - y
    up = widget("upcoming_night", round((W - 2 * m) * 0.86))
    if up.height > room:
        up = widget("upcoming_night", round(up.width * room / up.height))
    drop(img, up, (W - up.width) // 2, y, dark)
    # The group, centred in the room under the caption.
    end = y + up.height
    page.alpha_composite(img, (0, (H - 40 - end) // 2))
    return page


def sky_shot() -> Image.Image:
    """The Daily colour through one day, dawn to night, stepping down."""
    img, pal = caption("05_sky")
    dark = pal is not sa.LIGHT
    m, gap = 200, 26
    names = ["time_dawn", "today_morning", "time_day", "today_evening", "time_dusk", "time_night"]
    n = len(names)
    w = 380
    ims = [widget(x, w) for x in names]
    h = ims[0].height
    room = H - 60 - TOP
    if n * h + (n - 1) * gap > room:
        w = round(w * (room - (n - 1) * gap) / (n * h))
        ims = [widget(x, w) for x in names]
        h = ims[0].height
    y = TOP + (room - n * h - (n - 1) * gap) // 2
    for i, im in enumerate(ims):
        drop(img, im, m if i % 2 == 0 else W - m - im.width, y, dark)
        y += h + gap
    return img


def main():
    sa.save(sky_shot(), "phone", "05_sky.png")
    sa.save(widgets_shot(), "phone", "07_widgets.png")


if __name__ == "__main__":
    main()
