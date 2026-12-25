# Fonts

The repository includes all five fonts in [res/font](../app/src/main/res/font/). A build needs no font download.

| Resource | Use | License information |
|---|---|---|
| `roboto_flex.ttf` | Interface text | SIL Open Font License 1.1 in font metadata |
| `noto_sans_runic.ttf` | Default Futhark font | SIL Open Font License 1.1 in font metadata |
| `babelstone_runic.ttf` | Futhark option | SIL Open Font License 1.1 in font metadata |
| `babelstone_runic_ruled.ttf` | Ruled Futhark option | SIL Open Font License 1.1 in font metadata |
| `fairfax_hd_cirth.ttf` | All Cirth text | [Bundled SIL Open Font License 1.1](../app/src/main/assets/licenses/FairfaxHD-OFL.txt) |

The BabelStone files specify the reserved font name BabelStone. Keep the copyright and license information with the files.

[RunicTextRenderer](../app/src/main/java/com/po4yka/runatal/util/RunicTextRenderer.kt) selects the font from the script and user preference.
Cirth uses a private-use range. See [Cirth encoding and font](fonts/CIRTH_FONT.md) for the source, subset, and verification procedure.
Use the same script and glyph mapping in text, images, and widgets. If a mapping changes, check stored glyphs, migrations, and historical engine versions.
