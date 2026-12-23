# YAGA GAME BOOSTER — Prototype 0.1

A responsive, offline-capable browser prototype for Android, iOS, Windows 10 and Windows 11.

## Run
Open `index.html` in a modern browser. Microphone and screen capture generally require HTTPS or localhost and explicit permission.

## Included
- Animated CSS 3D-style Arc Reactor with color customization
- Responsive dashboard and navigation
- UI frame-rate estimate, basic network latency test, optional Battery Status API
- Voice monitor with local filter effects (normal, robot-like filter, radio, alien-style filter, deep, bright)
- Locally generated soundboard effects
- Demo game profiles, game-link shortcut, optimization checklist
- Browser screen capture where supported

## Important limitations
This is a browser prototype, not a native system-level booster. It cannot force games to gain FPS, clear other apps' memory, change GPU clocks, control device temperature, or route processed microphone audio into arbitrary games. CPU/GPU telemetry, true in-game FPS overlays, native game launch integration, system optimization and low-level voice routing require separate native implementations and OS permissions. iOS imposes especially strict limits.

The current voice effects are illustrative filters, not studio-grade pitch shifting or a system-wide voice changer. For live game-chat integration, native platform-specific audio routing and each game's policies must be handled separately.
