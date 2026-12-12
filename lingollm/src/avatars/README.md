# The tutor's character

`talk-move-breathe.riv` is the source of the tutor (`LingoAvatar`, `lingo-avatar.js`): a Rive file from the Rive
community, kept as it was downloaded.

- **"Talk, Move, Breathe! Rive Animation"** by **SaadHasnain**,
  <https://rive.app/marketplace/18349-34434-talk-move-breathe-rive-animation/>, licensed under
  [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/); a remix of
- **"Curious Phone Girl"** by **3dfactor**, <https://rive.app/marketplace/5845-11463-curious-phone-girl/>, licensed
  under [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/).

LingoLLM uses a modified copy, `lingollm/src/main/frontend/avatars/tutor.riv`, made by `tools/tutor_avatar.py` (run it
from the repository root after changing this file or the script; `--accent '#rrggbb'` changes the colour of the
sweater). The changes: the play/pause buttons of the demo are hidden, the background is transparent, and the
joysticks of the head and the brows no longer drive their timelines, so the page moves the head and the brows itself.
`python3 tools/tutor_avatar.py --dump FILE.riv` lists the artboards, objects and animations of a Rive file.

The credit above must stay with the character wherever LingoLLM is distributed (the user manual shows it too).
