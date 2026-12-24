# Proposal

## Why

The launcher icon was a raster glow of three bars on pure black. Its art ran past the adaptive-icon safe zone, so round launchers clipped it. Its themed-icon layer reused the colour image, so Android 13+ showed a blurred smudge. Its neon colours did not match the app's palette. Notifications used the launcher icon as their small icon, which Android draws as a blank square.

## What Changes

- The release launcher icon becomes vector art: the three-bar stack as one rounded block, sliding along a diagonal cut, with a d-pad and face buttons cut into the bars' thick ends. The bars use the app's SteelBlue, Gold and RarityEpic. Depth comes from colour: lit faces brighten toward the upper left, and faces past the cut take a deeper, hue-shifted shade. A faint light from the same direction falls on the navy background.
- A dedicated monochrome layer gives themed icons a sharp silhouette that keeps the controller cuts.
- Notifications use a new white silhouette small icon.
- The debug icon keeps its DBG badge. Its themed silhouette is cut back around the badge so the badge stays legible.
- The raster foreground PNGs and legacy mipmap WebPs are removed. With minSdk 33, `mipmap-anydpi` always applies.

## Capabilities

### Modified Capabilities

- `build-variant-identity` clarifies that debug identity leaves the release icon unaffected, rather than freezing the release icon's design, and gains a requirement that release icons render correctly in every system presentation.

## Impact

Launcher, themed and notification icons change on update. No code paths, data or settings change beyond the notifiers' small-icon resource.
