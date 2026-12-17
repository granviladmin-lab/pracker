#!/usr/bin/env python3
"""Generate Pracker logo lockups (techie / terminal style).

Text is converted to outlines from JetBrains Mono so the SVGs don't need the
font installed. Needs fontTools (pip install fonttools).

Outputs (next to this script):
  pracker-logo-dark.svg   horizontal lockup on dark
  pracker-logo-light.svg  horizontal lockup on light
  pracker-wordmark.svg    wordmark only, transparent
  pracker-icon-rounded.svg  solo icon, rounded tile on transparent
"""
import os
from fontTools.ttLib import TTFont
from fontTools.pens.svgPathPen import SVGPathPen
from fontTools.pens.transformPen import TransformPen

HERE = os.path.dirname(os.path.abspath(__file__))
BOLD = "/usr/share/fonts/TTF/JetBrainsMonoNerdFont-Bold.ttf"
REG = "/usr/share/fonts/TTF/JetBrainsMonoNerdFont-Regular.ttf"
GREEN = "#2FD67B"


def text_path(font_file, text, x, y, size):
    """Return (svg path d, advance width) for text with baseline at y."""
    f = TTFont(font_file)
    gs, cmap = f.getGlyphSet(), f.getBestCmap()
    scale = size / f["head"].unitsPerEm
    out, cx = [], x
    for ch in text:
        g = cmap[ord(ch)]
        pen = SVGPathPen(gs)
        gs[g].draw(TransformPen(pen, (scale, 0, 0, -scale, cx, y)))
        out.append(pen.getCommands())
        cx += gs[g].width * scale
    return " ".join(out), cx - x


def mark(tx, ty, s, tile_fill, trace_op):
    """The existing circuit-P icon (108 unit box) placed at tx,ty scaled by s."""
    return f'''<g transform="translate({tx},{ty}) scale({s})">
  <rect width="108" height="108" rx="24" fill="{tile_fill}"/>
  <rect width="108" height="108" rx="24" fill="url(#grid)" stroke="{GREEN}" stroke-opacity="0.3" stroke-width="0.8"/>
  <g fill="none" stroke-linecap="round" stroke-linejoin="round">
    <path d="M40,78 V32 H57 A13,13 0 0 1 57,58 H40" stroke="{GREEN}" stroke-opacity="{trace_op}" stroke-width="12"/>
    <g stroke="{GREEN}" stroke-width="2.4">
      <path d="M40,44 H32"/><path d="M40,68 H48 L54,74 H65"/><path d="M70,45 H77"/>
    </g>
    <path d="M40,78 V32 H57 A13,13 0 0 1 57,58 H40" stroke="{GREEN}" stroke-width="6"/>
    <path d="M49.5,45 L54.5,50 L63,39.5" stroke="#FFFFFF" stroke-width="4"/>
  </g>
  <g fill="{GREEN}"><circle cx="40" cy="79" r="5"/><circle cx="30" cy="44" r="3.2"/><circle cx="68" cy="74" r="3.2"/><circle cx="79.5" cy="45" r="3.2"/></g>
  <g fill="#050B08"><circle cx="40" cy="79" r="2"/><circle cx="30" cy="44" r="1.3"/><circle cx="68" cy="74" r="1.3"/><circle cx="79.5" cy="45" r="1.3"/></g>
</g>'''


def lockup(theme, transparent=False):
    dark = theme == "dark"
    W, H = 1280, 400
    bg = "#07110C" if dark else "#F3F7F4"
    word = "#E9FFF2" if dark else "#0B1F14"
    dim = "#5E8A72" if dark else "#5B7465"
    grid_op = 0.16 if dark else 0.10
    tile = "url(#tile)"
    accent = GREEN if dark else "#12945A"   # darker green keeps contrast on light

    # Wordmark: "pracker" + block cursor
    wx, base, size = 404, 228, 150
    d_word, adv = text_path(BOLD, "pracker", wx, base, size)
    cur_x = wx + adv + 14
    # Prompt line above and status LEDs below
    d_prompt, padv = text_path(REG, "~/projects $ ", wx + 6, 108, 30)
    d_cmd, cadv = text_path(REG, "track --live", wx + 6 + padv, 108, 30)
    leds = [("start", "#F5B83D"), ("doing", "#3DB8F5"), ("done", GREEN)]
    led_svg, lx = [], wx + 10
    for name, col in leds:
        d, a = text_path(REG, name, lx + 26, 340, 28)
        led_svg.append(
            f'<circle cx="{lx + 9}" cy="330" r="13" fill="{col}" fill-opacity="0.22"/>'
            f'<circle cx="{lx + 9}" cy="330" r="7" fill="{col}"/>'
            f'<path d="{d}" fill="{dim}"/>')
        lx += 26 + a + 46
    # Circuit trace from the icon under the wordmark to a pad
    trace_end = cur_x + 40
    return f'''<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 {W} {H}" width="{W}" height="{H}">
  <title>Pracker</title>
  <defs>
    <linearGradient id="tile" x1="0" y1="0" x2="1" y2="1">
      <stop offset="0" stop-color="#0F2A1C"/><stop offset="1" stop-color="#050B08"/>
    </linearGradient>
    <pattern id="grid" width="6" height="6" patternUnits="userSpaceOnUse">
      <circle cx="3" cy="3" r="0.55" fill="{GREEN}" fill-opacity="0.16"/>
    </pattern>
    <pattern id="bgrid" width="16" height="16" patternUnits="userSpaceOnUse">
      <circle cx="8" cy="8" r="1.1" fill="{GREEN}" fill-opacity="{grid_op}"/>
    </pattern>
  </defs>
  {"" if transparent else f'<rect width="{W}" height="{H}" rx="28" fill="{bg}"/><rect width="{W}" height="{H}" rx="28" fill="url(#bgrid)"/>'}
  <g fill="none" stroke="{GREEN}" stroke-width="3" stroke-linecap="round" stroke-linejoin="round">
    <path d="M298,292 H344 L370,266 H{trace_end - 30} L{trace_end - 10},286 H{trace_end}" stroke="{accent}" stroke-opacity="0.6"/>
    {"" if transparent else f'<path d="M0,60 H40 L60,80 V120" stroke-opacity="0.18"/><path d="M{W},340 H{W - 50} L{W - 70},320 V290" stroke-opacity="0.18"/>'}
  </g>
  <circle cx="{trace_end + 6}" cy="286" r="5.6" fill="none" stroke="{accent}" stroke-width="4.8"/>
  {mark(60, 80, 2.2, tile, 0.22)}
  <path d="{d_prompt}" fill="{dim}"/>
  <path d="{d_cmd}" fill="{accent}"/>
  <path d="{d_word}" fill="{word}"/>
  <rect x="{cur_x:.1f}" y="{base - 108}" width="44" height="122" rx="4" fill="{accent}"/>
  {"".join(led_svg)}
</svg>
'''


def wordmark(word=GREEN, cursor=GREEN, cursor_op=0.85):
    size, base = 150, 150
    d, adv = text_path(BOLD, "pracker", 10, base, size)
    W = int(adv + 10 + 14 + 44 + 14)
    return f'''<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 {W} 190" width="{W}" height="190">
  <title>Pracker</title>
  <path d="{d}" fill="{word}"/>
  <rect x="{10 + adv + 14:.1f}" y="{base - 108}" width="44" height="122" rx="4" fill="{cursor}" fill-opacity="{cursor_op}"/>
</svg>
'''


def solo_icon():
    """Rounded-tile app icon on a transparent background (108 unit box, 4 px margin)."""
    return f'''<svg xmlns="http://www.w3.org/2000/svg" viewBox="-4 -4 116 116" width="1024" height="1024">
  <title>Pracker</title>
  <defs>
    <linearGradient id="tile" x1="0" y1="0" x2="1" y2="1">
      <stop offset="0" stop-color="#0F2A1C"/><stop offset="1" stop-color="#050B08"/>
    </linearGradient>
    <pattern id="grid" width="6" height="6" patternUnits="userSpaceOnUse">
      <circle cx="3" cy="3" r="0.55" fill="{GREEN}" fill-opacity="0.16"/>
    </pattern>
  </defs>
  {mark(0, 0, 1, "url(#tile)", 0.22)}
  <g fill="none" stroke="{GREEN}" stroke-opacity="0.14" stroke-width="1.6" stroke-linecap="round" stroke-linejoin="round">
    <path d="M4,22 H18 L26,30 V38 M104,86 H90 L82,78 V70 M104,16 H94 L88,22"/>
  </g>
</svg>
'''


def bare_mark(main=GREEN, check="#FFFFFF", glow=0.22):
    """The circuit P alone on transparent: no tile, solder pads drawn as rings."""
    return f'''<svg xmlns="http://www.w3.org/2000/svg" viewBox="22 22 64 66" width="1024" height="1056">
  <title>Pracker</title>
  <g fill="none" stroke-linecap="round" stroke-linejoin="round">
    {f'<path d="M40,78 V32 H57 A13,13 0 0 1 57,58 H40" stroke="{main}" stroke-opacity="{glow}" stroke-width="12"/>' if glow else ""}
    <g stroke="{main}" stroke-width="2.4">
      <path d="M40,44 H32.6"/><path d="M40,68 H48 L54,74 H65.4"/><path d="M70.4,45 H76.9"/>
    </g>
    <path d="M40,74 V32 H57 A13,13 0 0 1 57,58 H40" stroke="{main}" stroke-width="6"/>
    <path d="M49.5,45 L54.5,50 L63,39.5" stroke="{check}" stroke-width="4"/>
    <g stroke="{main}">
      <circle cx="40" cy="79" r="3.5" stroke-width="3"/>
      <circle cx="30" cy="44" r="2.25" stroke-width="1.9"/>
      <circle cx="68" cy="74" r="2.25" stroke-width="1.9"/>
      <circle cx="79.5" cy="45" r="2.25" stroke-width="1.9"/>
    </g>
  </g>
</svg>
'''


TRANSPARENT = {
    # lockups without the background panel (the icon tile stays)
    "pracker-logo-transparent-on-dark.svg": lambda: lockup("dark", transparent=True),
    "pracker-logo-transparent-on-light.svg": lambda: lockup("light", transparent=True),
    # wordmarks
    "pracker-wordmark-white.svg": lambda: wordmark("#FFFFFF", GREEN, 1),
    "pracker-wordmark-dark.svg": lambda: wordmark("#0B1F14", "#12945A", 1),
    "pracker-wordmark-black.svg": lambda: wordmark("#000000", "#000000", 1),
    # icon mark with no tile
    "pracker-mark.svg": lambda: bare_mark(),                       # for dark backgrounds
    "pracker-mark-on-light.svg": lambda: bare_mark("#12945A", "#0B1F14"),
    "pracker-mark-white.svg": lambda: bare_mark("#FFFFFF", "#FFFFFF", 0),
    "pracker-mark-black.svg": lambda: bare_mark("#000000", "#000000", 0),
}


if __name__ == "__main__":
    for name, fn in TRANSPARENT.items():
        with open(os.path.join(HERE, name), "w") as fh:
            fh.write(fn())
    with open(os.path.join(HERE, "pracker-icon-rounded.svg"), "w") as fh:
        fh.write(solo_icon())
    for theme in ("dark", "light"):
        with open(os.path.join(HERE, f"pracker-logo-{theme}.svg"), "w") as fh:
            fh.write(lockup(theme))
    with open(os.path.join(HERE, "pracker-wordmark.svg"), "w") as fh:
        fh.write(wordmark())
    print("wrote logos to", HERE)
