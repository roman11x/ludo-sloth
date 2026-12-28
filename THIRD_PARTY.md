# Third-party material

| What | Where in this project | Source | Licence |
|---|---|---|---|
| Decorative shapes (cookie, clover, flower), rewritten in Java | `View/material/MaterialShapes.java` | `MaterialShapes.kt` in androidx `compose.material3`, commit `81a15b38f0c76e5c8f3c242ba72e4bcda1daaa32` | Apache 2.0, `src/main/resources/licenses/Apache-2.0.txt` |
| Component sizes, corners, type scale, colour roles and state opacities, used as values in our own CSS | `View/ludo.css` | `tokens` package of androidx `compose.material3`, same commit | Apache 2.0, same file |
| Montclair light and dark colours, generated once and stored as values | `View/ludo.css`, `View/theme-dark.css` | Tonal Spot scheme of [material-color-utilities](https://github.com/material-foundation/material-color-utilities), commit `e7dd2e6` | Apache 2.0, same file |
| Inter typeface, version 4.001 (Regular, Medium, Bold) | `src/main/resources/fonts` | [Inter](https://github.com/rsms/inter), files from the npm package `@expo-google-fonts/inter` 0.4.3; changed: overlapping outlines merged with fontTools, because JavaFX draws the overlaps as holes | SIL Open Font License 1.1, `src/main/resources/licenses/Inter-OFL-1.1.txt` |

The licence files are packed into the JAR with the game.
