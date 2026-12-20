# Architecture Presentation

- `TruX_Architecture.pdf`: 14-page landscape presentation, ready to present.
- `TruX_Architecture.pptx`: matching editable PowerPoint deck with speaker notes.
- `Presenter_Notes.md`: discussion notes for each slide.
- `dashboard.png`: captured local emulator evidence used on the demonstration slide.

The deck separates verified local behavior from pending AAOS integration. It
covers the five assignment requirements, architecture, VHAL data flow, boot and
native SystemUI ownership, energy assumptions, build/test commands and handoff.
Three short code walkthroughs show speed normalization, boot service startup
and arrival-battery calculation. Each includes what it does, why it was designed
that way, an exact source excerpt with a line reference, and verification limits.
The snippets are read directly from the repository during generation; rebuilding
fails if the expected source anchors no longer exist.

## Rebuild

Run from the repository root:

```powershell
.\.venv\Scripts\python.exe -m pip install -r docs\requirements-presentation.txt
.\.venv\Scripts\python.exe docs\build_presentation.py
```

The generator validates text bounds and produces both formats from one source.
Evidence counts are a dated snapshot, not a live CI feed; update slide content
and screenshots after platform integration. See `docs/AAOS_HANDOFF.md` for the
remaining implementation and acceptance gates.