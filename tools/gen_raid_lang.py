#!/usr/bin/env python3
"""Writes the raid kits wording (Region Guard request RG-C18) into en_us.json: the Raid Kit Shop, its screen, the KITS tab's
RAID KITS and PACKS lists, the KIT mark's tooltip, and the refusals other parts of BSP-Core give for raid kit gear.

  python3 tools/gen_raid_lang.py
"""
import json
from pathlib import Path

LANG = Path(__file__).resolve().parent.parent / "src/main/resources/assets/bsp_core/lang/en_us.json"
M = "message.bsp_core.raid."
G = "gui.bsp_core.raid."
K = "gui.bsp_core.kit."
KEYS = {
    "block.bsp_core.raid_kit_shop": "Raid Kit Shop",
    "tooltip.bsp_core.raid_kit": "Raid kit: can't be extracted",

    # what buying, cancelling and the admin's changes come to
    M + "off": "The Raid Kit Shops are closed on this server",
    M + "network": "The network is out of reach: nothing can be bought or paid back until it is back",
    M + "loading": "Your raid gear is still being read from the network. Try again in a moment.",
    M + "busy": "Your last purchase is still going through",
    M + "no_kit": "There is no raid kit %s for sale",
    M + "no_pack": "There is no extraction pack %s for sale",
    M + "already": "%s already waits for your next raid",
    M + "short_coins": "%s costs %s in coins; you carry %s",
    M + "short_pieces": "%s costs %s; you have %s",
    M + "gone": "You left before the purchase went through: it was paid back",
    M + "bought_kit": "Bought the %s kit for %s. It waits for your next raid.",
    M + "bought_pack": "Bought the %s pack (%s slots) for %s. It waits for your next raid.",
    M + "cancelled": "Cancelled %s and paid it back in full",
    M + "nothing": "Nothing of that kind waits for your raid",
    M + "owed_coins": "Raid Kit Shop: %s in coins paid back to you",
    M + "staff_gave_kit": "Staff gave you the %s kit. It waits for your next raid.",
    M + "staff_gave_pack": "Staff gave you the %s pack. It waits for your next raid.",
    M + "staff_cancelled_kit": "Staff cancelled your waiting %s kit",
    M + "staff_cancelled_pack": "Staff cancelled your waiting %s pack",
    M + "staff_paid_back": "Raid Kit Shop: %s paid back to you (%s)",
    M + "bad_value": "That value is not allowed",
    M + "removed_at_login": "Raid kit gear stays in raids: what you carried was taken back",
    M + "container_blocked": "Raid kit gear stays with you: it goes into no container",
    M + "saved": "Saved %s",
    M + "deleted": "Deleted %s. Gear already bought still waits as it was bought.",
    M + "stale": "Changed elsewhere since you opened it: look again, then save",
    M + "id_taken": "The id %s is taken",
    M + "bad_id": "An id has 2 to 24 lower-case letters, digits or underscores",
    M + "bad_name": "A name has 1 to %s characters",
    M + "bad_description": "Keep the description under %s characters",
    M + "no_items": "A raid kit needs at least one item to be switched on",
    M + "too_many_items": "A raid kit holds at most %s stacks",
    M + "empty_item": "A raid kit slot is empty",
    M + "marked_item": "%s came from a raid kit and can't go into another",
    M + "money_item": "%s can't go into a raid: no Shatter Coins, store credit or totems",
    M + "bad_item": "%s can't go into a raid kit",
    M + "bad_icon": "That icon can't be used for a raid kit",
    M + "bad_price": "That price can't be used",
    M + "too_big": "This raid kit holds too much data to save; take some items out",
    M + "bad_slots": "A pack has %s to %s slots",
    M + "too_many_kits": "The shops hold at most %s raid kits",
    M + "too_many_packs": "The shops hold at most %s extraction packs",

    # the shop's screen (owner's pick 19A)
    G + "title": "RAID KIT SHOP",
    G + "free": "free",
    G + "price_pieces": "%s pieces",
    G + "price_coins": "%s in coins",
    G + "waiting": "WAITING FOR YOUR NEXT RAID: %s kit · %s pack",
    G + "waiting_none": "Nothing waits for your next raid. Pick a kit and a pack, or go in with neither.",
    G + "waiting_loading": "Reading your raid gear from the network...",
    G + "no_kit": "no",
    G + "no_pack": "no",
    G + "no_kits": "No raid kits are for sale here.",
    G + "stacks": "%s stacks",
    G + "buy": "BUY",
    G + "bought_cancel": "BOUGHT · CANCEL",
    G + "packs_title": "EXTRACTION PACKS · how many stacks you can get out of one raid",
    G + "none": "NONE",
    G + "slots_price": "slots · %s",
    G + "none_hint": "without a pack",
    G + "none_now": "yours for now",
    G + "you_have": "YOU HAVE",
    G + "balance": "%s pieces in the bank · %s in coins",
    G + "close": "CLOSE",
    G + "ask_kit": "Buy the %s kit?",
    G + "ask_pack": "Buy the %s pack?",
    G + "ask_cost": "It costs %s.",
    G + "ask_pack_what": "You can get %s stacks out of your next raid instead of %s.",
    G + "ask_replaces": "Your %s waiting now is paid back in full and replaced.",
    G + "warn_kit": "Raid kit gear is only for raids. It waits for your next raid on any arena, and CANCEL pays it back until then. "
                    "Once the raid hands it out, leaving the server loses the kit and what you paid for it.",
    G + "warn_pack": "The pack waits for your next raid on any arena, and CANCEL pays it back until then. "
                     "Once the raid starts, leaving the server loses it and what you paid for it.",
    G + "confirm": "BUY",
    G + "back": "BACK",

    # the admin panel's KITS tab: RAID KITS and PACKS (owner's pick 1A)
    K + "mode.kits": "KITS",
    K + "mode.raid": "RAID KITS",
    K + "mode.packs": "PACKS",
    K + "raid.none": "No raid kits yet",
    K + "raid.count": "%s raid kits",
    K + "raid.pick": "Pick a raid kit, or make one with NEW RAID KIT.",
    K + "raid.pieces": "PIECES",
    K + "raid.coins": "COINS",
    K + "raid.pieces_hint": "from the bank",
    K + "raid.coins_hint": "copper-coin units, carried",
    K + "raid.waiting": "Waiting for a raid now: %s",
    K + "raid.hint1": "Changes apply to the next purchase.",
    K + "raid.hint2": "Kits already bought keep their items.",
    K + "raid.k.new": "NEW RAID KIT",
    K + "pack.none": "No packs yet",
    K + "pack.count": "%s packs",
    K + "pack.pick": "Pick a pack, or make one with NEW PACK.",
    K + "pack.new": "NEW EXTRACTION PACK",
    K + "pack.title": "EXTRACTION PACK",
    K + "pack.slots": "Slots",
    K + "pack.slots_hint": "stacks out of a raid",
    K + "pack.pieces": "pieces from the bank",
    K + "pack.waiting": "Waiting for a raid now: %s",
    K + "pack.hint": "Shift with the arrows: 5 slots at a time",
    K + "pack.k.new": "NEW PACK",

    # other parts of BSP-Core refusing raid kit gear
    "message.bsp_core.kit.raid_item": "Gear from a raid kit can't go into a kit",
    "message.bsp_core.shop.raid_item": "Gear from a raid kit can't go on a shop card",
    "message.bsp_core.config.raid_item": "Gear from a raid kit can't go on a shop card",
    "message.bsp_core.tracking.insert_raid_kit": "Raid kit gear goes into no machine",
}

lang = json.loads(LANG.read_text())
lang.update(KEYS)
LANG.write_text(json.dumps(lang, indent=2, ensure_ascii=False) + "\n")
print(f"wrote {len(KEYS)} raid kit lines")
