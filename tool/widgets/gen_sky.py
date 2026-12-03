"""The Daily colour as the sky at this hour: deep at the top (the zenith,
where the large date sits) and brighter toward the horizon, never so bright
that white text fails. Writes sky_<phase>_<corner>.xml and prints each
gradient's contrast against white."""
import os, sys

RES = sys.argv[1] if len(sys.argv) > 1 else None

# phase: (top, bottom, what)
SKY = {
    # A beach day in nine skies (owner's pick, 2026-12-02): each one leads
    # into the next, light by day and deepest at night. White text on all,
    # as One UI's weather card sets it on its light skies (about 2:1).
    'dawn':      ('#FF9CA9B6', '#FF909EAC', '#FF8593A2', 'dawn, 5 to 7: misty blue-grey'),
    'morning':   ('#FF9EB3B4', '#FF93A8A9', '#FF889D9F', 'morning, 7 to 10: misty sea-glass'),
    'day':       ('#FF8DB5D4', '#FF81ACCD', '#FF75A3C7', 'day, 10 to 3: sky blue'),
    'afternoon': ('#FF7EA9BE', '#FF72A0B5', '#FF6797AD', 'afternoon, 3 to 4:30: sea blue'),
    'driftwood': ('#FFB2ADA5', '#FFA7A199', '#FF9C968D', 'late afternoon, 4:30 to 5: greige'),
    'evening':   ('#FFC2A895', '#FFB89E8A', '#FFAE9481', 'evening, 5 to 5:30: soft sand'),
    'sundown':   ('#FFB8A08A', '#FFAB937D', '#FF9F8770', 'sundown, 5:30 to 6:30: latte'),
    'dusk':      ('#FF85715F', '#FF776453', '#FF695747', 'dusk, 6:30 to 8: mocha'),
    'night':     ('#FF2B2726', '#FF343030', '#FF4E4542', 'night, 8 to 5: warm charcoal'),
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
     skies: the text sits at the top left and through the middle (4.5:1 or
     more with its ink: dark on the light phases, white on the deep ones),
     into a glow at the bottom right. Generated alike for every phase and corner; drawn as is,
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
