#!/usr/bin/env python3
"""Writes the Plasma Interface screen wording into en_us.json.

  python3 tools/gen_interface_lang.py
"""
import json
from pathlib import Path

LANG = Path(__file__).resolve().parent.parent / "src/main/resources/assets/bsp_core/lang/en_us.json"
KEYS = {
    "gui.bsp_core.interface.supply": "%s mB/t",
    "gui.bsp_core.interface.cloak": "The totem makes %s; its powers take %s",
    "gui.bsp_core.interface.title": "Plasma Network",
    "gui.bsp_core.interface.reset": "RESET VIEW",
    "gui.bsp_core.interface.zoom": "Zoom %s%%",
    "gui.bsp_core.interface.members": "%s of %s interfaces joined",
    "gui.bsp_core.interface.refused": "refused",
    "gui.bsp_core.interface.shut": "shut",
    "gui.bsp_core.interface.sources": "Sources: %s",
    "gui.bsp_core.interface.needed": "%s needed",
    "gui.bsp_core.interface.stored": "%s going into tanks",
    "gui.bsp_core.interface.spare": "%s spare",
    "gui.bsp_core.interface.short": "%s short",
    "gui.bsp_core.interface.blocked": "%s can't get through",
    "gui.bsp_core.interface.lost": "%s lost on the way",
    "gui.bsp_core.interface.fullup": "full: no more fits",
    "gui.bsp_core.interface.line": "The whole line",
    "gui.bsp_core.interface.cables": "Cables: %s, repeaters: %s",
    "gui.bsp_core.interface.receivers": "Machines and tanks: %s",
    "gui.bsp_core.interface.pick": "Click a block for its figures",
    "gui.bsp_core.interface.passes": "%s mB/t passing",
    "gui.bsp_core.interface.enough": "just enough",
    "gui.bsp_core.interface.gives": "gives %s mB/t",
    "gui.bsp_core.interface.takes": "takes %s mB/t",
    "gui.bsp_core.interface.gets": "gets %s of %s mB/t",
    "gui.bsp_core.interface.full": "fed in full",
    "gui.bsp_core.interface.on": "on: %s",
    "gui.bsp_core.interface.far": "out of reach",
    "gui.bsp_core.interface.far.help": "too far for its weakest cable",
    "gui.bsp_core.interface.cut": "too big",
    "gui.bsp_core.interface.cut.help": "too big: no plasma past here",
    "gui.bsp_core.interface.cut.line": "Too big: cut at %s blocks",
    "gui.bsp_core.interface.label.spare": "%s, %s spare",
    "gui.bsp_core.interface.label.short": "%s, %s short",
    "gui.bsp_core.interface.label.full": "%s full, %s short",
    "gui.bsp_core.interface.label.sources": "%s from %s",
    "gui.bsp_core.interface.legend.ok": "Blue: enough",
    "gui.bsp_core.interface.legend.spare": "Violet: more than is used",
    "gui.bsp_core.interface.legend.short": "Red: too little",
    "gui.bsp_core.interface.legend.refused": "not part of the group",
    "gui.bsp_core.interface.help": "Drag to turn, right-drag to pan, scroll to zoom.",
    "gui.bsp_core.projector.active_reserve": "PROJECTING (on the base's tank)",
    "item.bsp_core.plasma_network_scanner": "Plasma Network Scanner",
    "tooltip.bsp_core.plasma_network_scanner": "Right-click any cable or machine on a plasma line to open its network map.",
    "tooltip.bsp_core.plasma_network_scanner.sneak": "Sneak + right-click uses the block as usual",
    "message.bsp_core.plasma_network_scanner.none": "No plasma network runs here",
    "message.bsp_core.plasma_network_scanner.not_yours": "Only players who may use this network can see its map",
    "jei.bsp_core.info.plasma_network_scanner": "Opens the network map from any block of a plasma line: a cable, repeater, valve, interface, extractor, injector, charger, tank or projector, or a machine with a Plasma Injector on it. The map shows the whole line in 3D. Blue cables bring enough, violet ones more than is used, red ones too little. It works only for players who may use the network, and never wears out.",
}
lang = json.loads(LANG.read_text())
for old in ("gui.bsp_core.interface.drums", "gui.bsp_core.interface.legend.drum", "gui.bsp_core.interface.help.0", "gui.bsp_core.interface.help.1", "gui.bsp_core.interface.help.2", "gui.bsp_core.interface.help.3",
            "gui.bsp_core.interface.delivered", "gui.bsp_core.interface.extractors", "gui.bsp_core.interface.legend.cable", "gui.bsp_core.interface.legend.extractor", "gui.bsp_core.interface.refused_n", "gui.bsp_core.interface.supply_from"):  # renamed or folded
    lang.pop(old, None)
lang.update(KEYS)
LANG.write_text(json.dumps(lang, indent=2, ensure_ascii=False) + "\n")
print(f"wrote {len(KEYS)} interface lines")
