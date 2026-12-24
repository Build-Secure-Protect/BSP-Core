#!/usr/bin/env python3
"""Writes Team Map's wording (the hover lines on JourneyMap for teammates and allies) into en_us.json.

  python3 tools/gen_team_map_lang.py

Edit here and rerun.
"""
import json
from pathlib import Path

LANG = Path(__file__).resolve().parent.parent / "src/main/resources/assets/bsp_core/lang/en_us.json"

KEYS = {
    "tooltip.bsp_core.team_map.team": "Team %s",
    "tooltip.bsp_core.team_map.ally": "Ally, team %s",
    "tooltip.bsp_core.team_map.distance": "%s m away",
    "tooltip.bsp_core.team_map.underground": "Under cover",
}

lang = json.loads(LANG.read_text())
lang.update(KEYS)
LANG.write_text(json.dumps(lang, indent=2, ensure_ascii=False) + "\n")
print(f"wrote {len(KEYS)} Team Map lines")
