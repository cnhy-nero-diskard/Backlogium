# Design

## Context

Android masks the adaptive icon into a circle, squircle or other shape chosen by the launcher, shows only the monochrome layer's alpha for themed icons, and draws notification small icons from alpha alone. The previous icon was designed as a single picture and broke in each of these presentations.

## Decisions

- **Keep the bar stack, as one rounded block.** A "B" monogram and a pile-with-checkmark were considered and rejected in favour of the existing mark. Three equal pill-shaped bars read as a menu (≡) button inside a squircle. Restoring the original icon's slide along one diagonal cut, and giving the stack a single rounded-block outline (outer corners r=9, inner corners small), fixes that and sits naturally in both circle and squircle masks.
- **Controller motifs as cuts, not overlays.** The d-pad sits in the bottom bar's thick left end and the face buttons in the top bar's thick right end, mirroring a controller across the slide. Because they are holes in the shape, they survive in themed icons, where colour does not. A sparkle cut was rejected as too close to other assistants' marks, and a play-button cut as reading like a media player. Button symbols copied from a console maker were avoided.
- **Depth from hue-shifted shading.** A flat darker shade past the cut read as two painted stripes, and a white highlight strip along the crease was rejected as too stark. Faces past the cut instead shift hue (steel toward indigo, gold toward burnt orange, purple toward deep violet) and are darkest at the crease. Lit faces brighten toward the upper-left light, and the background takes a faint radial light from the same direction.
- **Gradients stay in the vector.** `aapt:attr` gradients and group `clip-path` are supported from API 24. With minSdk 33, no raster fallback is needed.
- **Notification icon without cuts.** At status-bar size the controller cuts would be under a pixel, so the small icon is the plain stack silhouette.

## Verification

Each drawable was rendered from its XML and compared against the design (zero pixel difference), then checked in circle and squircle masks, in themed mode, at 32–96 px, with the debug badge in colour and themed modes, and against the 33dp safe-zone radius. A build and an on-device check of the launcher, themed icon and a notification are still required.
