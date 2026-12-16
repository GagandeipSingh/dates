"""The Daily colour as the sky at this hour: deep at the top (the zenith,
where the large date sits) and brighter toward the horizon, never so bright
that white text fails. Writes sky_<phase>_<corner>.xml and prints each
gradient's contrast against white."""
import os, sys

RES = sys.argv[1] if len(sys.argv) > 1 else None

# phase: (top, bottom, what)
SKY = {
    # Each is deeper at the top left (behind the text) with a soft lit glow
    # at the bottom right, as Night (owner's pick, 2026-12-04, "premium").
    # Nine sky colours, no sun colours (owner's pick, 2026-12-04): greys,
    # aqua, blues and turquoise, soft enough for the beach wallpaper; light
    # by day and deepest at night. White text on all,
    # as One UI's weather card sets it on its light skies (about 2:1).
    'dawn':      ('#FF90959E', '#FFA2A6AE', '#FFBBBEC4', 'dawn, 5 to 7: pearl grey'),
    'morning':   ('#FF7BA6CC', '#FF95B8D6', '#FFA5C3DC', 'morning, 7 to 10: soft early sky blue'),
    'day':       ('#FF6FA8D5', '#FF8BB9DD', '#FFA1C6E4', 'day, 10 to 3: sky blue'),
    'afternoon': ('#FF5891B3', '#FF6C9EBC', '#FF88B1C9', 'afternoon, 3 to 4:30: sea blue'),
    'driftwood': ('#FF7E90A0', '#FF90A0AD', '#FF99A8B4', 'golden hour, 4:30 to 5: silver blue haze'),
    'evening':   ('#FF608296', '#FF6F8FA3', '#FF86A1B2', 'evening, 5 to 5:30: misty blue-teal'),
    'sundown':   ('#FF707987', '#FF7E8794', '#FF939BA5', 'sundown, 5:30 to 6:30: storm grey'),
    'dusk':      ('#FF4F5D7C', '#FF58678A', '#FF65769D', 'dusk, 6:30 to 8: blue hour'),
    'night':     ('#FF040506', '#FF0E1014', '#FF2C3242', 'night, 8 to 5: near black into a night-blue glow (owner, 2026-12-16: graphite read grey, flat black read plain)'),
    # Not a phase: a deeper Day blue (white text about 2.4:1), offered in the
    # picker beside Day to keep all day (owner's call, 2026-12-04).
    'bay':       ('#FF8DB5D4', '#FF81ACCD', '#FF75A3C7', 'bay: a deeper sky blue, picked by hand'),
}
CORNERS = {'default': '@dimen/widget_radius', 'round': '36dp', 'soft': '16dp', 'square': '4dp'}


def lum(h):
    r, g, b = (int(h[i:i + 2], 16) / 255 for i in (3, 5, 7))
    f = lambda c: c / 12.92 if c <= 0.03928 else ((c + 0.055) / 1.055) ** 2.4
    return 0.2126 * f(r) + 0.7152 * f(g) + 0.0722 * f(b)


def contrast(h):
    return 1.05 / (lum(h) + 0.05)


# The Daily colour's other moods (owner's call, 2026-12-12: "not other
# colours, other skies: sometimes blue, sometimes cloudy, in between"). Each is
# the sky itself, its hue moved a little and its colour turned up or down, every
# stop at the SAME luminance as the sky's, so white text reads exactly as it
# does there. (hue shift in degrees, saturation factor, what.)
import colorsys
THEMES = {
    'clear': (6, 1.35, 'clear: a deeper, cleaner blue'),
    'cloudy': (0, 0.35, 'cloudy: grey-blue, the colour mostly gone'),
    'misty': (-16, 0.70, 'misty: a softer sea-teal haze'),
}
# Golden: the blue sky with the light's warmth where the day has it, a rose
# hint at dawn and a gold haze late in the day, never a brown or rose card
# (owner, 2026-12-12: "in between, still the blue sky"). Per phase: (hue in
# degrees, saturation); a phase not listed is the sky's own.
GOLDEN = {
    'dawn': (350, 0.12),
    'driftwood': (36, 0.15),
    'evening': (30, 0.13),
    'sundown': (22, 0.10),
}
GOLDEN_DAY = {'morning': 0.30, 'day': 0.34, 'afternoon': 0.38}
PHASES = ['dawn', 'morning', 'day', 'afternoon', 'driftwood', 'evening', 'sundown', 'dusk', 'night']


def rgb(h):
    return tuple(int(h[i:i + 2], 16) / 255 for i in (3, 5, 7))


def hexof(r, g, b):
    return '#FF' + ''.join(f'{max(0, min(255, round(c * 255))):02X}' for c in (r, g, b))


def recolour(h, shift, sat):
    """[h] with its hue moved [shift] degrees and its saturation times [sat], at its own luminance."""
    hue, l, s = colorsys.rgb_to_hls(*rgb(h))
    hue = (hue + shift / 360) % 1
    want = lum(h)
    lo, hi = 0.0, 1.0
    for _ in range(40):
        mid = (lo + hi) / 2
        if lum(hexof(*colorsys.hls_to_rgb(hue, mid, min(1, s * sat)))) < want:
            lo = mid
        else:
            hi = mid
    return hexof(*colorsys.hls_to_rgb(hue, (lo + hi) / 2, min(1, s * sat)))


def at(h, hue, sat):
    """[h] set to [hue] (degrees) at saturation [sat], at its own luminance."""
    want = lum(h)
    lo, hi = 0.0, 1.0
    for _ in range(40):
        mid = (lo + hi) / 2
        if lum(hexof(*colorsys.hls_to_rgb(hue / 360, mid, sat))) < want:
            lo = mid
        else:
            hi = mid
    return hexof(*colorsys.hls_to_rgb(hue / 360, (lo + hi) / 2, sat))


DAILY = {}
for theme, (shift, sat, what) in THEMES.items():
    for ph in PHASES:
        top, centre, glow, w = SKY[ph]
        DAILY[f'{theme}_{ph}'] = (recolour(top, shift, sat), recolour(centre, shift, sat), recolour(glow, shift, sat), f'{w.split(":")[0]}: {what}')
THEMES['golden'] = (0, 1, 'golden: the sky, with a rose dawn and a gold late day')
for ph in PHASES:
    top, centre, glow, w = SKY[ph]
    if ph in GOLDEN:
        hue, sat = GOLDEN[ph]

        def warm(h, hue=hue, sat=sat):
            return at(h, hue, sat)
        DAILY[f'golden_{ph}'] = (warm(top), warm(centre), warm(glow), f'{w.split(":")[0]}: golden')
    elif ph in GOLDEN_DAY:
        # By day the sky stays blue and the sun's warmth sits in its glow
        # corner, so Golden reads golden at noon too, never a brown card.
        DAILY[f'golden_{ph}'] = (top, centre, at(glow, 40, GOLDEN_DAY[ph]), f'{w.split(":")[0]}: golden, a warm glow')
    else:
        DAILY[f'golden_{ph}'] = (top, centre, glow, f'{w.split(":")[0]}: golden (the sky\'s own)')

# Summer: the white sky of a summer day, morning to afternoon, a pale haze
# with DARK text (the only light phases; Sky.Light carries their roles), the
# sky's own colours before and after.
SUMMER = {
    'morning':   ('#FFDDE9F4', '#FFE8F0F8', '#FFF3F8FC'),
    'day':       ('#FFE3EDF6', '#FFEDF3F9', '#FFF8FBFD'),
    'afternoon': ('#FFE0E9F1', '#FFEAF0F6', '#FFF5F8FB'),
}
# The roles on those (centre, accent, ink, sub): a deep sky blue for the caps
# and bars, a blue-black ink, a slate line; each 4.5:1 or more on the haze.
SUMMER_ROLES = ('#FF2E6A9E', '#FF13283C', '#FF4B5E71')
THEMES['summer'] = (0, 1, 'summer: a white haze by day')
for ph in PHASES:
    top, centre, glow, w = SKY[ph]
    if ph in SUMMER:
        top, centre, glow = SUMMER[ph]
    DAILY[f'summer_{ph}'] = (top, centre, glow, f'{w.split(":")[0]}: summer')

if RES:
    kt = os.path.join(RES, '..', 'kotlin', 'com', 'blessing', 'dates', 'WidgetDaily.kt')
    rows = []
    for theme in THEMES:
        cells = ', '.join(f'"{ph}" to R.drawable.sky_{theme}_{ph}_default' for ph in PHASES)
        rows.append(f'        "{theme}" to mapOf({cells}),')
    centres = []
    for theme in THEMES:
        cells = ', '.join(f'"{ph}" to 0x{DAILY[f"{theme}_{ph}"][1][1:]}.toInt()' for ph in PHASES)
        centres.append(f'        "{theme}" to mapOf({cells}),')
    with open(kt, 'w', encoding='utf-8', newline='\n') as f:
        f.write('''package com.blessing.dates

// Generated by tool/widgets/gen_sky.py: the Daily colour's other kinds, each
// phase's "_default" drawable and its centre colour. The sky's own are in
// WidgetLook (Look.DAILY, WidgetPalette.SOLIDS).
internal object WidgetDaily {
    /** The kinds after the sky, in the picker's order. */
    val KINDS = listOf(''' + ', '.join(f'"{t}"' for t in THEMES) + ''')

    val DRAWABLES: Map<String, Map<String, Int>> = mapOf(
''' + '\n'.join(rows) + '''
    )

    val CENTRES: Map<String, Map<String, Int>> = mapOf(
''' + '\n'.join(centres) + '''
    )
}
''')


# Cloudy carries soft white clouds by day, low in the bottom-right corner,
# away from the text; a layer over the gradient, never tinted.
CLOUDY_CLOUDS = {'cloudy_morning', 'cloudy_day', 'cloudy_afternoon', 'cloudy_driftwood'}
CLOUD = [  # (width, height, right, bottom) dp, one white at low alpha
    (78, 26, 16, 12), (40, 30, 44, 22), (30, 22, 26, 26),
    (46, 16, 112, 34), (24, 16, 126, 40),
]


def clouds():
    return ''.join(f"""
    <item
        android:width="{w}dp"
        android:height="{h}dp"
        android:bottom="{b}dp"
        android:gravity="bottom|end"
        android:right="{r}dp">
        <shape android:shape="oval">
            <solid android:color="#30FFFFFF" />
        </shape>
    </item>""" for w, h, r, b in CLOUD)


if RES:
    kt = os.path.join(RES, '..', 'kotlin', 'com', 'blessing', 'dates', 'WidgetDaily.kt')
    with open(kt, encoding='utf-8') as f:
        src = f.read()
    light = ', '.join(f'"{ph}" to Sky.Light(0x{SUMMER[ph][1][1:]}.toInt(), 0x{SUMMER_ROLES[0][1:]}.toInt(), 0x{SUMMER_ROLES[1][1:]}.toInt(), 0x{SUMMER_ROLES[2][1:]}.toInt())' for ph in SUMMER)
    src = src.rstrip().rstrip('}') + f"""
    /** The light phases (dark text) of each kind: Summer's white haze. */
    val LIGHT: Map<String, Map<String, Sky.Light>> = mapOf(
        "summer" to mapOf({light}),
    )
}}
"""
    with open(kt, 'w', encoding='utf-8', newline='\n') as f:
        f.write(src)

# The glow corner was far lighter than the rest (owner, 2026-12-12: "very
# much lighter on the right"): it keeps 75% of its lift over the centre (60% read flat).
GLOW_LIFT = 0.75


def softer(centre, glow):
    c, g = rgb(centre), rgb(glow)
    return hexof(*(a + (b - a) * GLOW_LIFT for a, b in zip(c, g)))


for k, (top, centre, glow, what) in list(SKY.items()) + list(DAILY.items()):
    glow = softer(centre, glow)
    print(f'{k:7} top {contrast(top):.2f}  centre {contrast(centre):.2f}  glow {contrast(glow):.2f}')
    if not RES:
        continue
    for corner, radius in CORNERS.items():
        if k in CLOUDY_CLOUDS:
            with open(os.path.join(RES, 'drawable', f'sky_{k}_{corner}.xml'), 'w', encoding='utf-8', newline='\n') as f:
                f.write(f'''<?xml version="1.0" encoding="utf-8"?>
<!-- The Daily colour at {what}, with soft white clouds low in the bottom-right
     corner, away from the text; "{corner}" corners. Generated by gen_sky.py. -->
<layer-list xmlns:android="http://schemas.android.com/apk/res/android">
    <item>
        <shape android:shape="rectangle">
            <gradient
                android:angle="315"
                android:centerColor="{centre}"
                android:endColor="{glow}"
                android:startColor="{top}"
                android:type="linear" />
            <corners android:radius="{radius}" />
        </shape>
    </item>{clouds()}
</layer-list>
''')
            continue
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
