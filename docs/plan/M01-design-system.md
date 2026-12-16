# M01: Design system

**Goal:** every shared visual building block from the mockups exists in `core/designsystem` with tokens, previews and screenshots, so later milestones only assemble screens.

**Depends on:** M00. **Branch:** `m01-design-system`.

**Read first:** `docs/design/03-design-system.md` (all of it), `docs/mockups/assets/css/flove.css`, mockups `04-home.html`, `05-questions.html`, `08-feed.html`, `19-settings.html` (for real-world use of the components).

## Scope

**In:** colour, gradient, type, spacing, radius, motion tokens; Plus Jakarta Sans; Lucide icon set (only icons the mockups use); every component in `03-design-system.md` §5; `GlassSurface` with API < 31 fallback; `floveGlow`; `LocalWindowClass.compact`; component gallery screen; final tab bar; screenshots; replace M00's placeholder icons.

**Out:** real screens (later milestones), generated art (M18), Lottie or other animation libraries.

## Tasks

1. **Tokens** in `core/designsystem/theme/`: `FloveColors`, `FloveBrushes`, `FloveTypography` (all styles in §3), `FloveSpacing`, `FloveRadii`, `FloveMotion`, `ActivityType` with colour and icon (move the enum from `core/model` names to a UI mapping here). `FloveTheme { }` provides them via `CompositionLocal`s and a matching Material 3 `darkColorScheme` + `Typography` + `Shapes`. Access as `FloveTheme.colors.rose`, etc.
2. **Font:** download the five static TTF weights of Plus Jakarta Sans from the `google/fonts` GitHub repository (`ofl/plusjakartasans/static/` or the variable font if static files are absent; if variable, use `FontVariation` settings and check API 26 behaviour, falling back to static instances generated with fontTools). Put them in `res/font/` as `plus_jakarta_sans_400.ttf`... plus `OFL.txt`. Check that German umlauts and ß render in a screenshot.
3. **Icons:** create `FloveIcons` (`ImageVector`s) for every Lucide icon used in the mockups (grep `data-lucide="..."` in `docs/mockups/*.html` to get the list). Convert from Lucide SVGs (from the `lucide-icons/lucide` GitHub repo or the `lucide-static` npm package) with a script in `tools/icons/` (`svg_to_imagevector.py` or a Gradle task). Stroke-based vectors, 24 viewport, stroke width 2, round caps and joins. Keep the Lucide ISC licence text in `core/designsystem/LICENSES/lucide.txt`.
4. **Components** (each with `@Preview` and a gallery entry): `FloveButton` (8 variants × 3 sizes, loading, disabled, leading icon), `FloveIconButton`, `FloveCard` (+ variants, asset image slot), `GlassSurface`, `FlovePill`, `FloveChip`, `FloveBadge`, `Dot`, `Avatar` (sizes, initials fallback with gradients, online dot) and `AvatarPair`, `FloveTextField`, `FloveTextArea` (counter), `OtpField`, `OptionRow`, `MoodGrid` (12 moods with icons and labels from strings), `HeartRating` (with word under it), `FloveSwitch`, `SegmentedControl`, `ProgressBar`, `ProgressRing`, `IconTile`, `SectionHeader`, `ListGroup`/`ListRow` (+ danger), `FloveTopBar` (scroll-aware glass), `FloveTabBar` (final: floating, badge, selected pill), `FloveBottomSheet`, `FloveToast` host, `EmptyState`, `ImagePlaceholder`, `SkeletonBox` (shimmer-free pulse for loading states), `DateDivider`, `GradientText`.
5. **Small screens:** `LocalWindowClass` (compact when width < 380 dp or height < 700 dp) from `LocalConfiguration`/window size; components read it for padding and type adjustments (03 §8).
6. **Motion helpers:** `Modifier.pressScale()`, `staggeredAppear(index)`, `floaty()` (pauses when not visible), `HeartBurst` composable; all respect the system animator scale (0 disables).
7. **Component gallery:** `feature/devtools` module created now with a `ComponentGalleryScreen` (only reachable in debug builds for now; DevTools proper comes in M06). It lists every component in every state.
8. **Lint guard:** a simple Gradle check or detekt custom rule that fails if a `feature/*` module contains `Color(0x`, `FontWeight(` literals, or `.dp`/`.sp` literals other than 0, 1, 2 dp. Allow-list exceptions with a comment `// token-exception: reason`.

## Strings

Mood labels (12), rating words (5), common actions (Continue, Cancel, Save, Retry, Not now, See all), loading and error texts (`error_network`, `error_generic`, `offline`), content descriptions for icon buttons. All in EN and DE.

## Tests

- Screenshot: `ComponentGallery` in `modern-en` (split into several images by section so each image is readable, about 10), plus `Buttons`, `Inputs`, `MoodGrid`, `TabBar` in `small-de`. Look at each image; compare with the mockups' look (colours, radii, gradients, glow).
- Unit: `LocalWindowClass` thresholds; `HeartRating` word mapping.
- Compose UI test: `OtpField` paste of "123456" fills all boxes; `FloveSwitch` toggles; `SegmentedControl` selection.

## Acceptance criteria

- Gallery renders all components; screenshots reviewed and committed.
- Tab bar matches the mockup: floating, rounded 26 dp, selected pill, badge.
- No raw colours or sizes in feature modules (guard passes).
- Fonts render with umlauts; icons are Lucide (no Material icons left from M00).

## Phone test script

1. Install the dev APK. The tab bar now looks like the mockups (floating, rose pill behind the selected icon).
2. Debug gallery is not in the release APK; instead check the tab bar and the placeholder screens use the new font.
3. S7 Edge: tab labels are readable and not cut; gesture/nav bar does not cover the tab bar.

## Setup by Burak

None.
