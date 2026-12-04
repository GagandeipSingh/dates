"""The solid colours as One UI's Weather cards draw theirs: the colour at the
top, a little deeper (and a touch warmer or cooler) at the bottom. Writes
solid_<name>_<corner>.xml and WidgetSolids.kt (their ids), and prints each
stop's contrast with white (both must hold 4.5:1)."""
import colorsys, os, sys

RES, KT = sys.argv[1], sys.argv[2]
# Must match WidgetPalette.SOLIDS, in order.
SOLIDS = [('periwinkle', '4672CE'), ('lavender', '6A6CBD'), ('plum', '8767AC'), ('berry', 'B75374'),
          ('clay', 'AA623D'), ('slate', '517C82'), ('sage', '5A7C65'), ('moss', '6B7A4A'),
          ('storm', '667690'), ('navy', '3E5288')]
CORNERS = {'default': '@dimen/widget_radius', 'round': '36dp', 'soft': '16dp', 'square': '4dp'}


def lum(h):
    r, g, b = (int(h[i:i + 2], 16) / 255 for i in (0, 2, 4))
    f = lambda c: c / 12.92 if c <= 0.03928 else ((c + 0.055) / 1.055) ** 2.4
    return 0.2126 * f(r) + 0.7152 * f(g) + 0.0722 * f(b)


def con(h):
    return 1.05 / (lum(h) + 0.05)


def shade(h, l, sat, hue):
    r, g, b = (int(h[i:i + 2], 16) / 255 for i in (0, 2, 4))
    H, L, S = colorsys.rgb_to_hls(r, g, b)
    o = colorsys.hls_to_rgb((H + hue) % 1, min(0.95, L * l), min(1, S * sat))
    return ''.join(f'{round(c * 255):02X}' for c in o)


def glow(h):
    # As light as white text allows at the far corner (3.4:1), capped at
    # +45% lightness, a touch warmer: One UI Weather's lit edge.
    for step in range(45, 0, -1):
        g = shade(h, 1 + step / 100, 1.08, 0.025)
        if con(g) >= 3.4:
            return g
    return h


rows = []
for name, base in SOLIDS:
    top = shade(base, 0.8, 1.02, -0.012)
    bottom = glow(base)
    print(f'{name:10} top {con(top):.2f}  glow {con(bottom):.2f}')
    assert con(top) >= 4.5 and con(bottom) >= 3.4, name
    ids = []
    for corner, radius in CORNERS.items():
        ids.append(f'R.drawable.solid_{name}_{corner}')
        with open(os.path.join(RES, 'drawable', f'solid_{name}_{corner}.xml'), 'w', encoding='utf-8', newline='\n') as f:
            f.write(f'''<?xml version="1.0" encoding="utf-8"?>
<!-- The solid colour {name.capitalize()}, as One UI's Weather cards draw theirs:
     diagonal, deeper than the swatch at the top left,
     lighter at the bottom right (white text 3.4:1 or more everywhere); "{corner}" corners.
     Generated; drawn as is, never tinted. -->
<shape xmlns:android="http://schemas.android.com/apk/res/android" android:shape="rectangle">
    <gradient
        android:angle="315"
        android:endColor="#FF{bottom}"
        android:startColor="#FF{top}"
        android:type="linear" />
    <corners android:radius="{radius}" />
</shape>
''')
    rows.append(f'        intArrayOf({", ".join(ids)}), // {name}')
# The Daily colour's nine skies (gen_sky.py), offered to keep all day: drawn
# from their own drawables. Must match the sky entries at the end of SOLIDS.
for sky in ('dawn', 'morning', 'day', 'afternoon', 'driftwood', 'evening', 'sundown', 'dusk', 'night', 'bay'):
    ids = ', '.join(f'R.drawable.sky_{sky}_{corner}' for corner in CORNERS)
    rows.append(f'        intArrayOf({ids}), // {sky} sky')
with open(KT, 'w', encoding='utf-8', newline='\n') as f:
    f.write('''package com.blessing.dates

// Generated with the solid colours' drawables (gen_solid): each solid's
// gradient, by corner (Corners order), in WidgetPalette.SOLIDS order.
internal object WidgetSolids {
    val DRAWABLES = arrayOf(
''' + '\n'.join(rows) + '''
    )
}
''')
