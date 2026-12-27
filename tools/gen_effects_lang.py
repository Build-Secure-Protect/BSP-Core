#!/usr/bin/env python3
"""Writes the wording for the newer totem powers (Bouncy, X-ray, Cloaking, Recall, Recall Block, Herald, Tripwire) into en_us.json, and the
Ghost Block's empty blockstate and model (X-ray's stand-in block).

  python3 tools/gen_effects_lang.py
"""
import json
from pathlib import Path

LANG = Path(__file__).resolve().parent.parent / "src/main/resources/assets/bsp_core/lang/en_us.json"
KEYS = {
    "buff.bsp_core.bouncy": "Bouncy",
    "buff.bsp_core.bouncy.effect": "%s%% less fall damage; land from 3 blocks or more and bounce back up with %s%% of the speed",
    "buff.bsp_core.xray": "X-ray",
    "buff.bsp_core.xray.effect": "Blocks within %s turn to faint glass for %s s, ores show through them bright; recharges in %s s",
    "block.bsp_core.ghost_block": "Ghost Block",
    "tooltip.bsp_core.shatter_totem.spent": "Spent. A dead copy: the real totem went back to its holder, stands elsewhere, or was destroyed.",
    "message.bsp_core.shatter_totem.returned": "Your Shatter Totem came back to you. It cannot be stored away from you.",
    "message.bsp_core.shatter_totem.spent": "That totem is spent: its holder has the real one.",
    "message.bsp_core.shatter_totem.destroyed": "Shatter Totem destroyed for good (creative mode).",
    "message.bsp_core.shatter_totem.back": "Your Shatter Totem is back with you. It stood at %s while you were away.",
    "message.bsp_core.shatter_totem.stands_at": "Your Shatter Totem stands at %s, where you logged out.",
    "message.bsp_core.shatter_totem.being_stolen": "Your Shatter Totem at %s is being stolen right now. Go!",
    "message.bsp_core.shatter_totem.gone": "Your Shatter Totem no longer stands at %s, where you logged out: someone took it.",
    "buff.bsp_core.cloaking": "Cloaking",
    "buff.bsp_core.cloaking.effect": "Outsiders see the land as the world generated it in a %1$s x %1$s x %1$s box, and nobody inside it; uses %2$s mB/t of plasma",
    "buff.bsp_core.recall": "Recall",
    "buff.bsp_core.recall.effect": "While the totem is being stolen you may teleport to within %s blocks of it",
    "buff.bsp_core.herald": "Herald",
    "buff.bsp_core.herald.effect": "Your totem calls you on Discord when it is being stolen",
    "buff.bsp_core.tripwire": "Tripwire",
    "buff.bsp_core.tripwire.effect": "Redstone signal while an outsider is within %s blocks",
    "gui.bsp_core.tripwire.range": "Range:",
    "gui.bsp_core.tripwire.blocks": "%s blocks",
    "gui.bsp_core.tripwire.off": "off",
    "gui.bsp_core.tripwire.next": "NEXT",
    "gui.bsp_core.tree.why.cap_short": "Tier %s limit. Raise to Tier %s",
    "gui.bsp_core.tree.not_yours_short": "Only its owner can buy upgrades",
    "message.bsp_core.tripwire.not_yours": "Only those who may upgrade this totem can change its range",
    "gui.bsp_core.tree.why.discord": "This server is not linked to Discord",
    "buff.bsp_core.recall_block": "Recall Block",
    "buff.bsp_core.recall_block.effect": "Delays the owner's Recall offer by %s s while you steal with this totem in your offhand",
    "key.bsp_core.recall_accept": "Accept a Recall",
    "key.bsp_core.recall_decline": "Decline a Recall",
    "key.bsp_core.xray": "X-ray on/off",
    "key.bsp_core.siege": "Siege on/off",
    "buff.bsp_core.thief_step": "Thief's Step",
    "buff.bsp_core.thief_step.effect": "No footsteps; an Alarm of level %s or lower does not see you",
    "buff.bsp_core.siege": "Siege",
    "buff.bsp_core.siege.effect": "Press its key: Fortify does not slow your mining or resist your explosions for %s s; recharges in %s s",
    "buff.bsp_core.harvest": "Harvest",
    "buff.bsp_core.harvest.effect": "BSP ores taken within %s blocks grow back after %s s, one at a time; uses %s mB/t of plasma while any wait",
    "message.bsp_core.siege.none": "You carry no Siege power",
    "message.bsp_core.siege.recharging": "Siege recharges in %s s",
    "message.bsp_core.siege.on": "Siege: full mining speed for %s s",
    "buff.bsp_core.overclock.effect": "Every Plasma Injector fed by this totem speeds its machine up %s%% more",
    "buff.bsp_core.sentinel": "Sentinel",
    "buff.bsp_core.sentinel.effect.1": "A strip at the top of your screen, from anywhere: how many are inside your Alarm cube",
    "buff.bsp_core.sentinel.effect.2": "The strip names them",
    "buff.bsp_core.sentinel.effect.3": "The strip shows how far each is from the totem",
    "buff.bsp_core.sentinel.effect.4": "Live positions, and a marker through walls on each intruder near you",
    "gui.bsp_core.sentinel.totem": "TOTEM %s, %s, %s",
    "gui.bsp_core.sentinel.steal": "STEAL: %s, %s s",
    "gui.bsp_core.sentinel.inside": "%s inside",
    "gui.bsp_core.sentinel.distance": "%s m",
    "hud.bsp_core.recall.title": "Totem under attack",
    "hud.bsp_core.recall.distance": "%s %s blocks away",
    "hud.bsp_core.recall.elsewhere": "In another dimension",
    "hud.bsp_core.recall.lands": "Recall lands you within %s blocks",
    "hud.bsp_core.recall.keys": "[%s] Recall    [%s] Stay",
    "message.bsp_core.recall.resting": "Recall is resting for another %s min",
    "message.bsp_core.recall.expired": "The Recall offer has run out",
    "message.bsp_core.recall.done": "Recalled to within %s blocks of your totem",
    "message.bsp_core.xray.none": "You carry no X-ray power",
    "message.bsp_core.xray.recharging": "X-ray recharges in %s s",
    "message.bsp_core.xray.hint.ready": "X-ray ready: press %s",
    "message.bsp_core.xray.hint.recharging": "X-ray recharges in %s s, then press %s",
    "message.bsp_core.xray.hint.on": "X-ray on for %s s more (%s switches it off)",
    "message.bsp_core.xray.hint.unbound": "X-ray ready: bind its key in Controls (BSP-Core, X-ray)",
}
lang = json.loads(LANG.read_text())
lang.update(KEYS)
LANG.write_text(json.dumps(lang, indent=2, ensure_ascii=False) + "\n")
print(f"wrote {len(KEYS)} effect lines")

# The Ghost Block (X-ray's stand-in for a hidden block) draws nothing, but a blockstate and an empty model keep the model loader quiet.
ASSETS = LANG.parent.parent
(ASSETS / "blockstates").mkdir(parents=True, exist_ok=True)
(ASSETS / "models/block").mkdir(parents=True, exist_ok=True)
(ASSETS / "blockstates/ghost_block.json").write_text(json.dumps({"variants": {"": {"model": "bsp_core:block/ghost_block"}}}, indent=1) + "\n")
(ASSETS / "models/block/ghost_block.json").write_text(json.dumps({"textures": {"particle": "minecraft:block/stone"}, "elements": []}, indent=1) + "\n")
print("ghost block assets written")
