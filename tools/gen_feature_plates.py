#!/usr/bin/env python3
"""Feature plates for the CurseForge description: one screen of a mock-up page, isolated on an 800 x 600 plate with a title
band and a caption, captured headlessly like the other pictures.

  python3 tools/gen_feature_plates.py          -> tools/preview/feature_plates/<slug>.html and docs/wiki/images/feature_<slug>.jpg
  python3 tools/gen_feature_plates.py html     -> the pages only (open one with file:// to check it)
  python3 tools/gen_feature_plates.py only a b -> every page, but captures only the plates named

Each plate copies its source page whole (so the page's own styles and scripts run), hides everything, then shows the one
element the JS picks, fixed in the middle of the plate. Add a plate to PLATES: slug, source page, a JS expression giving the
element, the band title, the caption, an optional CSS width for elements whose width comes from their parent, and optionally
a script to run before the page's own (to stop an animation on one frame, say).
"""
import sys
import tempfile
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
sys.path.insert(0, str(ROOT / "tools"))
PREVIEW = ROOT / "tools/preview"
OUT = PREVIEW / "feature_plates"
IMAGES = ROOT / "docs/wiki/images"  # screen plates are wiki pictures; moved 2026-12-12 from docs/curseforge/images

PLATES = [
    ("bank_atm", "bank_ui_concepts.html", "document.querySelector('.screen')", "The Shatter Bank",
     "Your account on the ATM: pieces, the coins you keep by tier, and the keys for paying, the log, deposits and withdrawals.", None),
    ("shop_screen", "shop_market_plate.html", "document.getElementById('plate')", "A shop",
     "What is left of a limit in each card's corner (green to buy, amber to sell, OUT or FULL at zero), cards that need a rank or hours of play, a note at the foot of the tooltip, and a search box for every section.", 760),
    ("challenge_chat", "rotation_concepts.html", "document.getElementById('ca')", "The Challenge changes",
     "A rotating shop can change at a fixed time, every card having its turn before any repeats, and every player hears it. Hover a name to see the item.", 780),
    ("land_office", "land_office_concepts.html", "document.querySelectorAll('.scr')[1]", "The Land Office",
     "The land around you drawn from the terrain: plots for sale in amber, your claims in green, your outline in white.", None),
    ("teams_screen", "team_popup_concepts.html", "document.querySelectorAll('.screen')[0]", "The Team screen",
     "Members with where they are and what they hold; INVITE, MESSAGES, TEAM CHAT and the leader's SETTINGS along the bottom.", 500),
    ("teams_messages", "team_popup_concepts.html", "document.querySelectorAll('.screen')[1]", "The team's board",
     "The leader's pinned note on top, the last fifty lines with a mark on the ones new to you, and a line to type.", 500),
    ("teams_invite", "team_popup_concepts.html", "[...document.querySelectorAll('h3')].find(h => h.textContent.startsWith('P3')).parentElement.querySelector('.game')",
     "An invite arrives", "A card at the top right with the inviter, the team, two keys and the seconds left, plus a clickable chat line.", None),
    ("ally_allies", "alliance_plate.html", "document.getElementById('a1')", "Alliances",
     "The ALLIANCE tab: every player of your allied teams, the server and dimension they are in, their block when their team shares it, and TELEPORT with BSP-Teleport.", 600),
    ("ally_perks", "alliance_plate.html", "document.getElementById('a2')", "What you give your allies",
     "Each team picks what its allies get on its totems: see through its cloaks, pass its Ward, keep its Alarm quiet, use its machines. Upgrades never.", 600),
    ("ally_break", "alliance_plate.html", "document.getElementById('a3')", "Betrayal",
     "An ally who starts a steal on an ally's totem breaks the alliance: the steal takes half as long again, and everyone in it hears at once.", 720),
    ("tripwire_tree", "tripwire_plate.html", "document.getElementById('t-a')", "Tripwire",
     "A Walls power after Alarm. Your placed totem gives a redstone signal while an outsider is near: 16 blocks at Tier II, up to 128 at Tier V.", 760),
    ("tripwire_card", "tripwire_plate.html", "document.getElementById('k-a')", "Picking the range",
     "NEXT steps through the ranges you have bought, then off. Only you, your team and friends with Upgrades see it.", 372),
    ("tripwire_studs", "tripwire_plate.html", "document.getElementById('s-img')", "The lamp studs",
     "Every totem has eight lamp studs round its base. They glow red while Tripwire's signal is on, and the dust beside it lights the lamp.", 640),
    ("score_boards", "score_board_concepts.html", "document.querySelectorAll('.scr')[0]", "Boards on a Score Screen",
     "A screen can show another mod's board, here the home servers, and turn through the scoreboard, the rules, the prizes and every board.", None),
    ("kits_browser", "kit_refined.html", "document.querySelectorAll('.scr.q')[0]", "The kit browser",
     "Every kit is a card: REDEEM when ready, greyed with the time left after a redeem, the rank, server, price or slots that lock it, violet when one waits for you.", None),
    ("kits_card", "kit_refined.html", "document.querySelectorAll('.scr.q')[1]", "Inside a kit",
     "Click a card's picture: the items with their counts, the rule, and every condition ticked or crossed.", None),
    ("kits_admin", "kit_refined.html", "document.querySelectorAll('.scr.v')[0]", "The KITS tab",
     "Admins make kits in the admin panel: the list, the chosen kit's summary, NEW KIT, EDIT, GIVE TO and DELETE.", None),
    ("kits_editor", "kit_refined.html", "document.querySelectorAll('.scr.v')[1]", "The kit editor",
     "The kit's slots, FROM HAND and FROM INVENTORY, an item browser with search and mod chips, and every rule as a row of chips.", None),
    ("herald_discord", "discord_herald_concepts.html", "document.querySelectorAll('.grid3')[0].children[0].querySelectorAll('.dc')[0]", "Herald on Discord",
     "A message from the BSP bot when your totem is being stolen, and another when it is over. The alert channel only ever reads \"A totem is being stolen on Frostwarf\".", 560),
    ("trade_post_market", "trade_post_concepts.html", "document.getElementById('m2')", "The Trade Post",
     "MARKET, SELL and COLLECT along the top, the lots as cards with their price and age, search and sort, and everyone at a Trade Post on the network down the right.", 600),
    ("trade_screen", "trade_post_concepts.html", "document.getElementById('t2')", "Trading with a player",
     "Your offer on the left, theirs on the right as they change it, pieces and READY under each, five pips for the countdown, and the trade chat beside your inventory.", 720),
    ("market_board", "trade_post_concepts.html", "document.getElementById('b1')", "The Market Board",
     "A Score Screen showing the newest lots on the market: the item, the price, and how long ago it was listed, on every server.", 720),
    ("wanted_cards", "buy_orders_plate.html", "document.getElementById('w1')", "Buy orders",
     "WANTED beside FOR SALE: every order as a card with who wants it, the price each and how many are still to go. The ones you can fill light up.", 600),
    ("wanted_fill", "buy_orders_plate.html", "document.getElementById('w2')", "Filling an order",
     "Pick how many to send from your inventory and press FILL: you are paid at once, less the 5% tax, and the items go to the buyer's Collect box.", 600),
    ("wanted_new", "buy_orders_plate.html", "document.getElementById('w3')", "Placing an order",
     "Find the item by name, set how many and the price each. The whole price is held from your bank, and what is not spent comes back.", 600),
    ("wanted_board", "buy_orders_plate.html", "document.getElementById('wb')", "The Wanted Board",
     "A Score Screen showing what people want, best pay first, with how many each order still needs. Put the Market Board on the next screen.", 720),
    ("lottery_page", "lottery_concepts.html", "document.getElementById('p1')", "The lottery",
     "The LOTTERY tab on a Trade Post: a drum of everyone in, the pot, how many are in and your own chance, and the last winners as ticket stubs.", 600),
    ("lottery_chat", "lottery_concepts.html", "document.getElementById('chat')", "Drawing the lottery",
     "An admin draws it: every server counts down from 5 in chat, then names the winner, who takes the whole pot.", 620),
    ("lottery_board", "lottery_concepts.html", "document.getElementById('b1')", "The Lottery board",
     "A Score Screen showing the lottery: the drum of names rolling, the pot, and the last three winners.", 720),
    ("lottery_banker", "lottery_concepts.html", "document.getElementById('k1')", "The lottery on the Portable Banker",
     "The account page shows the pot, your chance and the last winner wherever you are.", 560),
    ("lottery_admin", "lottery_concepts.html", "document.getElementById('a2')", "Running the lottery",
     "The admin page: everyone seen this season, IN or OUT and why, the days, the ranks left out, ADD and TAKE with a reason, and DRAW.", 600),
    ("credit_ticket", "store_credit_concepts.html",
     "(function(){ var d = document.createElement('div'); d.style.cssText = 'display:flex;flex-direction:column;gap:14px';"
     " ['t-a', 'tip'].forEach(function(id){ var c = document.getElementById(id); c.style.cssText = 'width:100%;height:auto'; d.appendChild(c); });"
     " document.body.appendChild(d); return d; })()", "Store credit tickets",
     "A ticket holds Shatter Pieces to spend where the server chooses. Sixteen colours, a C or D tab, and its credit, places, time and owner in the tooltip.", 760),
    ("credit_shop", "store_credit_concepts.html", "document.getElementById('s-c')", "Paying with credit",
     "Where a ticket can pay, the shop's status strip becomes the ticket. Click it to keep your credit for later.", None),
    ("credit_land", "store_credit_concepts.html", "document.getElementById('l-c')", "Credit at the Land Office",
     "A ticket for a plot name or any plot pays for land first; the plot's card shows what credit and what the bank pay.", None),
    ("credit_stamp", "store_credit_concepts.html", "document.getElementById('n-a')", "The clock starts",
     "The first purchase with a timed ticket starts its clock: the screen washes in the ticket's colour so nobody misses it. The same stamp says when one runs out.", None,
     # the stamp's still: the page draws its reduced-motion frame (2.2 s in) rather than wherever the clock is at capture
     "window.matchMedia = function(q){ return { matches: /reduced-motion/.test(q), media: q, addListener: function(){}, addEventListener: function(){} }; };"),
    ("credit_admin", "store_credit_concepts.html", "document.getElementById('a-a')", "The CREDIT tab",
     "Admins make ticket kinds in the admin panel: name, value, colour, mark, time limit, binding and the places it spends, with COPY /GIVE for a donation plugin.", None),
    ("kits_needs", "kit_conditions_concepts.html", "document.getElementById('e-b')", "Kits for players with no totem",
     "A kit can be kept for players who own no Shatter Totem anywhere on the network: one tick on the Needs line of the kit editor.", 500),
    ("kits_no_totem", "kit_conditions_concepts.html", "document.getElementById('c-a')", "Locked while you own a totem",
     "A player who owns a totem sees the kit greyed, and turned over it says why.", None),
    ("herald_card", "herald_tree_concepts.html", "document.getElementById('cv-a')", "Herald on the tree",
     "Herald sits off Alarm on the tier II ring. Its card carries your own Discord line: LINK gives a code for /link in the BSP Discord.", 700),
    ("compass_reach", "compass_reach_plate.html", "document.getElementById('c-r')", "Totem Compass reach",
     "A compass finds rival totems only inside its reach, drawn here from the side: so far each way, so far up or down. WIDER and DEEPER buy the next level, outlined in gold.", 500),
    ("radiation_strip", "totem_radiation_plate.html", "document.getElementById('plate')", "Totem radiation",
     "Every tier and upgrade raises your totem's radiation. The bar shows how far away a tracking compass can see it, and every coated layer of shielding round it cuts that distance.", 760),
    ("radiation_admin", "radiation_admin_plate.html", "document.getElementById('a-r')", "The RADIATION tab",
     "New players' totems up to Tier II give off no radiation until their owner reaches a rank or hours of play. Beside it sit the server's radiation numbers, with a chart of how far each level is seen.", 740),
    ("vault_interest", "vault_interest_plate.html", "document.getElementById('v-r')", "Coin Vault interest",
     "The bigger your hoard, the higher your interest! The INTEREST tab shows your step, what you earn a day and what is waiting, plus a prize roll every 12 hours.", 410),
    ("factory_repress", "repress_plate.html", "document.getElementById('f-r')", "Coin factories in a team",
     "In a team each member owns fewer factory slices: 10 on your own, 5 each in a team of 5. Coins pressed outside your team go through again in half the time and come out for the team.", 790),
]

CSS = """
html, body { margin: 0 !important; padding: 0 !important; width: 800px; height: 600px; overflow: hidden; background: #0f1115 !important; }
body > * { visibility: hidden; }
.bsp-band, .bsp-cap { visibility: visible; position: fixed; left: 0; width: 800px; box-sizing: border-box; z-index: 9;
  font-family: "IBM Plex Sans", "Segoe UI", system-ui, sans-serif; color: #e8eaf0; }
.bsp-band { top: 0; height: 44px; padding: 10px 20px; background: #171a21; border-bottom: 1px solid #2a2f3a; font-size: 19px; font-weight: 600; letter-spacing: .01em; }
.bsp-band b { color: #19d3b0; font-weight: 600; }
.bsp-cap { bottom: 0; min-height: 52px; padding: 9px 20px; background: #171a21; border-top: 1px solid #2a2f3a; font-size: 13px; line-height: 1.35; color: #9aa3b5; }
.bsp-target { visibility: visible !important; position: fixed !important; left: 50% !important; top: 62px !important; margin: 0 !important;
  transform: translateX(-50%) !important; transform-origin: top center; z-index: 5; }
"""


def page(slug, source, pick, title, caption, width, pre=None):
    """pre: optional JS run before the page's own scripts (a seventh column in PLATES)."""
    src = (PREVIEW / source).read_text()
    extra = f".bsp-target {{ width: {width}px !important; max-width: none !important; }}" if width else ""
    head = f"<style id=\"bsp-plate\">{CSS}{extra}</style>" + (f"<script>{pre}</script>" if pre else "")
    tail = (f"<div class=\"bsp-band\"><b>BSP-Core</b> · {title}</div><div class=\"bsp-cap\">{caption}</div>"
            f"<script>document.documentElement.setAttribute('data-theme','dark');"
            f"setTimeout(function(){{ var el = ({pick}); if (!el) {{ document.title = 'NO TARGET'; return; }} el.classList.add('bsp-target');"
            # a short element sits in the middle of the space between the band and the caption, not at its top
            f" var free = 600 - 44 - 52 - el.getBoundingClientRect().height; if (free > 36) el.style.setProperty('top', (44 + free / 2) + 'px', 'important'); }}, 300);</script>")
    if "</head>" in src:
        html = src.replace("</head>", head + "</head>", 1)
    elif "<body" in src:
        i = src.index("<body")
        html = src[:i] + head + src[i:]
    else:
        html = src.replace("<html", head + "<html", 1) if "<html" in src else head + src
    end = html.rfind("</body>") if "</body>" in html else html.rfind("</html>") if "</html>" in html else len(html)
    html = html[:end] + tail + html[end:]
    # the copy sits one folder down: relative references point back up
    html = html.replace('src="', 'src="../').replace("src='", "src='../")
    OUT.mkdir(parents=True, exist_ok=True)
    out = OUT / f"{slug}.html"
    out.write_text(html)
    return out


def main():
    pages = [page(*p) for p in PLATES]
    print("pages:", len(pages), "->", OUT)
    if len(sys.argv) > 1 and sys.argv[1] == "html":
        return
    only = set(sys.argv[2:]) if len(sys.argv) > 1 and sys.argv[1] == "only" else None
    from capture_images import shot, jpeg
    IMAGES.mkdir(parents=True, exist_ok=True)
    for (slug, *_), p in zip(PLATES, pages):
        if only is not None and slug not in only:
            continue
        tmp = Path(tempfile.gettempdir()) / f"bsp_feature_{slug}.png"
        shot(f"file://{p}", 800, 600, tmp, budget=8000)
        jpeg(tmp, IMAGES / f"feature_{slug}.jpg")
        print("captured", slug)


if __name__ == "__main__":
    main()
