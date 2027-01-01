# NEXORA Design System

## Identity
Quiet, focused, high-contrast EdTech craft inspired by technical documentation and precision instruments — **dark-first** with a complete calibrated **light** palette.

## Color Tokens
| Token | Dark | Light | Purpose |
|---|---|---|---|
| `background` | `#0B0D12` | `#F5F6F9` | Root canvas |
| `surface` | `#12151C` | `#FFFFFF` | Primary cards & inputs |
| `surfaceElevated` | `#191D27` | `#EEF0F5` | Secondary tonal panels |
| `border` | `#252A37` | `#DDE1EA` | 1dp hairline card edges |
| `textPrimary` | `#F1F3F7` | `#111318` | Headings & core copy |
| `textSecondary` | `#9BA3B4` | `#525969` | Body & descriptions |
| `accent` | `#8B7CFF` | `#5B4CE6` | Primary action & active nav |
| `cyan` | `#34C6D3` | `#0E8A98` | Progress, diagrams & metrics |
| `success` | `#2FB980` | `#158A5B` | Completed & passing checks |
| `warning` | `#E0A33A` | `#B37714` | Hints, streaks & fallbacks |
| `error` | `#E4646A` | `#C93E45` | Failed tests & invalid input |

## Principles
- Restraint over decoration: no excessive gradients, neon glows, or drop-shadow clutter.
- Typography-led hierarchy (`30sp` Display → `24sp` Headline → `17sp` Title → `15sp` Body → `11sp` Label).
- Disciplined spacing rhythm (`4 / 8 / 12 / 16 / 20 / 24 / 32 dp`).
- Adaptive chrome: 5-tab Bottom Bar on phones (`<600dp`), NavigationRail + 2-column grids on tablets (`>=600dp`).
- Custom `ImageVector` icon set (`NexoraIcons`) and native Compose `Canvas` diagrams (`FLOW`, `STACK`, `NETWORK`, `CYCLE`, `CURVE`, `BARS`).
