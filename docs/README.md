# Brief Insight guides

[Project overview](../README.md) · [Latest release](https://github.com/Gianeuz/brief-insight/releases/latest) · [Troubleshooting](troubleshooting.md)

## Using Now Brief

- [Installation and updates](installation.md) — Check compatibility, open your first brief and enable ongoing notifications.
- [Customization](customization.md) — Arrange your feed, choose widget styles and set your language.
- [Lock-screen setup](lockscreen.md) — Add rotating highlights on supported devices.
- [Smart cards](brief/smart-cards.md) — Choose which cards appear, in what order and for how long.
- [Optional Gemini setup](api-configuration.md) — Add, test or remove your own API key.

Read the [privacy guide](../PRIVACY.md) to see what each feature shares. For security concerns, follow the [reporting instructions](../SECURITY.md).

## Graphics and animation

The [launcher](brief/launcher.svg), [weather and activity icons](brief/icons/), [heart](brief/ic_brief_heart.svg) and [oxygen](brief/ic_brief_oxygen.svg) are editable SVGs. Run `python3 tools/brief_icons.py` with FontTools and skia-pathops to rebuild the Android vectors and [single-color cut files](brief/cuts/). The cut files use closed outlines with overlapping strokes merged. Select the physical size in your cutting software.

Widget previews draw text, curves and gradients at the preview’s actual size. Android hosts use the same artwork through RemoteViews, with bounded bitmaps for dynamic labels and lossless animated WebP for moving layers. The artwork uses a 60 fps timeline. Identical frames can share one longer hold, and the launcher controls playback.

To rebuild widget assets from the project root, run the following scripts in order.

1. [brief_vectors.py](../tools/brief_vectors.py) generates the [SVGs](brief/) and Android vector artwork. It needs PyGObject, Cairo, Pango and the Lato fonts.
2. [brief_motion.py](../tools/brief_motion.py) renders badges from those SVGs at twice the output dimensions and downsamples to 416 × 416. It needs librsvg and GdkPixbuf.
3. [brief_gradients.py](../tools/brief_gradients.py) renders 1344 × 364 backgrounds from the [shared gradient colors](../app/src/main/res/values/brief_flow.xml).

Both animation scripts stream raw RGBA frames to FFmpeg with the libwebp_anim encoder. [brief_webp.py](../tools/brief_webp.py) checks the lossless frame format, dimensions, loop count and duration before replacing an asset. No raw frame sequence ships in the app. Run `python3 -m unittest discover -s tools` to verify the packaged sources and SVG outlines.
