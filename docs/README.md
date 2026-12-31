# Brief Insight guides

[Project overview](../README.md) · [Latest release](https://github.com/Gianeuz/brief-insight/releases/latest) · [Troubleshooting](troubleshooting.md)

## Using Now Brief

- [Installation and updates](installation.md) — Check compatibility, open your first brief and enable ongoing notifications.
- [Customization](customization.md) — Arrange your feed, choose widget styles and set your language.
- [Lock-screen setup](lockscreen.md) — Add rotating highlights on supported devices.
- [Smart cards](brief/smart-cards.md) — Choose which cards appear, in what order and for how long.
- [Optional Gemini setup](api-configuration.md) — Add, test or remove your own API key.

Read the [privacy guide](../PRIVACY.md) to see what each feature shares. For security concerns, follow the [reporting instructions](../SECURITY.md).

## Widget artwork

The [artwork directory](brief/) contains the source SVGs used in the widget previews. To regenerate the assets, run [brief_vectors.py](../tools/brief_vectors.py) before [brief_motion.py](../tools/brief_motion.py). Use [brief_gradients.py](../tools/brief_gradients.py) for the animated lock-screen backgrounds. Each script lists its dependencies.
