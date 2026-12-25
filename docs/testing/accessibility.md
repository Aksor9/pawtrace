# Accessibility

How the app is checked against RNF-A11Y-01 to 04, and what is left for a person.

## What `check` does

| Requirement | Automatic check |
|---|---|
| Contrast (01) | `PaletteTest` computes the WCAG 2.2 contrast of each pair of colours in the four themes |
| Names for the screen reader (01) | `AccessibilityAudit`: no control without a name, and no announcement without words |
| Touch targets (02) | `AccessibilityAudit`: at least 48 dp. The large buttons for critical actions have their own test, with 56 dp |
| Font at 200 % (03) | Each screenshot is also taken in Spanish with the font at 200 %, and `AccessibilityAudit` fails if a text is cut |
| No dependence on colour (04) | The states have an icon and a text, which the tests of the components look for |

`AccessibilityAudit` runs with every screenshot. A screen that shows the start of a long text on purpose, because another one shows it whole, says so with `isPreview`.

Screenshots of tall screens are not a proof that they fit on a phone. That is why every screen scrolls, or has a fixed height in its screenshot.

## Reading a screen without a phone

Each screenshot test writes what a screen reader would say, in its order, in `build/screen-reader/<picture>.txt` of its module. There is one line for each stop, with its role and its state in brackets:

```bash
./gradlew :feature:navigate:verifyRoborazziDebug
cat feature/navigate/build/screen-reader/navigate-searching.txt
```

The journeys UJ-01, UJ-04 and UJ-05 were reviewed this way in S14-T01. It led to these changes:

- The titles of the cards and of the steps are headings, so a reader can jump between them. The buttons that repeat (*Rename*, *Delete*) come after the name of what they change.
- An error is announced when it appears, without looking for it.
- The count of captured messages is not announced, because it changes with each message.
- The status chips of the map are buttons.
- The map of an outing without routes says so.

## With TalkBack, on a phone

The text files do not say how it feels to move through the screens, nor what is announced at a bad moment. Before v1.0, repeat this with a real phone and TalkBack on, first in the demo mode:

1. **Start (UJ-01).** Install, open the demo and reach the map. Then the real path: gateway, animal, map download. Each step says what it is for before its button.
2. **Outing (UJ-04).** *New outing*, choose the animals, hear what is missing, start, and end it. In the summary, jump between the animals with the headings.
3. **Search (UJ-05).** From the list, open the animal, *Navigate*, turn on the search and mark it as found. The arrow says an hour of the clock. While you walk, the app does not interrupt with the distance: you ask for it by touching it.
4. **Critical alert.** Lock the phone during a critical alert. The title is the first thing that you hear, and *Got it* silences it.

Write down what is announced twice, what interrupts, and any place where the focus gets lost.
