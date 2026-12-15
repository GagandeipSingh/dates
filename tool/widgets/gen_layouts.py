"""The Dates widgets' layouts, in the app's own language: the phone's sans, bold
numerals, inner cards and tinted icon tiles (the Today tab's cards), after
iOS's Calendar widgets and One UI's. Also writes WidgetIds.kt (the month
grid's view ids). Every numeral takes the height left to it (autosize), so
one layout serves a range of launcher cells without clipping."""
import os, sys
RES, KT = sys.argv[1], sys.argv[2]
HEAD = '<?xml version="1.0" encoding="utf-8"?>\n'
NL = '\n'


WIDGETS = []


def w(p, s):
    WIDGETS.append(p[:-4])
    with open(os.path.join(RES, 'layout', p), 'w', encoding='utf-8', newline='\n') as f:
        f.write(HEAD + s)


def ind(s, n):
    pad = ' ' * n
    return NL.join(pad + l if l.strip() else l for l in s.split(NL))


def attrs(**kw):
    return ''.join(f'{NL}    android:{k.replace("__", ":").replace("_", "_")}="{v}"' for k, v in kw.items())


# A fine light edge over the card (option C, 2026-12-02): the corner is set in
# code (Look.cornered), its alpha too; gone where the look has none.
EDGE = '''
    <ImageView
        android:id="@+id/edge"
        android:layout_width="match_parent"
        android:layout_height="match_parent"
        android:importantForAccessibility="no"
        android:scaleType="fitXY"
        android:src="@drawable/widget_edge_default"
        android:visibility="gone" />
'''


def steps(n, cur):
    """A row of n short bars, the current one a wider pill (HomeWidgets.steps):
    the parts of the day on Time, the days of the week on Today and Date. Each
    slot holds a short bar and a wide one, one of them gone, as a launcher
    cannot set a weight. The layout's own state is the widget list's preview."""
    alpha = lambda k: '#EBFFFFFF' if k == cur else ('#78FFFFFF' if k < cur else '#38FFFFFF')
    out = []
    for k in range(n):
        end = '' if k == n - 1 else f'{NL}    android:layout_marginEnd="4dp"'
        for wide in (False, True):
            vid = f'stepw{k}' if wide else f'step{k}'
            shown = (k == cur) == wide
            out.append(f'''<ImageView
    android:id="@+id/{vid}"
    android:layout_width="0dp"
    android:layout_height="4dp"
    android:layout_weight="{'2.2' if wide else '1'}"{end}
    android:importantForAccessibility="no"
    android:scaleType="fitXY"
    android:src="@drawable/widget_step"
    android:tint="{alpha(k)}"{'' if shown else NL + '    android:visibility="gone"'} />''')
    body = NL.join(ind(o, 4) for o in out)
    return f'''<LinearLayout
    android:id="@+id/steps"
    android:layout_width="match_parent"
    android:layout_height="4dp"
    android:layout_marginTop="4dp"
    android:orientation="horizontal">
{body}
</LinearLayout>'''


def root(comment, bg, body, art=False, edge=False, inset=None):
    # inset: a transparent band above and below the card, so a tall launcher
    # cell (a 5 x 5 grid) holds a card a little shorter than itself.
    a = '''
    <ImageView
        android:id="@+id/art"
        android:layout_width="130dp"
        android:layout_height="130dp"
        android:layout_gravity="top|end"
        android:layout_marginTop="-34dp"
        android:layout_marginEnd="-34dp"
        android:importantForAccessibility="no"
        android:src="@drawable/wi_sparkle"
        android:visibility="gone" />
''' if art else ''
    x = f'''<!-- {comment} -->
<FrameLayout xmlns:android="http://schemas.android.com/apk/res/android"
    android:id="@android:id/background"
    android:layout_width="match_parent"
    android:layout_height="match_parent"
    android:background="@drawable/widget_outline_default"
    android:clipToOutline="true">

    <ImageView
        android:id="@+id/bg"
        android:layout_width="match_parent"
        android:layout_height="match_parent"
        android:importantForAccessibility="no"
        android:scaleType="fitXY"
        android:src="@drawable/{bg}" />
{a}
{ind(body, 4)}
{EDGE if edge else ''}</FrameLayout>
'''
    # Every widget: an outer frame whose top and bottom padding the code sets
    # from the cell's height, so a tall cell (a 5 x 5 grid) holds a card a
    # little shorter than itself, with the wallpaper showing above and below.
    if True:
        inset = inset or '0dp'
        x = x.split('\n', 1)
        card = x[1].replace('<FrameLayout xmlns:android="http://schemas.android.com/apk/res/android"\n', '<FrameLayout\n', 1)
        x = f'''{x[0]}
<FrameLayout xmlns:android="http://schemas.android.com/apk/res/android"
    android:id="@+id/inset"
    android:layout_width="match_parent"
    android:layout_height="match_parent"
    android:paddingTop="{inset}"
    android:paddingBottom="{inset}">

{ind(card.rstrip(), 4)}
</FrameLayout>
'''
    return x


# The phone's own sans (Samsung's on a Galaxy, Google's on a Pixel): a launcher
# inflates the widget in its own process and ignores an app's bundled font.
FONT = {'r': ('sans-serif', 'normal'), 'm': ('sans-serif-medium', 'normal'), 's': ('sans-serif-medium', 'normal'), 'b': ('sans-serif', 'bold')}


def tv(id, text, size, colour, weight='m', width='wrap_content', height='wrap_content', auto=None,
       gravity=None, caps=False, extra=None, lines=1):
    ex = dict(extra or {})
    if auto:
        ex.update({'autoSizeMaxTextSize': f'{auto[1]}sp', 'autoSizeMinTextSize': f'{auto[0]}sp',
                   'autoSizeStepGranularity': '1sp', 'autoSizeTextType': 'uniform'})
    if gravity:
        ex['gravity'] = gravity
    if caps:
        ex['letterSpacing'] = '0.06'
    body = ''.join(f'{NL}    android:{k}="{v}"' for k, v in ex.items())
    idl = f'{NL}    android:id="@+id/{id}"' if id else ''
    return f'''<TextView{idl}
    android:layout_width="{width}"
    android:layout_height="{height}"{body}
    android:ellipsize="end"
    android:fontFamily="{FONT[weight][0]}"
    android:fontFeatureSettings="tnum"
    android:includeFontPadding="false"
    android:maxLines="{lines}"
    android:text="{text}"
    android:textColor="@color/{colour}"
    android:textSize="{size}sp"
    android:textStyle="{FONT[weight][1]}" />'''


def numeral(id, lo, hi, colour, gravity, weight_=1, extra=None):
    ex = {'layout_weight': str(weight_)}
    ex.update(extra or {})
    return tv(id, '1', hi, colour, 'b', width='match_parent', height='0dp', auto=(lo, hi),
              gravity=gravity, extra=ex)


def bar(prefix, track, fill, extra=None):
    """A progress bar: a pill track and its fill (a bitmap drawn to the
    fraction in code), both tinted in code."""
    ex = ''.join(f'{NL}    android:{k}="{v}"' for k, v in (extra or {}).items())
    return f"""<FrameLayout
    android:id="@+id/{prefix}_box"
    android:layout_width="match_parent"
    android:layout_height="6dp"{ex}>

    <ImageView
        android:id="@+id/{prefix}_track"
        android:layout_width="match_parent"
        android:layout_height="match_parent"
        android:importantForAccessibility="no"
        android:scaleType="fitXY"
        android:src="@drawable/widget_bar"
        android:tint="@color/{track}" />

    <ImageView
        android:id="@+id/{prefix}_fill"
        android:layout_width="match_parent"
        android:layout_height="match_parent"
        android:importantForAccessibility="no"
        android:scaleType="fitXY"
        android:src="@drawable/widget_bar"
        android:tint="@color/{fill}" />
</FrameLayout>"""


def progress(prefix, title_id, title, sub_id, sub, title_sp, on=True, gap=7):
    """The title and its percentage on one line, the bar, the days left:
    a progress card as iOS's and One UI's widgets draw one."""
    ink, subc, track = ('widget_on', 'widget_on_sub', 'widget_on_track') if on else ('widget_ink', 'widget_sub', 'widget_track')
    return f"""<LinearLayout
    android:layout_width="match_parent"
    android:layout_height="wrap_content"
    android:orientation="vertical">

    <LinearLayout
        android:layout_width="match_parent"
        android:layout_height="wrap_content"
        android:gravity="center_vertical"
        android:orientation="horizontal">

{ind(tv(title_id, title, title_sp, ink, 'b', width='0dp', auto=(10, title_sp), extra={'layout_weight': '1'}), 8)}

{ind(tv(prefix + '_text', '92%', 12, subc, 's', extra={'layout_marginStart': '6dp'}), 8)}
    </LinearLayout>

{ind(bar(prefix, track, ink, extra={'layout_marginTop': f'{gap}dp'}), 4)}

{ind(tv(sub_id, sub, 11, subc, 'm', width='match_parent', auto=(8, 11), extra={'layout_marginTop': f'{gap - 2}dp'}), 4)}
</LinearLayout>"""


def card(id, inner, width='match_parent', height='wrap_content', extra=None, pad='10dp', tint='widget_on_card'):
    """An inner card: a rounded fill (coloured in code) behind its content."""
    ex = ''.join(f'{NL}    android:{k}="{v}"' for k, v in (extra or {}).items())
    return f'''<FrameLayout
    android:layout_width="{width}"
    android:layout_height="{height}"{ex}>

    <ImageView
        android:id="@+id/{id}"
        android:layout_width="match_parent"
        android:layout_height="match_parent"
        android:importantForAccessibility="no"
        android:scaleType="fitXY"
        android:src="@drawable/widget_card"
        android:tint="@color/{tint}" />

    <LinearLayout
        android:layout_width="match_parent"
        android:layout_height="match_parent"
        android:gravity="center_vertical"
        android:orientation="horizontal"
        android:padding="{pad}">

{ind(inner, 8)}
    </LinearLayout>
</FrameLayout>'''


def progress_card(n, prefix, title_id, title, sub_id, sub, title_sp, height='wrap_content', extra=None, pad='10dp', gap=7):
    return card(f'card{n}', progress(prefix, title_id, title, sub_id, sub, title_sp, gap=gap), height=height, extra=extra, pad=pad)


def spacer(h=True):
    return '''<FrameLayout
    android:layout_width="match_parent"
    android:layout_height="0dp"
    android:layout_weight="1" />''' if h else '''<FrameLayout
    android:layout_width="0dp"
    android:layout_height="match_parent"
    android:layout_weight="1" />'''


# ---- 1 x 1: the weekday and the date, as the iOS Calendar icon reads --------
w('widget_tiny.xml', root('Both date widgets at 1 x 1: the weekday in colour over the date, bold.', 'sky_day_default', f'''<LinearLayout
    android:layout_width="match_parent"
    android:layout_height="match_parent"
    android:gravity="center_horizontal"
    android:orientation="vertical"
    android:paddingStart="6dp"
    android:paddingTop="10dp"
    android:paddingEnd="6dp"
    android:paddingBottom="8dp">

{ind(tv('weekday', 'TUE', 11, 'widget_on', 's', width='match_parent', gravity='center_horizontal', caps=True, auto=(8, 11)), 4)}

{ind(numeral('day', 18, 46, 'widget_on', 'center'), 4)}

{ind(tv('month', 'DEC', 11, 'widget_on', 's', width='match_parent', gravity='center_horizontal', caps=True, auto=(8, 11), extra={'visibility': 'gone'}), 4)}
</LinearLayout>'''))

# ---- one row ----------------------------------------------------------------
w('widget_row.xml', root('Both date widgets one row high: the weekday in colour over the date, the month short (2 Dec) so it runs as wide as the Time row beside it; with the width, an inner card (Today: the year ring; Date: the week).', 'sky_day_default', f'''<LinearLayout
    android:layout_width="match_parent"
    android:layout_height="match_parent"
    android:gravity="center_vertical"
    android:orientation="horizontal"
    android:paddingStart="20dp"
    android:paddingEnd="10dp"
    android:paddingTop="2dp">

    <LinearLayout
        android:layout_width="0dp"
        android:layout_height="wrap_content"
        android:layout_weight="1"
        android:orientation="vertical">

{ind(tv('weekday', 'TUESDAY', 11, 'widget_on', 's', width='match_parent', caps=True).replace('"0.06"', '"0.12"'), 8)}

        <!-- The date and the week under it, the week as wide as the date. -->
        <LinearLayout
            android:layout_width="wrap_content"
            android:layout_height="wrap_content"
            android:layout_marginTop="2dp"
            android:minWidth="64dp"
            android:orientation="vertical">

{ind(tv('day', '1 Dec', 22, 'widget_on', 'b'), 12)}

{ind(steps(7, 1), 12)}
        </LinearLayout>
    </LinearLayout>

{ind(card('card0', progress('ring', 'week', '2026', 'info', '30 days left', 14, gap=6), width='118dp', extra={'id': '@+id/side_box', 'layout_marginStart': '10dp'}, pad='10dp'), 4)}
</LinearLayout>''', edge=True))

# ---- Today, square ------------------------------------------------------------
w('widget_today.xml', root('"Today", square: the weekday in caps, the date as large as the cell allows, the month, and the year in an inner card (its ring, its percentage, the days left). A faint glyph on a weekend or a special day.', 'sky_day_default', f'''<LinearLayout
    android:layout_width="match_parent"
    android:layout_height="match_parent"
    android:orientation="vertical"
    android:padding="14dp">

{ind(tv('weekday', 'TUESDAY', 12, 'widget_on', 's', width='match_parent', caps=True, auto=(9, 12)), 4)}

{ind(numeral('day', 26, 60, 'widget_on', 'start|center_vertical', extra={'layout_marginStart': '-2dp'}), 4)}

{ind(tv('month', 'December', 16, 'widget_on', 's', width='match_parent', auto=(12, 16)), 4)}

{ind(progress_card(0, 'ring', 'ring_title', '2026', 'ring_sub', '30 days left', 14, extra={'layout_marginTop': '10dp'}, pad='10dp', gap=6), 4)}
</LinearLayout>''', art=True))

# ---- Today, wide: the date and the app's two ring cards ------------------------
w('widget_today_wide.xml', root('"Today", wide: the weekday, the date as large as fits and the month and year on the left; on the right the Today tab\'s two ring cards, the year and the month.', 'sky_day_default', f'''<LinearLayout
    android:layout_width="match_parent"
    android:layout_height="match_parent"
    android:orientation="horizontal"
    android:padding="14dp">

    <LinearLayout
        android:layout_width="0dp"
        android:layout_height="match_parent"
        android:layout_marginStart="2dp"
        android:layout_weight="0.8"
        android:orientation="vertical">

{ind(tv('weekday', 'TUESDAY', 12, 'widget_on', 's', width='match_parent', caps=True, auto=(9, 12)), 8)}

{ind(numeral('day', 30, 60, 'widget_on', 'start|center_vertical', extra={'layout_marginStart': '-3dp'}), 8)}

{ind(tv('month', 'December 2026', 16, 'widget_on', 's', width='match_parent', auto=(10, 16)), 8)}
    </LinearLayout>

    <LinearLayout
        android:layout_width="0dp"
        android:layout_height="match_parent"
        android:layout_marginStart="12dp"
        android:layout_weight="1.2"
        android:orientation="vertical">

{ind(progress_card(0, 'ring', 'ring_title', '2026', 'ring_sub', '30 days left', 15, height='0dp', extra={'layout_weight': '1'}, pad='11dp', gap=6), 8)}

{ind(progress_card(1, 'ring2', 'ring2_title', 'December', 'ring2_sub', '30 days left', 15, height='0dp', extra={'layout_weight': '1', 'layout_marginTop': '8dp'}, pad='11dp', gap=6), 8)}
    </LinearLayout>
</LinearLayout>''', art=True))


# ---- the month grid -------------------------------------------------------------
def marked(n, cell, prefix='cm'):
    # A cell with its mark (today's circle, a date's dot) as an image IN FRONT
    # of the number: ColorOS darkens whatever sits behind text in a dark widget
    # (the orange circle drew brown). Today's circle carries its own number.
    return f'''<FrameLayout
    android:layout_width="0dp"
    android:layout_height="match_parent"
    android:layout_weight="1">

{ind(cell, 4)}

    <ImageView
        android:id="@+id/{prefix}{n}"
        android:layout_width="match_parent"
        android:layout_height="match_parent"
        android:importantForAccessibility="no"
        android:scaleType="centerInside"
        android:visibility="gone" />
</FrameLayout>'''


def grid(head_sp, cell_sp, row_h=None, lift=None, marks=True):
    # lift: padding under each number, so a dot fits below it (the compact month).
    # marks: each number gets an image behind it for its circle or dot.
    heads = NL.join(ind(tv(f'h{i}', 'MTWTFSS'[i], head_sp, 'widget_sub', 's', width='0dp', gravity='center', extra={'layout_weight': '1'}), 4) for i in range(7))
    rows = []
    for r in range(6):
        def cell(n):
            pad = {'paddingBottom': lift} if lift else {}
            # A month starting on a Tuesday (December 2026), as the list's previews show it.
            text = str(n) if 0 < n < 32 else ''
            if marks:
                return marked(n, tv(f'c{n}', text, cell_sp, 'widget_ink', 'm', width='match_parent', height='match_parent',
                                    gravity='center', auto=(7, cell_sp), extra=pad or None))
            return tv(f'c{n}', text, cell_sp, 'widget_ink', 'm', width='0dp', height='match_parent', gravity='center',
                      auto=(7, cell_sp), extra={'layout_weight': '1', **pad})
        cells = NL.join(ind(cell(r * 7 + i), 4) for i in range(7))
        rows.append(f'''<LinearLayout
    android:id="@+id/row{r}"
    android:layout_width="match_parent"
    {f'android:layout_height="{row_h}"' if row_h else 'android:layout_height="0dp"' + NL + '    android:layout_weight="1"'}
    android:orientation="horizontal">
{cells}
</LinearLayout>''')
    return f'''<LinearLayout
    android:layout_width="match_parent"
    android:layout_height="wrap_content"
    android:layout_marginBottom="2dp"
    android:orientation="horizontal">
{heads}
</LinearLayout>

{NL.join(rows)}'''


w('widget_date.xml', root('"Date", square: the month as iOS\'s and One UI\'s calendar widgets draw it, today circled in colour, under the month\'s name.', 'widget_bg_default', f'''<LinearLayout
    android:layout_width="match_parent"
    android:layout_height="match_parent"
    android:orientation="vertical"
    android:paddingStart="10dp"
    android:paddingTop="12dp"
    android:paddingEnd="10dp"
    android:paddingBottom="8dp">

{ind(tv('month', 'DECEMBER', 12, 'widget_accent_text', 's', width='match_parent', caps=True, auto=(9, 12), extra={'layout_marginStart': '6dp', 'layout_marginBottom': '6dp'}), 4)}

{ind(grid(9, 12), 4)}
</LinearLayout>'''))

w('widget_date_wide.xml', root('"Date", wide: the weekday in colour, the date bold and as large as fits, the month and week on the left; the month, today circled, on the right.', 'widget_bg_default', f'''<LinearLayout
    android:layout_width="match_parent"
    android:layout_height="match_parent"
    android:orientation="horizontal"
    android:padding="14dp">

    <LinearLayout
        android:layout_width="0dp"
        android:layout_height="match_parent"
        android:layout_marginStart="2dp"
        android:layout_weight="0.85"
        android:orientation="vertical">

{ind(tv('weekday', 'TUESDAY', 12, 'widget_accent_text', 's', width='match_parent', caps=True, auto=(9, 12)), 8)}

{ind(numeral('day', 30, 60, 'widget_ink', 'start|center_vertical', extra={'layout_marginStart': '-3dp'}), 8)}

{ind(tv('info', 'December 2026', 15, 'widget_ink', 's', width='match_parent', auto=(11, 15)), 8)}

{ind(tv('week', 'Week 49', 12, 'widget_sub', 'm', width='match_parent', auto=(9, 12), extra={'layout_marginTop': '2dp'}), 8)}
    </LinearLayout>

    <LinearLayout
        android:layout_width="0dp"
        android:layout_height="match_parent"
        android:layout_marginStart="10dp"
        android:layout_weight="1.15"
        android:orientation="vertical">

{ind(grid(9, 12), 8)}
    </LinearLayout>
</LinearLayout>'''))


# ---- the week: a strip under the date, for cells too small for the month -------
def strip(cell_sp, edge=None):
    # A narrow cell (a 2 x 2 on a 5-column grid) lends the strip the side padding.
    edges = '' if edge is None else f'\n    android:layout_marginStart="{edge}"\n    android:layout_marginEnd="{edge}"'
    heads = NL.join(ind(tv(f'wh{i}', 'MTWTFSS'[i], 10, 'widget_sub', 's', width='0dp', gravity='center', extra={'layout_weight': '1'}), 4) for i in range(7))
    days = NL.join(ind(marked(i, tv(f'wd{i}', '30' if i == 0 else str(i), cell_sp, 'widget_ink', 'm', width='match_parent', height='match_parent',
                          gravity='center', auto=(9, cell_sp)), 'wm'), 4) for i in range(7))
    return f"""<LinearLayout
    android:layout_width="match_parent"
    android:layout_height="wrap_content"
    android:layout_marginTop="10dp"{edges}
    android:orientation="horizontal">
{heads}
</LinearLayout>

<LinearLayout
    android:layout_width="match_parent"
    android:layout_height="26dp"
    android:layout_marginTop="4dp"{edges}
    android:orientation="horizontal">
{days}
</LinearLayout>"""


w('widget_week.xml', root('"Date", square and small: the weekday in colour, the date as large as fits, the month, and this week underneath with today circled. Three columns and wider get roomier sides in code.', 'widget_bg_default', f"""<LinearLayout
    android:id="@+id/week_body"
    android:layout_width="match_parent"
    android:layout_height="match_parent"
    android:clipToPadding="false"
    android:orientation="vertical"
    android:paddingStart="14dp"
    android:paddingTop="14dp"
    android:paddingEnd="10dp"
    android:paddingBottom="12dp">

{ind(tv('weekday', 'TUESDAY', 11, 'widget_accent_text', 's', width='match_parent', caps=True, auto=(9, 11)), 4)}

{ind(numeral('day', 24, 56, 'widget_ink', 'start|center_vertical', extra={'layout_marginStart': '-2dp'}), 4)}

{ind(tv('info', 'December', 13, 'widget_ink', 's', width='match_parent', auto=(11, 13)), 4)}

{ind(strip(10, '-6dp'), 4)}
</LinearLayout>"""))

w('widget_week_wide.xml', root('"Date", wide but short: the weekday and the week of the year on top, the date large beside the month and year, and this week underneath with today circled.', 'widget_bg_default', f"""<LinearLayout
    android:layout_width="match_parent"
    android:layout_height="match_parent"
    android:orientation="vertical"
    android:paddingStart="16dp"
    android:paddingTop="14dp"
    android:paddingEnd="12dp"
    android:paddingBottom="12dp">

    <LinearLayout
        android:layout_width="match_parent"
        android:layout_height="wrap_content"
        android:gravity="center_vertical"
        android:orientation="horizontal">

{ind(tv('weekday', 'TUESDAY', 12, 'widget_accent_text', 's', width='0dp', caps=True, auto=(9, 12), extra={'layout_weight': '1'}), 8)}

{ind(tv('week', 'Week 49 · Day 335', 10, 'widget_sub', 'm', extra={'layout_marginStart': '10dp'}), 8)}
    </LinearLayout>

    <LinearLayout
        android:layout_width="match_parent"
        android:layout_height="0dp"
        android:layout_weight="1"
        android:baselineAligned="false"
        android:gravity="center_vertical"
        android:orientation="horizontal">

{ind(tv('day', '1', 80, 'widget_ink', 'b', width='0dp', height='match_parent', auto=(24, 80), gravity='start|center_vertical', extra={'layout_weight': '0.36', 'layout_marginStart': '-3dp'}), 8)}

        <LinearLayout
            android:layout_width="0dp"
            android:layout_height="wrap_content"
            android:layout_marginStart="8dp"
            android:layout_weight="0.64"
            android:orientation="vertical">

{ind(tv('info', 'December 2026', 17, 'widget_ink', 's', width='match_parent', auto=(11, 17)), 12)}

{ind(tv('info2', '16 days left this year', 12, 'widget_sub', 'm', width='match_parent', auto=(9, 12), extra={'layout_marginTop': '3dp'}), 12)}
        </LinearLayout>
    </LinearLayout>

{ind(strip(11), 4)}
</LinearLayout>"""))


# ---- Coming up: the nearest one large, the rest as a list (iOS's and One UI's countdowns) --
def tile(i, dp, icon, colour):
    return f"""<FrameLayout
    android:layout_width="{dp}dp"
    android:layout_height="{dp}dp">

    <ImageView
        android:id="@+id/up{i}_tile"
        android:layout_width="match_parent"
        android:layout_height="match_parent"
        android:importantForAccessibility="no"
        android:scaleType="fitXY"
        android:src="@drawable/widget_tile"
        android:tint="{colour.replace('#FF', '#24')}" />

    <ImageView
        android:id="@+id/up{i}_icon"
        android:layout_width="{round(dp * 0.56)}dp"
        android:layout_height="{round(dp * 0.56)}dp"
        android:layout_gravity="center"
        android:importantForAccessibility="no"
        android:src="@drawable/{icon}"
        android:tint="{colour}" />
</FrameLayout>"""


ITEMS = [('wi_weekend', '#FFF08A1D', '4 days', 'Weekend'), ('wi_month', '#FF1E7BF2', '31 days', 'January'),
         ('wi_new_year', '#FFE5407F', '31 days', 'New Year'), ('wi_leap', '#FF6A4CF5', '455 days', 'Leap day')]


def row(i):
    icon, colour, count, label = ITEMS[i]
    return f"""<LinearLayout
    android:layout_width="match_parent"
    android:layout_height="0dp"
    android:layout_weight="1"
    android:gravity="center_vertical"
    android:orientation="horizontal">

{ind(tile(i, 26, icon, colour), 4)}

    <LinearLayout
        android:layout_width="0dp"
        android:layout_height="wrap_content"
        android:layout_marginStart="10dp"
        android:layout_weight="1"
        android:orientation="vertical">

{ind(tv(f'up{i}_label', label, 13, 'widget_ink', 's', width='match_parent', auto=(10, 13)), 8)}

{ind(tv(f'up{i}_count', count, 12, 'widget_sub', 'm', width='match_parent', auto=(9, 12), extra={'layout_marginTop': '1dp'}), 8)}
    </LinearLayout>
</LinearLayout>"""


rows = (NL * 2).join(row(i) for i in (1, 2, 3))
LIST = f"""<LinearLayout
    android:layout_width="match_parent"
    android:layout_height="match_parent"
    android:orientation="vertical">

{ind(rows, 4)}
</LinearLayout>"""
DATES = ['Sat, 5 Dec', 'Fri, 1 Jan', 'Fri, 1 Jan', 'Tue, 29 Feb 2028']


def agenda_row(i, gap='10dp', bar='30dp', label_sp=13, count_sp=11):
    """One date beside the month: a colour bar, what, and how far."""
    icon, colour, count, label = ITEMS[i]
    return f"""<LinearLayout
    android:layout_width="match_parent"
    android:layout_height="wrap_content"{'' if i == 0 else NL + f'    android:layout_marginTop="{gap}"'}
    android:baselineAligned="false"
    android:gravity="center_vertical"
    android:orientation="horizontal">

    <ImageView
        android:id="@+id/up{i}_tile"
        android:layout_width="3dp"
        android:layout_height="{bar}"
        android:importantForAccessibility="no"
        android:scaleType="fitXY"
        android:src="@drawable/widget_bar"
        android:tint="{colour}" />

    <LinearLayout
        android:layout_width="0dp"
        android:layout_height="wrap_content"
        android:layout_marginStart="10dp"
        android:layout_weight="1"
        android:orientation="vertical">

{ind(tv(f'up{i}_label', label, label_sp, 'widget_ink', 's', width='match_parent', auto=(10, label_sp)), 8)}

{ind(tv(f'up{i}_count', count, count_sp, 'widget_sub', 'm', width='match_parent', auto=(9, count_sp), extra={'layout_marginTop': '1dp'}), 8)}
    </LinearLayout>
</LinearLayout>"""


def upcoming(name, what, pad, gap, row_h,  # row_h: unused now, the weeks share the height
             head_sp, cell_sp, month_sp, agenda, list_top='8dp', lift=None, list_start='22dp', inset=None, month_w='1.5'):
    # list_top: the list sits a little lower than the month's name, level with its days.
    w(name, root(f'"Coming up" {what}: this month on the left, your dates and holidays marked in their colours and today circled; the next three on the right, each with its colour bar, what, and how far.', 'widget_bg_default', f"""<LinearLayout
    android:layout_width="match_parent"
    android:layout_height="match_parent"
    android:baselineAligned="false"
    android:gravity="center_vertical"
    android:orientation="horizontal"
    android:paddingStart="{pad[0]}"
    android:paddingTop="{pad[1]}"
    android:paddingEnd="{pad[2]}"
    android:paddingBottom="{pad[1]}">

    <LinearLayout
        android:layout_width="0dp"
        android:layout_height="match_parent"
        android:layout_weight="{month_w}"
        android:orientation="vertical">

{ind(tv('month', 'DECEMBER', month_sp, 'widget_accent_text', 's', width='match_parent', caps=True, auto=(9, month_sp), extra={'layout_marginStart': '6dp', 'layout_marginBottom': gap}), 8)}

{ind(grid(head_sp, cell_sp, None, lift, marks=True), 8)}
    </LinearLayout>

    <LinearLayout
        android:layout_width="0dp"
        android:layout_height="wrap_content"
        android:layout_marginStart="{list_start}"
        android:layout_marginTop="{list_top}"
        android:layout_weight="1"
        android:orientation="vertical">

{ind((NL * 2).join(agenda_row(i, **agenda) for i in range(3)), 8)}
    </LinearLayout>
</LinearLayout>""", inset=inset))


# Two rows of a 5-column grid: compact. Taller cells (a 4-column grid, or the
# user's own resize) get the roomy twin, so the month never stretches.
# Short cells (a 5 x 6 grid): compact, so a six-week month still fits.
upcoming('widget_upcoming.xml', 'two short rows', ('20dp', '16dp', '20dp'), '8dp', '22dp', 9, 11, 12, {'gap': '12dp', 'bar': '28dp', 'label_sp': 13, 'count_sp': 11}, list_top='4dp', lift='4dp', list_start='14dp', month_w='2.3')
# Two rows of a 5 x 5 grid: the same, a size up.
upcoming('widget_upcoming_mid.xml', 'two rows', ('20dp', '16dp', '20dp'), '8dp', '26dp', 9, 12, 12, {'gap': '14dp', 'bar': '28dp', 'label_sp': 13, 'count_sp': 11}, lift='4dp', list_start='16dp', month_w='2.3')
upcoming('widget_upcoming_tall.xml', 'tall', ('16dp', '26dp', '18dp'), '12dp', '28dp', 11, 14, 14,
         {'gap': '22dp', 'bar': '40dp', 'label_sp': 15, 'count_sp': 13}, lift='4dp', list_start='14dp', month_w='2.6')


def strip_item(i, label_sp=13, count_sp=11):
    """One date under the month, side by side with the next two: a colour dot, what, and how far."""
    icon, colour, count, label = ITEMS[i]
    return f"""<LinearLayout
    android:layout_width="0dp"
    android:layout_height="wrap_content"
    android:layout_weight="1"{'' if i == 0 else NL + '    android:layout_marginStart="8dp"'}
    android:baselineAligned="false"
    android:orientation="horizontal">

    <ImageView
        android:id="@+id/up{i}_tile"
        android:layout_width="8dp"
        android:layout_height="8dp"
        android:layout_marginTop="5dp"
        android:importantForAccessibility="no"
        android:src="@drawable/widget_dot"
        android:tint="{colour}" />

    <LinearLayout
        android:layout_width="0dp"
        android:layout_height="wrap_content"
        android:layout_marginStart="6dp"
        android:layout_weight="1"
        android:orientation="vertical">

{ind(tv(f'up{i}_label', label, label_sp, 'widget_ink', 's', width='match_parent', auto=(10, label_sp)), 8)}

{ind(tv(f'up{i}_count', count, count_sp, 'widget_sub', 'm', width='match_parent', auto=(9, count_sp), extra={'layout_marginTop': '1dp'}), 8)}
    </LinearLayout>
</LinearLayout>"""


# Narrow and tall (owner, 2026-12-15: four of five columns squeezed the month
# beside the list): the month across the whole card, the next three under it.
w('widget_upcoming_stack.xml', root('"Coming up", narrow: this month across the card, your dates in their colours and today circled; the next three in a row under it.', 'widget_bg_default', f"""<LinearLayout
    android:layout_width="match_parent"
    android:layout_height="match_parent"
    android:orientation="vertical"
    android:paddingStart="16dp"
    android:paddingTop="16dp"
    android:paddingEnd="16dp"
    android:paddingBottom="16dp">

{ind(tv('month', 'DECEMBER', 14, 'widget_accent_text', 's', width='match_parent', caps=True, auto=(9, 14), extra={'layout_marginStart': '6dp', 'layout_marginBottom': '6dp'}), 4)}

    <LinearLayout
        android:layout_width="match_parent"
        android:layout_height="0dp"
        android:layout_weight="1"
        android:orientation="vertical">

{ind(grid(11, 15, None, '4dp', marks=True), 8)}
    </LinearLayout>

    <LinearLayout
        android:layout_width="match_parent"
        android:layout_height="wrap_content"
        android:layout_marginTop="10dp"
        android:baselineAligned="false"
        android:orientation="horizontal">

{ind((NL * 2).join(strip_item(k, 14, 12) for k in range(3)), 8)}
    </LinearLayout>
</LinearLayout>"""))


def fortnight(n=10, row='30dp', day_sp=13):
    # Only the one-row Coming up draws this: small weekday letters over the next days.
    heads = NL.join(ind(tv(f'sh{i}', 'SMTWTFS'[(i + 6) % 7], 9, 'widget_sub', 's', width='0dp', gravity='center', extra={'layout_weight': '1'}), 4) for i in range(n))
    days = NL.join(ind(marked(i, tv(f'sn{i}', str(12 + i if 12 + i <= 31 else i - 19), day_sp, 'widget_ink', 'm', width='match_parent', height='match_parent',
                          gravity='center', auto=(8, day_sp)), 'snm'), 4) for i in range(n))
    return f"""<LinearLayout
    android:layout_width="match_parent"
    android:layout_height="wrap_content"
    android:layout_marginTop="4dp"
    android:orientation="horizontal">
{heads}
</LinearLayout>

<LinearLayout
    android:layout_width="match_parent"
    android:layout_height="{row}"
    android:layout_marginTop="1dp"
    android:orientation="horizontal">
{days}
</LinearLayout>"""


w('widget_upcoming_strip.xml', root('"Coming up", short: the nearest date and how far on one line, then the next two weeks with your dates in their colours and today circled.', 'widget_bg_default', f"""<LinearLayout
    android:layout_width="match_parent"
    android:layout_height="match_parent"
    android:gravity="center_vertical"
    android:orientation="vertical"
    android:paddingStart="14dp"
    android:paddingTop="6dp"
    android:paddingEnd="14dp"
    android:paddingBottom="6dp">

    <LinearLayout
        android:layout_width="match_parent"
        android:layout_height="wrap_content"
        android:gravity="center_vertical"
        android:orientation="horizontal"
        android:paddingStart="4dp"
        android:paddingEnd="4dp">

{ind(tv('up0_label', 'Mom birthday', 14, 'widget_ink', 's', auto=(11, 14)), 8)}

        <ImageView
            android:id="@+id/up0_icon"
            android:layout_width="15dp"
            android:layout_height="15dp"
            android:layout_marginStart="6dp"
            android:importantForAccessibility="no"
            android:src="@drawable/wi_weekend"
            android:tint="#FFE5407F" />

        <FrameLayout
            android:layout_width="0dp"
            android:layout_height="1dp"
            android:layout_weight="1" />

{ind(tv('up0_count', 'Today', 12, 'widget_accent_text', 's', auto=(9, 12), extra={'layout_marginStart': '8dp'}), 8)}
    </LinearLayout>

{ind(fortnight(), 4)}
</LinearLayout>"""))


# A cell too narrow for the list (a launcher forcing one column, or 2 x 3): the
# nearest day alone, as the small date widgets read: what on top, the days to
# go as large as fits under it.
w('widget_upcoming_one.xml', root('"Coming up", narrow: the nearest date alone; what on top, the days to go as large as fits under it.', 'widget_bg_default', f"""<LinearLayout
    android:layout_width="match_parent"
    android:layout_height="match_parent"
    android:gravity="center_horizontal"
    android:orientation="vertical"
    android:paddingStart="8dp"
    android:paddingTop="10dp"
    android:paddingEnd="8dp"
    android:paddingBottom="8dp">

{ind(tv('up0_label', 'WEEKEND', 11, 'widget_accent_text', 's', width='match_parent', gravity='center_horizontal', caps=True, auto=(7, 11)), 4)}

{ind(tv('up0_count', '4 days', 52, 'widget_ink', 'b', width='match_parent', height='0dp', auto=(12, 52), gravity='center', extra={'layout_weight': '1'}), 4)}
</LinearLayout>"""))


# Three rows and more, four wide (a launcher's forced size): the nearest day
# large on top, the other three as cards side by side under it.
def mini(i):
    icon, colour, count, label = ITEMS[i]
    inner = f"""<LinearLayout
    android:layout_width="match_parent"
    android:layout_height="wrap_content"
    android:orientation="vertical">

{ind(tile(i, 26, icon, colour), 4)}

{ind(tv(f'up{i}_label', label, 13, 'widget_ink', 's', width='match_parent', auto=(9, 13), extra={'layout_marginTop': '8dp'}), 4)}

{ind(tv(f'up{i}_count', count, 12, 'widget_sub', 'm', width='match_parent', auto=(8, 12), extra={'layout_marginTop': '1dp'}), 4)}
</LinearLayout>"""
    extra = {'layout_weight': '1'}
    if i > 1:
        extra['layout_marginStart'] = '8dp'
    return card(f'card{i}', inner, width='0dp', extra=extra, pad='10dp', tint='widget_card')


w('widget_upcoming_big.xml', root('"Coming up", large (three rows and more): the nearest date large on top, the other three as cards side by side under it.', 'widget_bg_default', f"""<LinearLayout
    android:layout_width="match_parent"
    android:layout_height="match_parent"
    android:orientation="vertical"
    android:padding="16dp">

    <LinearLayout
        android:layout_width="match_parent"
        android:layout_height="wrap_content"
        android:gravity="center_vertical"
        android:orientation="horizontal">

        <FrameLayout
            android:id="@+id/header"
            android:layout_width="wrap_content"
            android:layout_height="wrap_content"
            android:layout_marginEnd="10dp">

{ind(tile(0, 30, *ITEMS[0][:2]), 12)}
        </FrameLayout>

{ind(tv('title', 'COMING UP', 12, 'widget_accent_text', 's', width='0dp', caps=True, auto=(9, 12), extra={'layout_weight': '1'}), 8)}
    </LinearLayout>

{ind(tv('up0_count', '4 days', 96, 'widget_ink', 'b', width='match_parent', height='0dp', auto=(24, 96), gravity='start|center_vertical', extra={'layout_weight': '1', 'layout_marginStart': '-3dp'}), 4)}

{ind(tv('up0_label', 'Weekend · Sat, 5 Dec', 14, 'widget_sub', 'm', width='match_parent', auto=(10, 14)), 4)}

    <LinearLayout
        android:layout_width="match_parent"
        android:layout_height="wrap_content"
        android:layout_marginTop="12dp"
        android:baselineAligned="false"
        android:orientation="horizontal">

{ind(NL.join(mini(i) for i in (1, 2, 3)), 8)}
    </LinearLayout>
</LinearLayout>"""))


# ---- Time ---------------------------------------------------------------------------
# A twin of Today, made to sit beside it: the same small caps line on top (the
# part of the day where Today has the weekday) and the same large line under it
# (the time where Today has the date), in the same sizes. The time alone, never
# the date. It is the system's TextClock, which keeps itself current: no alarm,
# no redraw each minute; the phone's 12/24-hour setting picks the format.
def clock(id, size, colour, f12='h:mm', f24='H:mm', weight='b', **kw):
    x = tv(id, '9:41', size, colour, weight, **kw)
    return x.replace('<TextView', '<TextClock', 1).replace(
        f'{NL}    android:text="9:41"',
        f'{NL}    android:format12Hour="{f12}"{NL}    android:format24Hour="{f24}"')


# One row: Today's row (widget_row.xml) line for line; "9:41 PM" where it has "1 December".
w('widget_time_row.xml', root('"Time", one row high: the Today row with the time; the part of the day in caps over the time, bold, with AM/PM small on its baseline; with the width, an inner card with how much of today is left.', 'sky_day_default', f'''<LinearLayout
    android:layout_width="match_parent"
    android:layout_height="match_parent"
    android:gravity="center_vertical"
    android:orientation="horizontal"
    android:paddingStart="20dp"
    android:paddingEnd="10dp"
    android:paddingTop="2dp">

    <LinearLayout
        android:layout_width="0dp"
        android:layout_height="wrap_content"
        android:layout_weight="1"
        android:orientation="vertical">

{ind(tv('weekday', 'EVENING', 11, 'widget_on', 's', width='match_parent', caps=True).replace('"0.06"', '"0.12"'), 8)}

        <!-- The time and the day's parts under it, the parts as wide as the time. -->
        <LinearLayout
            android:layout_width="wrap_content"
            android:layout_height="wrap_content"
            android:layout_marginTop="2dp"
            android:minWidth="64dp"
            android:orientation="vertical">

            <!-- The time and a smaller AM/PM on one baseline, as phone clocks set it. -->
            <LinearLayout
                android:layout_width="wrap_content"
                android:layout_height="wrap_content"
                android:baselineAligned="true"
                android:orientation="horizontal">

{ind(clock('time', 24, 'widget_on'), 16)}

{ind(clock('ampm', 14, 'widget_on', f12='a', f24='', weight='s', extra={'layout_marginStart': '4dp'}), 16)}
            </LinearLayout>

{ind(steps(4, 3), 12)}
        </LinearLayout>
    </LinearLayout>

    <!-- Wide: today, how much has gone and the hours left, in the card where Today's row has the year. -->
{ind(card('card0', progress('ring', 'week', '7:00 am', 'info', 'Alarm · Tomorrow', 14, gap=6), width='118dp', extra={'id': '@+id/side_box', 'layout_marginStart': '10dp'}, pad='10dp'), 4)}
</LinearLayout>''', edge=True))

# Square and up: Today's square (widget_today.xml) line for line; the time as
# large as the cell allows where it has the date, AM/PM where it has the month,
# and the next alarm in the card where it has the year (the same card, its bar
# kept invisible, so the two cards and the two numerals match in size).
w('widget_time.xml', root('"Time", square and up: the Today square with the time; the part of the day in caps, the time as large as the cell allows, AM/PM, and the next alarm in an inner card.', 'sky_day_default', f'''<LinearLayout
    android:layout_width="match_parent"
    android:layout_height="match_parent"
    android:orientation="vertical"
    android:padding="14dp">

{ind(tv('weekday', 'EVENING', 12, 'widget_on', 's', width='match_parent', caps=True, auto=(9, 12)), 4)}

{ind(clock('time', 120, 'widget_on', width='match_parent', height='0dp', auto=(26, 120), gravity='start|center_vertical', extra={'layout_weight': '1', 'layout_marginStart': '-2dp'}), 4)}

{ind(clock('ampm', 16, 'widget_on', f12='a', f24='a', width='match_parent', auto=(12, 16)).replace('sans-serif"', 'sans-serif-medium"').replace('android:textStyle="bold"', 'android:textStyle="normal"'), 4)}

{ind(progress_card(0, 'ring', 'ring_title', '7:00 AM', 'ring_sub', 'Alarm · Tomorrow', 14, extra={'layout_marginTop': '10dp'}, pad='10dp', gap=6), 4)}
</LinearLayout>'''))

w('widget_time_tiny.xml', root('"Time", one column (a size a launcher can force): the part of the day over the time, as large as fits.', 'sky_day_default', f'''<LinearLayout
    android:layout_width="match_parent"
    android:layout_height="match_parent"
    android:gravity="center_horizontal"
    android:orientation="vertical"
    android:paddingStart="6dp"
    android:paddingTop="10dp"
    android:paddingEnd="6dp"
    android:paddingBottom="8dp">

{ind(tv('weekday', 'EVE', 11, 'widget_on', 's', width='match_parent', gravity='center_horizontal', caps=True, auto=(7, 11)), 4)}

{ind(clock('time', 40, 'widget_on', width='match_parent', height='0dp', auto=(12, 40), gravity='center', extra={'layout_weight': '1'}), 4)}
</LinearLayout>'''))


# ---- large: three rows and more, four wide -------------------------------------------
# A launcher can stretch a widget past its two rows. Cards stretched that tall
# read as forced, so a large cell gets its own design, as iOS's large widgets:
# the date (or the time) large on top, the two cards side by side underneath.
def cards_row(left, right):
    return f"""<LinearLayout
    android:layout_width="match_parent"
    android:layout_height="wrap_content"
    android:layout_marginTop="12dp"
    android:baselineAligned="false"
    android:orientation="horizontal">

{ind(left, 4)}

{ind(right, 4)}
</LinearLayout>"""


w('widget_today_big.xml', root('"Today", large (three rows and more): the weekday, the date as large as fits and the month and year; underneath, the year and the month cards side by side.', 'sky_day_default', f'''<LinearLayout
    android:layout_width="match_parent"
    android:layout_height="match_parent"
    android:orientation="vertical"
    android:padding="16dp">

{ind(tv('weekday', 'TUESDAY', 13, 'widget_on', 's', width='match_parent', caps=True, auto=(10, 13)), 4)}

{ind(numeral('day', 40, 80, 'widget_on', 'start|center_vertical', extra={'layout_marginStart': '-4dp'}), 4)}

{ind(tv('month', 'December 2026', 18, 'widget_on', 's', width='match_parent', auto=(12, 18)), 4)}

{ind(cards_row(
    card('card0',progress('ring', 'ring_title', '2026', 'ring_sub', '30 days left', 15, gap=6), width='0dp', extra={'layout_weight': '1'}, pad='11dp'),
    card('card1', progress('ring2', 'ring2_title', 'December', 'ring2_sub', '30 days left', 15, gap=6), width='0dp', extra={'layout_weight': '1', 'layout_marginStart': '8dp'}, pad='11dp'),
), 4)}
</LinearLayout>''', art=True))

# ---- the widget list's previews ---------------------------------------------------
# None here: every launcher shows the still images (res/drawable[-night]-nodpi/
# widget_preview_*.png), drawn from the real widgets by WidgetPreviewImageTest.
# Hand-made sample layouts drifted from the widgets (a clock cut to "5:...", a
# month misnumbered, colours the widget never lands in).


# The pills (owner's call, 2026-12-15, after One UI's own pill): a circle at the
# start, two lines beside it. The card is the same card as every widget (its
# background, colour and corners from the settings); a pill kind only starts on
# Round corners, which a one-row card draws fully round. The circle is tinted
# in code (the style's track colour), its text sized to stay inside it.
def pill(comment, disc, top, bottom):
    return root(comment, 'sky_day_default', f'''<LinearLayout
    android:layout_width="match_parent"
    android:layout_height="match_parent"
    android:gravity="center_vertical"
    android:orientation="horizontal"
    android:paddingStart="7dp"
    android:paddingEnd="14dp">

{ind(disc, 4)}

    <LinearLayout
        android:layout_width="0dp"
        android:layout_height="wrap_content"
        android:layout_marginStart="6dp"
        android:layout_weight="1"
        android:orientation="vertical">

{ind(top, 8)}

{ind(bottom, 8)}
    </LinearLayout>
</LinearLayout>''')


DISC = {'background': '@drawable/pill_disc', 'gravity': 'center'}
w('widget_pill_date.xml', pill('"Date pill": today\'s day in a circle, the month and the weekday beside it.',
    tv('day', '15', 18, 'widget_on', 'm', width='48dp', height='48dp', auto=(10, 18), extra=DISC),
    tv('month', 'DEC', 16, 'widget_on', 'b'),
    tv('weekday', 'Tuesday', 11, 'widget_on', 's', extra={'layout_marginTop': '1dp'})))

w('widget_pill_time.xml', pill('"Time pill": the hours left today in a circle, the time with AM/PM and the part of the day beside it.',
    f'''<LinearLayout
    android:id="@+id/disc"
    android:layout_width="48dp"
    android:layout_height="48dp"
    android:background="@drawable/pill_disc"
    android:gravity="center"
    android:orientation="vertical">

{ind(tv('left_n', '4h', 16, 'widget_on', 'm', gravity='center'), 4)}

{ind(tv('left_label', 'left', 9, 'widget_on_sub', 'r', gravity='center', extra={'layout_marginTop': '1dp'}), 4)}
</LinearLayout>''',
    f'''<LinearLayout
    android:layout_width="wrap_content"
    android:layout_height="wrap_content"
    android:baselineAligned="true"
    android:orientation="horizontal">

{ind(clock('time', 17, 'widget_on', weight='b'), 4)}

{ind(clock('ampm', 11, 'widget_on', f12='a', f24='', weight='b', extra={'layout_marginStart': '3dp'}), 4)}
</LinearLayout>''',
    tv('weekday', 'Evening', 11, 'widget_on', 's', extra={'layout_marginTop': '1dp'})))


# ---- Text size: every layout again at each step of the slider -------------------------
# The widget's "Text size" slider, 90% to 130% in tens (100% is the layout as
# written). A fixed size and an autosize ceiling scale; an autosize floor stays,
# so a big numeral still shrinks to fit a small cell rather than clip. A
# launcher inflates a layout as written, so each step is its own layout, chosen
# in code (WidgetIds.TEXT).
import re as _re
# 70 and 80 are never on the slider: the code steps down to them only when
# a big phone font would otherwise cut a word (HomeWidgets.build, WidgetFit).
# 140 to 160 are never on the slider either: a cell with room to spare grows
# its text up to them (HomeWidgets.pick), so a tall cell is not left empty.
TEXT_STEPS = [70, 80, 90, 110, 120, 130, 140, 150, 160]
SCALES = {f't{p}': p / 100 for p in TEXT_STEPS}
for suffix, k in SCALES.items():
    for name in WIDGETS:
        with open(os.path.join(RES, 'layout', name + '.xml'), encoding='utf-8') as f:
            x = f.read()
        grow = lambda m: f'{m.group(1)}="{round(int(m.group(2)) * k)}sp"'
        x = _re.sub(r'(android:textSize|android:autoSizeMaxTextSize)="(\d+)sp"', grow, x)
        if k < 0.9:
            # The fit-only steps stand in for a big phone font, which grows the
            # floor too: there the floor shrinks with them, or a label at its
            # floor would still end in "...".
            shrink = lambda m: f'android:autoSizeMinTextSize="{max(6, round(int(m.group(1)) * k / 0.9))}sp"'
            x = _re.sub(r'android:autoSizeMinTextSize="(\d+)sp"', shrink, x)
        # A scaled-down largest size must stay above the smallest: Android
        # refuses max <= min and the whole widget fails to load.
        def keep_order(m):
            hi, lo = int(m.group(1)), int(m.group(3))
            return m.group(0) if hi > lo else f'android:autoSizeMaxTextSize="{hi}sp"{m.group(2)}android:autoSizeMinTextSize="{hi - 1}sp"'
        x = _re.sub(r'android:autoSizeMaxTextSize="(\d+)sp"(\s+)android:autoSizeMinTextSize="(\d+)sp"', keep_order, x)
        x = x.replace('<!-- ', f'<!-- Text size {round(k * 100)}% (generated from {name}.xml). ', 1)
        with open(os.path.join(RES, 'layout', f'{name}_{suffix}.xml'), 'w', encoding='utf-8', newline='\n') as f:
            f.write(x)

# The grid's ids, for the code.
cells = ', '.join(f'R.id.c{i}' for i in range(42))
marks = ', '.join(f'R.id.cm{i}' for i in range(42))
wmarks = ', '.join(f'R.id.wm{i}' for i in range(7))
smarks = ', '.join(f'R.id.snm{i}' for i in range(10))
heads = ', '.join(f'R.id.h{i}' for i in range(7))
rows = ', '.join(f'R.id.row{i}' for i in range(6))
wheads = ', '.join(f'R.id.wh{i}' for i in range(7))
wdays = ', '.join(f'R.id.wd{i}' for i in range(7))
sheads = ', '.join(f'R.id.sh{i}' for i in range(10))
sdays = ', '.join(f'R.id.sn{i}' for i in range(10))
with open(KT, 'w', encoding='utf-8', newline='\n') as f:
    f.write(f'''package com.blessing.dates

// Generated with the widget layouts: the month grid's and the week strip's view ids, in order.
internal object WidgetIds {{
    val CELLS = intArrayOf({cells})
    /** The image in front of each number: today's circle, a date's dot. */
    val MARKS = intArrayOf({marks})
    val WEEK_MARKS = intArrayOf({wmarks})
    val STRIP_MARKS = intArrayOf({smarks})
    val HEADS = intArrayOf({heads})
    val ROWS = intArrayOf({rows})
    val WEEK_HEADS = intArrayOf({wheads})
    val WEEK_DAYS = intArrayOf({wdays})
    val STRIP_HEADS = intArrayOf({sheads})
    val STRIP_DAYS = intArrayOf({sdays})

    /** Each widget layout at the text size slider's other steps (percent to layout to layout). */
    val TEXT: Map<Int, Map<Int, Int>> = mapOf(
{(','+NL).join(f"        {p} to mapOf({', '.join(f'R.layout.{n} to R.layout.{n}_t{p}' for n in WIDGETS)})" for p in TEXT_STEPS)},
    )
}}
''')
print('ok')
