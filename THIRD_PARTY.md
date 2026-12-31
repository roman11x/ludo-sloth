# Third-party material

| What | Where in this project | Source | Licence |
|---|---|---|---|
| Decorative shapes (cookie, clover, flower), rewritten in Java | `View/material/MaterialShapes.java` | `MaterialShapes.kt` in androidx `compose.material3`, commit `81a15b38f0c76e5c8f3c242ba72e4bcda1daaa32` | Apache 2.0, `src/main/resources/licenses/Apache-2.0.txt` |
| Component sizes, corners, type scale, colour roles and state opacities, used as values in our own CSS | `View/ludo.css` | `tokens` package of androidx `compose.material3`, same commit | Apache 2.0, same file |
| HCT colours, tonal palettes, and choosing a colour from an image: `Cam16`, `ColorUtils`, `Hct`, `HctSolver`, `MathUtils`, `PixelCounts`, `PointProvider`, `PointProviderLab`, `Quantizer`, `QuantizerCelebi`, `QuantizerResult`, `QuantizerWsmeans`, `QuantizerWu`, `Score`, `TonalPalette`, `ViewingConditions`; changed: package name, and annotations that need other libraries removed | `Model/theme/materialcolor` | Java files of [material-color-utilities](https://github.com/material-foundation/material-color-utilities), commit `e7dd2e6b54aa20d9a820aa11598a020e04ff9aa1` | Apache 2.0, same file |
| Which tint and tone each colour role has, based on the Tonal Spot scheme; changed: stronger tint on backgrounds and light containers | `Model/theme/ColorRole.java`; the default theme's values also in `View/ludo.css` | same project and commit | Apache 2.0, same file |
| Inter typeface, version 4.001 (Regular, Medium, Bold) | `src/main/resources/fonts` | [Inter](https://github.com/rsms/inter), files from the npm package `@expo-google-fonts/inter` 0.4.3; changed: overlapping outlines merged with fontTools, because JavaFX draws the overlaps as holes | SIL Open Font License 1.1, `src/main/resources/licenses/Inter-OFL-1.1.txt` |
| Pictures of Master Sloth | `src/main/resources/sloth` | made for the team with AI image tools: the character and his bow by Roman, the other pictures by Maor from Roman's character | our own material |

The licence files are packed into the JAR with the game.
