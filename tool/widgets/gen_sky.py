"""The Daily colour as the sky at this hour: deep at the top (the zenith,
where the large date sits) and brighter toward the horizon, never so bright
that white text fails. Writes sky_<phase>_<corner>.xml and prints each
gradient's contrast against white."""
import os, sys

RES = sys.argv[1] if len(sys.argv) > 1 else None

# phase: (top, bottom, what)
SKY = {
    'dawn':   ('#FF74435A', '#FF865063', '#FFC07A72', 'dawn, 5 to 8: rose clay into peach'),
    'day':    ('#FF185F66', '#FF1F6E73', '#FF3E9C94', 'day, 8 to 16: deep teal into a lit lagoon'),
    'golden': ('#FF8E432B', '#FFA14F35', '#FFC98052', 'golden hour, 16 to 18: terracotta into amber'),
    'dusk':   ('#FF55223C', '#FF6A2C46', '#FFB25A4C', 'dusk, 18 to 20: wine into ember'),
    'night':  ('#FF1B1D22', '#FF25282E', '#FF41454E', 'night, 20 to 5: One UI graphite'),
}
CORNERS = {'default': '@dimen/widget_radius', 'round': '36dp', 'soft': '16dp', 'square': '4dp'}


def lum(h):
    r, g, b = (int(h[i:i + 2], 16) / 255 for i in (3, 5, 7))
    f = lambda c: c / 12.92 if c <= 0.03928 else ((c + 0.055) / 1.055) ** 2.4
    return 0.2126 * f(r) + 0.7152 * f(g) + 0.0722 * f(b)


def contrast(h):
    return 1.05 / (lum(h) + 0.05)


for k, (top, centre, glow, what) in SKY.items():
    print(f'{k:7} top {contrast(top):.2f}  centre {contrast(centre):.2f}  glow {contrast(glow):.2f}')
    if not RES:
        continue
    for corner, radius in CORNERS.items():
        with open(os.path.join(RES, 'drawable', f'sky_{k}_{corner}.xml'), 'w', encoding='utf-8', newline='\n') as f:
            f.write(f'''<?xml version="1.0" encoding="utf-8"?>
<!-- The Daily colour at {what}; "{corner}" corners. Diagonal, as the Weather widgets draw
     skies: deep at the top left and through the middle, where the text
     sits (4.5:1 or more with white), into a glow at the bottom right
     (3:1 or more). Generated alike for every phase and corner; drawn as is,
     never tinted. -->
<shape xmlns:android="http://schemas.android.com/apk/res/android" android:shape="rectangle">
    <gradient
        android:angle="315"
        android:centerColor="{centre}"
        android:endColor="{glow}"
        android:startColor="{top}"
        android:type="linear" />
    <corners android:radius="{radius}" />
</shape>
''')
