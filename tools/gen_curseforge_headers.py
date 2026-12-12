#!/usr/bin/env python3
"""The pictures of the CurseForge description (the 2026-12 overview) and DESCRIPTION_WITH_IMAGES.md.

  python3 tools/gen_curseforge_headers.py          # pages, captures and the description with images
  python3 tools/gen_curseforge_headers.py html     # pages only (tools/preview/cf_headers/)
  python3 tools/gen_curseforge_headers.py only totem herald   # recapture some

docs/curseforge/DESCRIPTION.md carries two markers:
- <!-- header: slug -->  a poster banner, 800 x 300 (the owner's pick B, 2026-12-12): the section's picture filling it, the
  left side darkened under the title and one line, a teal-edged shelf of the section's inventory icons along the foot.
- <!-- extra: slug -->   a small picture, 600 x 384, inside a teal border with a caption bar.
Each becomes docs/curseforge/images/header_<slug>.jpg or extra_<slug>.jpg, captured headless (no WebGL is needed: every page
is HTML and CSS over existing renders, screens and icons). The markers then become raw.githubusercontent links in
DESCRIPTION_WITH_IMAGES.md, which only show once the pictures are pushed.

Sources are looked up in docs/curseforge/sources (inputs made for these pictures), docs/wiki/images (the pictures the
website's wiki syncs) and docs/curseforge/archive/2026-12/images (the old description's set). Screen pictures named
feature_*.jpg are finished plates: their title band and caption are cropped away here.

The old description's tools (gen_curseforge_sheet.py, the numbered plates) belong to the archived set.
"""
import html
import os
import re
import sys
import tempfile
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
CF = ROOT / "docs/curseforge"
OUT = ROOT / "tools/preview/cf_headers"
IMAGES = CF / "images"
ICONS = CF / "icons"
SOURCES = [CF / "sources", ROOT / "docs/wiki/images", CF / "archive/2026-12/images", ROOT / "tools/preview/hat_images"]
RAW = "https://raw.githubusercontent.com/Mrgregles/BSP-Core/main/docs/curseforge/images/"

# slug: (title, line, [(picture, object-position)], [icon ids] or [chip words])
HEADERS = {
    "totem": ("The Shatter Totem", "One totem each. Carry it, place it, upgrade it, and keep it out of everyone else's hands.",
              [("render_totem_states.jpg", "60% 55%")], ["shatter_totem", "totem_compass", "decoy_totem", "totem_core", "mould_shell"]),
    "metals": ("Metals and Machines", "Three metals, a machine for every step, and a block for every metal.",
               [("render_tetrium_crucible.jpg", "50% 50%"), ("render_illyrium_crucible.jpg", "50% 50%"), ("render_magnetic_centrifuge.jpg", "50% 50%")],
               ["tetrium_ingot", "illyrium_ingot", "magnatite_ingot", "tetrium_block", "illyrium_block", "magnatite_block"]),
    "coins": ("Shatter Coins", "Pressed in real hours, kept in a vault, spent on your totem.",
              [("render_coin_factory.jpg", "55% 50%")],
              ["copper_shatter_coin", "gold_shatter_coin", "diamond_shatter_coin", "netherite_shatter_coin", "illyrium_shatter_coin", "coin_vault"]),
    "economy": ("Money and Trading", "Pieces in the bank, shops at spawn, one market for the whole network.",
                [("feature_trade_post_market.jpg", "50% 50%")], ["bank_atm", "portable_banker", "trade_post", "store_credit", "bounty_board", "land_office"]),
    "plasma": ("Wave Plasma", "Your totem's powers in liquid form: piped, stored, and sent to other worlds.",
               [("render_plasma_network.jpg", "60% 50%")], ["plasma_extractor", "tetrium_core_cable", "plasma_injector", "plasma_battery_1", "tank_casing", "wave_emitter"]),
    "raiding": ("Raiding", "Find their totem, fool their compass, and gear up for the arenas.",
                [("render_decoy_owner_view.jpg", "55% 50%")], ["totem_compass", "compass_tuner", "decoy_totem", "raid_kit_shop", "totem_radiation_coating"]),
    "teams": ("Teams, Alliances and Kits", "Share your totems with your team, pick your allies, take your kits.",
              [("feature_teams_screen.jpg", "50% 50%"), ("feature_ally_allies.jpg", "50% 50%"), ("feature_kits_browser.jpg", "50% 50%")], ["TEAMS", "ALLIANCES", "KITS"]),
    "tracking": ("Machine Tracking", "Tag your machines, watch them live, and work them from anywhere.",
                 [("feature_tracking_popout.jpg", "50% 50%")], ["machine_tagger", "remote_transmitter", "range_card"]),
    "scores": ("Scores and Seasons", "Your totems' tiers make your score. The top three take the season.",
               [("feature_score_boards.jpg", "50% 50%"), ("feature_market_board.jpg", "50% 50%")], ["score_screen", "shatter_totem"]),
    "owners": ("For Server Owners", "Your server, your economy, your rules, across one server or a whole network.",
               [("feature_kits_admin.jpg", "50% 50%"), ("render_anti_totem_block.jpg", "50% 50%")],
               ["admin_rack", "vendor_post", "market_stall", "land_office", "raid_kit_shop", "anti_totem"]),
}

# slug: (caption html, body html with {p:name} picture placeholders)
EXTRAS = {
    "holo_popout": ("<b>The Holo Grid pops out.</b> POPOUT puts the whole grid in its own window for a second monitor; PIN keeps one box on your game screen.",
                    '<div class="desk"><div class="mon"><div class="scr">{p:feature_tracking_pinned.jpg}</div><i></i><span>Your game, with a pinned box</span></div>'
                    '<div class="mon"><div class="scr">{p:feature_tracking_popout.jpg}</div><i></i><span>The popout window</span></div></div>'),
    "holo_inventory": ("<b>Your inventory in the grid.</b> Pick up a stack and drop it on a machine's box to put it straight in. Curios get a box too.",
                       '{p:feature_holo_inventory.jpg}'),
    "totem_looks": ("<b>Dress your totem.</b> One colour, a gradient, a painting or your own head, and a hat on top.",
                    '<div class="pad">{p:hats_sheet.png}</div>'),
    "herald": ("<b>Your totem calls you on Discord.</b> Herald messages you the moment a steal starts, and again when it is over.",
               '{p:feature_herald_discord.jpg}'),
    "tripwire": ("<b>Your totem runs your redstone.</b> A full signal while an outsider is in range; the lamp studs glow while it is on.",
                 '{p:feature_tripwire_studs.jpg}'),
    "accelerator": ("<b>Plasma across worlds.</b> The Plasma Accelerator sends your totem's plasma to another world through a Link Card.",
                    '{p:render_plasma_accelerator.jpg}'),
    "storage_blocks": ("<b>A block for every metal.</b> Nine make a block; the Block of Magnatite pulls dropped items like a weak magnet.",
                       '<div class="shelf9">' + "".join(f'<figure>{{i:{b}}}<figcaption>{n}</figcaption></figure>' for b, n in [
                           ("tetrium_block", "Tetrium"), ("illyrium_block", "Illyrium"), ("magnatite_block", "Magnatite"),
                           ("raw_tetrium_block", "Raw Tetrium"), ("raw_illyrium_block", "Raw Illyrium"), ("raw_magnatite_block", "Raw Magnatite"),
                           ("dirty_illyrium_block", "Dirty Illyrium"), ("tetrium_slag_block", "Tetrium Slag"), ("carbon_block", "Carbon")]) + '</div>'),
}

FONTS = '<link rel="stylesheet" href="https://fonts.googleapis.com/css2?family=IBM+Plex+Sans:wght@400;600&family=Oswald:wght@600;700&display=swap">'
CSS = """
*{box-sizing:border-box;margin:0}
html,body{background:#0f1218;color:#e8eaf0;font-family:"IBM Plex Sans",system-ui,sans-serif;overflow:hidden}
img{display:block}
.crop{object-view-box:inset(46px 0 76px 0)}
.ic{image-rendering:pixelated}
.banner{position:relative;width:800px;height:300px;overflow:hidden;background:#0f1218}
.bg{position:absolute;inset:0;display:flex;gap:4px;background:#0f1218}
.bg img{flex:1;min-width:0;height:100%;object-fit:cover}
.shade{position:absolute;inset:0;background:linear-gradient(90deg,#0f1218 0%,rgba(15,18,24,.93) 36%,rgba(15,18,24,.35) 68%,rgba(15,18,24,.08))}
.txt{position:absolute;left:30px;top:30px;width:360px}
.txt h1{font:700 44px/1.02 Oswald,sans-serif;color:#fff;margin-bottom:10px}
.txt p{font-size:16px;line-height:1.4;color:#dde2eb}
.foot{position:absolute;left:0;right:0;bottom:0;height:64px;background:rgba(10,12,16,.9);border-top:2px solid #19d3b0;display:flex;align-items:center;gap:16px;padding:0 30px}
.foot .ic{width:44px;height:44px}
.chip{font:600 13px Oswald,sans-serif;letter-spacing:.08em;color:#e8eaf0;border:1px solid #2c3442;border-radius:3px;padding:6px 10px;background:#171c25}
.wiki{margin-left:auto;font:600 12px "IBM Plex Sans",sans-serif;letter-spacing:.05em;color:#19d3b0}
.extra{width:600px;height:384px;border:2px solid #19d3b0;display:flex;flex-direction:column;overflow:hidden}
.pic{flex:1;min-height:0;position:relative;background:#0f1218}
.pic>img{width:100%;height:100%;object-fit:cover}
.cap{height:46px;padding:0 14px;display:flex;align-items:center;font-size:13.5px;line-height:1.3;color:#cfd5e0;background:#151a22;border-top:1px solid #232a36}
.cap b{color:#fff;margin-right:4px}
.desk{height:100%;display:flex;gap:18px;align-items:center;justify-content:center;padding:14px 18px;background:radial-gradient(ellipse at 50% 90%,#232a36,#0f1218 70%)}
.mon{flex:1;display:flex;flex-direction:column;align-items:center}
.mon .scr{width:100%;aspect-ratio:16/10;border:6px solid #2a2f38;border-radius:5px;overflow:hidden;background:#000}
.mon .scr img{width:100%;height:100%;object-fit:cover}
.mon i{width:34px;height:20px;background:linear-gradient(#2a2f38,#1b1f26)}
.mon span{font-size:11.5px;color:#9aa3b5;margin-top:6px}
.two{height:100%;display:flex;gap:6px;padding:6px;background:#0f1218}
.two>div{flex:1;min-width:0;overflow:hidden}
.two img{width:100%;height:100%;object-fit:cover}
.pad{height:100%;display:flex;align-items:center;justify-content:center;background:#141821}
.pad img{max-width:100%;max-height:100%;object-view-box:inset(54px 0 0 0)}
.shelf9{height:100%;display:grid;grid-template-columns:repeat(5,1fr);align-content:center;gap:14px 6px;padding:16px 20px;background:radial-gradient(ellipse at 50% 60%,#232a36,#0f1218 75%)}
.shelf9 figure{display:flex;flex-direction:column;align-items:center;gap:4px}
.shelf9 img{width:72px;height:72px;image-rendering:pixelated}
.shelf9 figcaption{font-size:11.5px;color:#cfd5e0}
"""


def find(name):
    for d in SOURCES:
        if (d / name).exists():
            return d / name
    raise SystemExit(f"no source picture {name}")


def img(name, pos="50% 50%"):
    p = find(name)
    crop = ' class="crop"' if name.startswith("feature_") else ""
    return f'<img{crop} src="{os.path.relpath(p, OUT)}" style="object-position:{pos}" alt="">'


def icon(i):
    p = ICONS / f"{i}.png"
    if not p.exists():
        raise SystemExit(f"no icon {i}")
    return f'<img class="ic" src="{os.path.relpath(p, OUT)}" alt="">'


def page(name, body, w, h):
    OUT.mkdir(parents=True, exist_ok=True)
    out = OUT / f"{name}.html"
    out.write_text(f'<!DOCTYPE html><html><head><meta charset="utf-8"><title>{name}</title>{FONTS}<style>{CSS}</style></head>'
                   f'<body style="width:{w}px;height:{h}px">{body}</body></html>')
    return out


def header_page(slug):
    title, line, bgs, shelf = HEADERS[slug]
    bg = "".join(img(n, pos) for n, pos in bgs)
    items = "".join(icon(i) if (ICONS / f"{i}.png").exists() else f'<span class="chip">{html.escape(i)}</span>' for i in shelf)
    body = (f'<div class="banner"><div class="bg">{bg}</div><div class="shade"></div>'
            f'<div class="txt"><h1>{html.escape(title)}</h1><p>{html.escape(line)}</p></div>'
            f'<div class="foot">{items}<span class="wiki">MORE ON THE BSP WIKI →</span></div></div>')
    return page(f"header_{slug}", body, 800, 300)


def extra_page(slug):
    cap, body = EXTRAS[slug]
    body = re.sub(r"\{p:([^}]+)\}", lambda m: img(m.group(1)), body)
    body = re.sub(r"\{i:([^}]+)\}", lambda m: icon(m.group(1)), body)
    return page(f"extra_{slug}", f'<div class="extra"><div class="pic">{body}</div><div class="cap"><span>{cap}</span></div></div>', 600, 384)


def describe():
    """DESCRIPTION.md with each marker turned into its picture's link."""
    text = (CF / "DESCRIPTION.md").read_text()

    def link(m):
        kind, slug = m.group(1), m.group(2)
        f = IMAGES / f"{kind}_{slug}.jpg"
        assert f.exists(), f"{m.group(0)}: no {f.name}"
        alt = HEADERS[slug][0] if kind == "header" else re.sub("<[^>]+>", "", EXTRAS[slug][0]).split(".")[0]
        return f"![{alt}]({RAW}{f.name})"
    out = re.sub(r"<!-- (header|extra): ([a-z_]+) -->", link, text)
    (CF / "DESCRIPTION_WITH_IMAGES.md").write_text(out)
    used = set(re.findall(r"<!-- (?:header|extra): ([a-z_]+) -->", text))
    unused = (set(HEADERS) | set(EXTRAS)) - used
    assert not unused, f"pictures no marker uses: {unused}"


def main():
    pages = [(f"header_{s}", header_page(s), 800, 300) for s in HEADERS] + [(f"extra_{s}", extra_page(s), 600, 384) for s in EXTRAS]
    print("pages:", len(pages), "->", OUT)
    if len(sys.argv) > 1 and sys.argv[1] == "html":
        return
    only = set(sys.argv[2:]) if len(sys.argv) > 1 and sys.argv[1] == "only" else None
    sys.path.insert(0, str(Path(__file__).parent))
    from capture_images import jpeg, shot
    IMAGES.mkdir(parents=True, exist_ok=True)
    for name, p, w, h in pages:
        if only is not None and name.split("_", 1)[1] not in only:
            continue
        tmp = Path(tempfile.gettempdir()) / f"bsp_cf_{name}.png"
        shot(f"file://{p}", w, h, tmp, budget=6000)
        jpeg(tmp, IMAGES / f"{name}.jpg")
        print("captured", name)
    describe()
    print("written DESCRIPTION_WITH_IMAGES.md")


if __name__ == "__main__":
    main()
