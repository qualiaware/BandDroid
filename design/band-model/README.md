# Neural Band render assets

These files are for offline rendering. Keep the models here and export only finished artwork to the Android project.

- `neural-band.glb` is Black. `neural-band-sand.glb` is Sand. Both are self-contained.
- `neural-band.blend` is the editable Blender 4.3 source in Black. Use the GLBs to reproduce the two finishes.
- `preview.jpg` compares the finishes. The WebPs rotate, the views sheets show the interior, and `gestures.jpg` shows the poses.

## Model

The wrist opening is centered at the origin. Standard glTF meters, Y up, fingers toward −Z and thumb toward −X. One millimeter equals 0.001 model units. The oval opening is approximately 60 mm across before sensor intrusion. The band exterior including the clasp is roughly 71 × 61 × 30 mm. The fabric is 27 mm wide.

The Strap covers the Module. Button and ButtonRim sit along its edge. Sensors contains six transverse capsules on the fabric in two groups of three and two contacts on the housing. Each has a dark center and metallic ends. Buckle, HingePins, IndexMark and Flap are independent meshes. Flap pivots at the buckle around the local Z axis. Animate its opening only over a small angle for rigid motion. A fully unwrapped strap would need additional deformation.

Strap and Flap share a woven textile material with embedded repeating base color and tangent-space normal textures. Keep repeat wrapping and mipmapping enabled. Use white base color for the supplied fabric. Swap the GLB for the other colorway to also change the buckle and alignment detail. Provide environment lighting. No cameras or lights are stored in either asset.

Hide RightHand for the standalone band. Try a square camera at (0, 0.008, 0.155) looking at the origin with 32° vertical FOV and 0.001 m near clip. For a gesture close-up start at (−0.42,−0.24,−0.17) looking at (0,−0.01,−0.071).

## Motion

Play one clip at a time in seconds. With Filament gltfio, call applyAnimation and then updateBoneMatrices each frame. Use the runtime duration and return to rest on completion.

| Clip | Duration | Motion |
|---|---:|---|
| IndexTap | 0.667 s | Thumb and index close once |
| MiddleDoubleTap | 1.000 s | Thumb and middle close twice |
| ThumbSwipeUp | 1.067 s | Thumb moves along the bent index |

Forearm → Wrist → Thumb1–3, Index1–3, Middle1–3, Ring1–3 and Little1–3. For a pinch hold, pause IndexTap around 0.36 s and resume to release. The samples use authored poses without runtime collision constraints.

## Visual references and limitations

This is a visual approximation. The crown profile, buckle construction, sensor heights, exact shape of the two contacts beneath the pod and textile colors are estimated. No manufacturing CAD, measured color samples or motion capture were available.

- [Meta Sand catalog image](https://lookaside.fbsbx.com/catalog_manager/media/?image_id=717342507372612)
- [Meta Black catalog image](https://lookaside.fbsbx.com/catalog_manager/media/?image_id=856880966796257)
- [Meta store](https://www.meta.com/ai-glasses/accessories/neural-band/?variant=sand)
- [Hands-on interior photo](https://d29szjachogqwa.cloudfront.net/videos/user-uploaded/meta_display_neural_bamd_.jpg)
